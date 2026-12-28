#pragma once

#include <algorithm>
#include <cerrno>
#include <cstdlib>
#include <cstring>
#include <optional>
#include <poll.h>
#include <string>
#include <string_view>
#include <sys/socket.h>
#include <system_error>
#include <thread>
#include <unistd.h>

#include "logger.hpp"

namespace RALauncher::Dotnet {

// Only redirect System.Console. Process-wide dup2 would also capture native
// libraries and could feed logger diagnostics back into the same stream.
class ConsoleLog final {
public:
    ConsoleLog(const char* variable, const char* tag, spdlog::level::level_enum level)
        : variable_(variable), tag_(tag), level_(level) {
        if (const char* value = std::getenv(variable_)) previous_ = value;
        if (socketpair(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0, sockets_) != 0) {
            throw std::system_error(errno, std::generic_category(), variable_);
        }
        try {
            const auto fd = std::to_string(sockets_[1]);
            reader_ = std::thread(&ConsoleLog::readOutput, this);
            if (setenv(variable_, fd.c_str(), 1) != 0) {
                throw std::system_error(errno, std::generic_category(), variable_);
            }
        } catch (...) {
            stop();
            throw;
        }
    }

    ~ConsoleLog() {
        if (previous_) setenv(variable_, previous_->c_str(), 1);
        else unsetenv(variable_);
        stop();
    }

private:
    void stop() {
        // CoreCLR duplicates the writer. Closing our fd alone would leave the
        // reader blocked; shutdown sends EOF after all queued bytes are read.
        shutdown(sockets_[1], SHUT_WR);
        if (reader_.joinable()) reader_.join();
        close(sockets_[0]);
        close(sockets_[1]);
    }

    void readOutput() const {
        std::string pending;
        auto emit = [&](std::string_view text) {
            if (text.ends_with('\r')) text.remove_suffix(1);
            spdlog::log(level_, "[.NET {}] {}", tag_, text);
        };
        // Leave space for the logger prefix in Android's 4 KiB log records.
        constexpr size_t limit = 3800;
        char buffer[4096];
        pollfd input{sockets_[0], POLLIN, 0};
        for (;;) {
            // Flush an unterminated prompt even when the app waits for input.
            int ready = poll(&input, 1, pending.empty() ? -1 : 100);
            if (ready < 0) {
                if (errno == EINTR) continue;
                LOGW("Cannot poll {}: {}", tag_, strerror(errno));
                break;
            }
            if (ready > 0) {
                ssize_t n = read(input.fd, buffer, sizeof(buffer));
                if (n < 0 && errno == EINTR) continue;
                if (n <= 0) break;
                pending.append(buffer, n);
            }
            std::string_view remaining(pending);
            while (!remaining.empty()) {
                const size_t newline = remaining.find('\n');
                if (newline <= limit) {
                    emit(remaining.substr(0, newline));
                    remaining.remove_prefix(newline + 1);
                    continue;
                }
                if (ready && remaining.size() <= limit) break;
                size_t end = std::min(limit, remaining.size());
                // A write/read boundary can fall inside a UTF-8 character.
                size_t start = end - 1;
                while (start && end - start < 4 && (remaining[start] & 0xc0) == 0x80) --start;
                const auto lead = static_cast<unsigned char>(remaining[start]);
                const size_t width = lead >= 0xf0 ? 4 : lead >= 0xe0 ? 3 : lead >= 0xc0 ? 2 : 1;
                if (end - start < width) end = start;
                if (!end) break;
                emit(remaining.substr(0, end));
                remaining.remove_prefix(end);
            }
            pending.erase(0, pending.size() - remaining.size());
        }
        if (!pending.empty()) emit(pending);
    }

    const char* variable_;
    const char* tag_;
    spdlog::level::level_enum level_;
    std::optional<std::string> previous_;
    int sockets_[2]{-1, -1};
    std::thread reader_;
};

} // namespace RALauncher::Dotnet
