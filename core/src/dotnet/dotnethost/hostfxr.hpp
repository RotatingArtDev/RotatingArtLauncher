#pragma once

#include "bindings.hpp"
#include <string>
#include <vector>

namespace dotnethost {

// command_line[0] 为程序集路径，其余参数原样传给应用。
int32_t run_app(const std::string& dotnet_root,
                const std::vector<std::string>& command_line, bindings::ErrorWriter writer);

} // namespace dotnethost
