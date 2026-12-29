 #include <jni.h>
#include <cstdlib>
#include <optional>
#include <stdexcept>

#include "logger.hpp"
#include "console_log.hpp"
#include "dotnethost/hostfxr.hpp"
#include "dotnethost/error.hpp"

namespace {

// hostfxr 回调和 Kotlin 紧接着读取错误的 JNI 调用都在启动线程执行。
thread_local std::string last_error;
thread_local std::string writer_output;

void capture_error(const char* message) {
    if (!message) return;
    if (!writer_output.empty()) writer_output += '\n';
    writer_output += message;
    LOGE("[hostfxr] {}", message);
}

std::string read_string(JNIEnv* env, jstring value) {
    if (!value) throw std::invalid_argument("Null .NET launch argument");
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) throw std::runtime_error("Failed to read .NET launch argument");
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_app_ralaunch_utils_runtime_coreclr_CoreClrRuntime_getNativeDotNetLauncherHostfxrLastErrorMsg(
        JNIEnv* env, jobject) {
    return env->NewStringUTF(last_error.c_str());
}

extern "C" JNIEXPORT jint JNICALL
Java_com_app_ralaunch_utils_runtime_coreclr_CoreClrRuntime_nativeDotNetLauncherHostfxrLaunch(
        JNIEnv* env, jobject, jstring assembly_path, jobjectArray args, jstring dotnet_root) {
    last_error.clear();
    writer_output.clear();
    int32_t code = -1;
    try {
        const auto root = read_string(env, dotnet_root);
        if (!args) throw std::invalid_argument("Null .NET argument array");
        const auto count = env->GetArrayLength(args);
        std::vector<std::string> command_line;
        command_line.reserve(static_cast<size_t>(count) + 1);
        command_line.push_back(read_string(env, assembly_path));
        for (jsize i = 0; i < count; ++i) {
            auto arg = static_cast<jstring>(env->GetObjectArrayElement(args, i));
            command_line.push_back(read_string(env, arg));
            env->DeleteLocalRef(arg);
        }

        // 安装器可能已提供自己的控制台管道。
        std::optional<RALauncher::Dotnet::ConsoleLog> stdoutLog, stderrLog;
        if (!std::getenv("DOTNET_ANDROID_STDOUT_FD"))
            stdoutLog.emplace("DOTNET_ANDROID_STDOUT_FD", "stdout", spdlog::level::info);
        if (!std::getenv("DOTNET_ANDROID_STDERR_FD"))
            stderrLog.emplace("DOTNET_ANDROID_STDERR_FD", "stderr", spdlog::level::err);

        LOGI("Loading hostfxr from runtime: {}", root);
        code = dotnethost::run_app(root, command_line, capture_error);
        if (code == 0) {
            LOGI("Application exited normally");
            return 0;
        }
        // hostfxr_run_app 同时返回应用退出码和宿主错误码。
        last_error = "Application exited with code " + std::to_string(code);
        if (const char* reason = dotnethost::error_message(code)) {
            last_error += ": ";
            last_error += reason;
        }
    } catch (const std::exception& ex) {
        last_error = ex.what();
    }
    if (!writer_output.empty()) last_error += "\n[hostfxr output]\n" + writer_output;
    LOGE("{}", last_error);
    return code;
}
