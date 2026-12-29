#pragma once

#include <cstdint>

namespace dotnethost {

// 普通应用退出码及未知状态码返回 nullptr。
const char* error_message(int32_t code);

} // namespace dotnethost
