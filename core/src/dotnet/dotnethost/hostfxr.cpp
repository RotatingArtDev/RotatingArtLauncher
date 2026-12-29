#include "hostfxr.hpp"
#include "error.hpp"

#include <dlfcn.h>
#include <filesystem>
#include <memory>
#include <stdexcept>

namespace dotnethost {
namespace {

namespace fs = std::filesystem;

std::string find_hostfxr(fs::path root) {
    if (!root.is_absolute()) throw std::invalid_argument("Invalid dotnet root: " + root.string());
    for (const auto& part : root) {
        if (part == "..") throw std::invalid_argument("Invalid dotnet root: " + root.string());
    }

    // 每个运行时独立安装，只查找 host/fxr 下唯一的宿主。
    const auto fxr = root / "host/fxr";
    fs::path found;
    if (fs::is_directory(fxr)) {
        for (const auto& entry : fs::directory_iterator(fxr)) {
            if (!entry.is_directory()) continue;
            const auto candidate = entry.path() / "libhostfxr.so";
            if (!fs::is_regular_file(candidate)) continue;
            if (!found.empty()) throw std::runtime_error("Multiple hostfxr versions in " + fxr.string());
            found = candidate;
        }
    }
    if (found.empty()) throw std::runtime_error("No libhostfxr.so found in " + fxr.string());
    return found.string();
}

template<typename Fn>
Fn require_symbol(void* library, const char* name) {
    auto fn = reinterpret_cast<Fn>(dlsym(library, name));
    if (!fn) throw std::runtime_error(std::string("Missing hostfxr entry point: ") + name);
    return fn;
}

// hostfxr 的错误回调按线程注册，旧版运行时可能没有这个入口。
struct ScopedErrorWriter {
    bindings::SetErrorWriter set;
    bindings::ErrorWriter previous;

    ScopedErrorWriter(void* library, bindings::ErrorWriter writer)
        : set(reinterpret_cast<bindings::SetErrorWriter>(dlsym(library, "hostfxr_set_error_writer"))),
          previous(set ? set(writer) : nullptr) {}

    ~ScopedErrorWriter() {
        if (set) set(previous);
    }
};

} // namespace

int32_t run_app(const std::string& dotnet_root,
                const std::vector<std::string>& command_line, bindings::ErrorWriter writer) {
    if (command_line.empty() || command_line.front().empty() || dotnet_root.empty()) {
        throw std::invalid_argument("Assembly path and dotnet root are required");
    }
    const auto hostfxr_path = find_hostfxr(dotnet_root);

    // 保持符号全局可见，供后续加载的运行时组件使用。
    auto unload = [](void* library) { dlclose(library); };
    std::unique_ptr<void, decltype(unload)> library(
        dlopen(hostfxr_path.c_str(), RTLD_NOW | RTLD_GLOBAL), unload);
    if (!library) {
        const char* reason = dlerror();
        throw std::runtime_error("Failed to load " + hostfxr_path + ": " + (reason ? reason : "unknown error"));
    }
    auto initialize = require_symbol<bindings::Initialize>(library.get(), "hostfxr_initialize_for_dotnet_command_line");
    auto run = require_symbol<bindings::RunApp>(library.get(), "hostfxr_run_app");
    auto close = require_symbol<bindings::Close>(library.get(), "hostfxr_close");
    ScopedErrorWriter callback(library.get(), writer);

    std::vector<const char*> argv;
    argv.reserve(command_line.size());
    for (const auto& arg : command_line) argv.push_back(arg.c_str());

    const bindings::InitializeParameters params{sizeof(bindings::InitializeParameters), nullptr, dotnet_root.c_str()};
    bindings::Handle handle = nullptr;
    const auto status = initialize(static_cast<int>(argv.size()), argv.data(), &params, &handle);
    std::unique_ptr<void, bindings::Close> context(handle, close);
    if (status < 0) {
        const char* reason = error_message(status);
        throw std::runtime_error("hostfxr initialization failed for " + command_line.front() +
                                 " (" + std::to_string(status) + "): " +
                                 (reason ? reason : "Unknown hosting error"));
    }
    if (!context) throw std::runtime_error("hostfxr returned a null context");
    return run(context.get());
}

} // namespace dotnethost
