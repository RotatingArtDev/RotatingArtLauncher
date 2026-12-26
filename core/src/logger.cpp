#include <jni.h>
#include <spdlog/spdlog.h>
#include <spdlog/sinks/android_sink.h>
#include <spdlog/sinks/dist_sink.h>
#include <spdlog/sinks/rotating_file_sink.h>
#include <cstdarg>
#include <cstdio>
#include <deque>
#include <algorithm>

namespace {
// Keep the separator with the optional source location. Timber and library
// messages have no source, so their level and tag are one space apart.
class SourceLocationFlag final : public spdlog::custom_flag_formatter {
public:
    void format(const spdlog::details::log_msg &msg, const std::tm &, spdlog::memory_buf_t &out) override {
        if (!msg.source.empty()) {
            fmt::format_to(std::back_inserter(out), " {}:{}", msg.source.filename, msg.source.line);
        }
    }

    std::unique_ptr<spdlog::custom_flag_formatter> clone() const override {
        return std::make_unique<SourceLocationFlag>();
    }
};

// A single bounded history for crash reports and the live console. Never call
// back into the JVM from a game thread or while holding a spdlog sink lock.
class HistorySink final : public spdlog::sinks::base_sink<std::mutex> {
public:
    std::string read(bool console) {
        std::lock_guard lock(mutex_);
        std::string output;
        for (size_t i = console ? cursor_ : 0; i < lines_.size(); ++i) {
            output += lines_[i];
            if (console) output += '\0';
        }
        if (console) cursor_ = lines_.size();
        return output;
    }

    void clear() {
        std::lock_guard lock(mutex_);
        lines_.clear();
        bytes_ = cursor_ = 0;
    }

private:
    void sink_it_(const spdlog::details::log_msg &msg) override {
        spdlog::memory_buf_t formatted;
        formatter_->format(msg, formatted);
        auto &line = lines_.emplace_back(formatted.data(), std::min<size_t>(formatted.size(), 16384));
        std::replace(line.begin(), line.end(), '\0', ' ');
        bytes_ += line.size();
        while (lines_.size() > 500 || bytes_ > 256 * 1024) {
            bytes_ -= lines_.front().size();
            lines_.pop_front();
            if (cursor_) --cursor_;
        }
    }
    void flush_() override {}

    std::deque<std::string> lines_;
    size_t bytes_ = 0;
    size_t cursor_ = 0;
};

const auto history = std::make_shared<HistorySink>();
const auto files = std::make_shared<spdlog::sinks::dist_sink_mt>();
using FileSink = spdlog::sinks::rotating_file_sink_mt;

spdlog::level::level_enum level(jint priority) {
    // Timber uses Android priorities 2..7; spdlog uses trace..critical 0..5.
    return static_cast<spdlog::level::level_enum>(std::clamp(priority, 2, 8) - 2);
}

void applyLogLevel(spdlog::logger &logger, spdlog::level::level_enum threshold) {
#ifdef RAL_DEBUG_LOGCAT
    // Let every level reach Logcat, including when the configured level is NONE.
    history->set_level(threshold);
    files->set_level(threshold);
    logger.set_level(spdlog::level::trace);
#else
    logger.set_level(threshold);
#endif
}

// Use standard UTF-8, not JNI modified UTF-8, for supplementary characters.
std::string utf8(JNIEnv *env, jbyteArray data) {
    std::string text(env->GetArrayLength(data), '\0');
    env->GetByteArrayRegion(data, 0, text.size(), reinterpret_cast<jbyte *>(text.data()));
    return text;
}
} // namespace

// Linker adapters for the printf-style APIs used by SDL, gl4es and Dobby.
extern "C" int __wrap___android_log_write(int priority, const char *tag, const char *message) {
    spdlog::log(level(priority), "{}: {}", tag ? tag : "Native", message ? message : "");
    return 1;
}

extern "C" int __wrap___android_log_vprint(int priority, const char *tag, const char *format, va_list args) {
    if (!spdlog::should_log(level(priority))) return 0;
    char buffer[4096];
    if (std::vsnprintf(buffer, sizeof(buffer), format, args) < 0) return -1;
    return __wrap___android_log_write(priority, tag, buffer);
}

extern "C" int __wrap___android_log_print(int priority, const char *tag, const char *format, ...) {
    va_list args;
    va_start(args, format);
    const int result = __wrap___android_log_vprint(priority, tag, format, args);
    va_end(args);
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_app_ralaunch_utils_logging_AppLogger_nativeInit(JNIEnv *, jobject) {
    history->set_pattern("%H:%M:%S %L [%n] %v");
    auto logger = std::make_shared<spdlog::logger>("RAL", spdlog::sinks_init_list{history, files});
#ifdef __ANDROID__
    // Logcat is output-only and independent of the rotating file setting.
    auto android = std::make_shared<spdlog::sinks::android_sink_mt>(logger->name());
    android->set_formatter(std::make_unique<spdlog::pattern_formatter>(
        "[%n] %v", spdlog::pattern_time_type::local, ""));
    logger->sinks().push_back(android);
#endif
    applyLogLevel(*logger, spdlog::level::info);
    logger->flush_on(spdlog::level::trace);
    spdlog::set_default_logger(logger);
}

extern "C" JNIEXPORT void JNICALL
Java_com_app_ralaunch_utils_logging_AppLogger_nativeConfigure(JNIEnv *env, jobject, jbyteArray path,
                                                     jint priority, jint sizeMb) {
    applyLogLevel(*spdlog::default_logger_raw(), level(priority));
    // AppLogger serializes configuration. dist_sink owns the file sink and
    // detaches it under its write lock on disable/clear.
    static std::weak_ptr<FileSink> current;
    if (!path) {
        files->set_sinks({});
        return;
    }
    try {
        const auto filename = utf8(env, path);
        const auto bytes = sizeMb * 1024u * 1024u;
        auto sink = current.lock();
        if (sink && sink->filename() == filename) {
            sink->set_max_size(bytes);
        } else {
            constexpr size_t maxBackups = 2; // .1.log and .2.log, excluding the active file
            sink = std::make_shared<FileSink>(filename, bytes, maxBackups);
            auto formatter = std::make_unique<spdlog::pattern_formatter>();
            formatter->add_flag<SourceLocationFlag>('@').set_pattern(
                "%Y-%m-%d %H:%M:%S.%e [%t] [%l]%@ [%n] %v");
            sink->set_formatter(std::move(formatter));
            files->set_sinks({sink});
            current = sink;
        }
    } catch (const spdlog::spdlog_ex &error) {
        spdlog::error("Cannot open log file: {}", error.what());
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_app_ralaunch_utils_logging_AppLogger_nativeLog(JNIEnv *env, jobject, jint priority, jbyteArray message) {
    if (spdlog::should_log(level(priority))) spdlog::log(level(priority), "{}", utf8(env, message));
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_app_ralaunch_utils_logging_AppLogger_nativeRead(JNIEnv *env, jobject, jboolean console) {
    const auto text = history->read(console);
    auto result = env->NewByteArray(text.size());
    if (result && !text.empty()) {
        env->SetByteArrayRegion(result, 0, text.size(), reinterpret_cast<const jbyte *>(text.data()));
    }
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_app_ralaunch_utils_logging_AppLogger_nativeClear(JNIEnv *, jobject) {
    files->set_sinks({});
    history->clear();
}
