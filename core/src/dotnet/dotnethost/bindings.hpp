#pragma once

#include <cstddef>
#include <cstdint>

namespace dotnethost::bindings {

// Android ABI，布局及签名与 dotnet/runtime 的 hostfxr.h 保持一致。
struct InitializeParameters {
    size_t size;
    const char* host_path;
    const char* dotnet_root;
};

using Handle = void*;
using Initialize = int32_t (*)(int, const char**, const InitializeParameters*, Handle*);
using RunApp = int32_t (*)(Handle);
using Close = int32_t (*)(Handle);
using ErrorWriter = void (*)(const char*);
using SetErrorWriter = ErrorWriter (*)(ErrorWriter);

} // namespace dotnethost::bindings
