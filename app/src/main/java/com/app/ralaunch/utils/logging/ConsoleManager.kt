package com.app.ralaunch.utils.logging

import androidx.annotation.StringRes
import com.app.ralaunch.R
import com.app.ralaunch.RALApp
import com.app.ralaunch.utils.LocaleManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 命令控制台管理器（单例）
 *
 * 收集实时日志、管理控制台状态、处理命令。
 */
object ConsoleManager {

    private const val MAX_LOG_LINES = 500
    private const val MAX_DEBUG_LOG_LINES = 30

    /** 日志条目 */
    data class LogEntry(
        val id: Long,
        val timestamp: String,
        val level: LogLevel,
        val tag: String,
        val message: String
    ) {
        val display: String get() = "[$timestamp] [$level/$tag] $message"
    }

    private val nextId = java.util.concurrent.atomic.AtomicLong(0)

    enum class LogLevel { V, D, I, W, E }

    // 全部日志
    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    // 最近日志（用于调试日志覆盖层）
    private val _recentLogs = MutableStateFlow<List<LogEntry>>(emptyList())
    val recentLogs: StateFlow<List<LogEntry>> = _recentLogs.asStateFlow()

    // 控制台可见性
    private val _consoleVisible = MutableStateFlow(false)
    val consoleVisible: StateFlow<Boolean> = _consoleVisible.asStateFlow()

    // 调试日志可见性
    private val _debugLogVisible = MutableStateFlow(false)
    val debugLogVisible: StateFlow<Boolean> = _debugLogVisible.asStateFlow()

    private val logBuffer = ArrayDeque<LogEntry>()
    private val scope = CoroutineScope(Dispatchers.Default)
    private var collector: Job? = null
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    @Synchronized
    fun start() {
        if (collector?.isActive == true) return
        collector = scope.launch {
            while (isActive) {
                val batch = AppLogger.drainConsole()
                if (batch.isNotEmpty()) {
                    val entries = batch.splitToSequence('\u0000').mapNotNull(::parseRecord).toList()
                    addLogs(entries)
                }
                delay(200)
            }
        }
    }

    @Synchronized
    fun stop() {
        collector?.cancel()
        collector = null
    }

    // HistorySink: HH:mm:ss %L [%n] %v. A record may contain a multiline stack trace.
    private fun parseRecord(record: String): LogEntry? {
        if (record.length <= 11) return null
        val level = when (record[9]) {
            'T' -> LogLevel.V
            'D' -> LogLevel.D
            'W' -> LogLevel.W
            'E', 'C' -> LogLevel.E
            else -> LogLevel.I
        }
        val text = record.substring(11).trimEnd()
        val tag = text.substringBefore("] ").removePrefix("[")
        return LogEntry(nextId.getAndIncrement(), record.take(8), level, tag, text.substringAfter("] "))
    }

    @Synchronized
    private fun addLogs(entries: List<LogEntry>) {
        for (entry in entries) {
            appendEntry(entry)
            checkAndShowHint(entry.message)
        }
        _logs.value = logBuffer.toList()
        _recentLogs.value = logBuffer.takeLast(MAX_DEBUG_LOG_LINES)
    }

    private fun appendEntry(entry: LogEntry) {
        logBuffer.addLast(entry)
        if (logBuffer.size > MAX_LOG_LINES) logBuffer.removeFirst()
    }

    /**
     * 添加一条控制台消息
     */
    @Synchronized
    fun addMessage(message: String, level: LogLevel = LogLevel.I) {
        addLogs(listOf(LogEntry(nextId.getAndIncrement(), timeFormat.format(Date()), level, "Console", message)))
    }

    // ==================== 智能提示 ====================

    /** 避免同一提示短时间内重复显示 */
    private var lastHintKey = ""
    private var lastHintTime = 0L
    private const val HINT_COOLDOWN_MS = 5000L

    private fun addHint(key: String, message: String) {
        val now = System.currentTimeMillis()
        if (key == lastHintKey && now - lastHintTime < HINT_COOLDOWN_MS) return
        lastHintKey = key
        lastHintTime = now
        appendEntry(LogEntry(
            id = nextId.getAndIncrement(),
            timestamp = timeFormat.format(Date()),
            level = LogLevel.W,
            tag = getLocalizedString(R.string.console_hint_tag),
            message = message
        ))
    }

    /**
     * 检测服务器输出的关键内容，自动添加操作提示
     */
    private fun checkAndShowHint(msg: String) {
        val m = msg.trim().lowercase()
        when {
            // 世界选择菜单
            m.contains("new world") && m.contains("n") ->
                addHint("world_select", getLocalizedString(
                    R.string.console_hint_world_select
                ))

            // 端口输入
            m.contains("server port") || (m.contains("port") && m.contains("7777")) ->
                addHint("port", getLocalizedString(
                    R.string.console_hint_port
                ))

            // 最大玩家数
            m.contains("max player") || m.contains("maxplayers") ->
                addHint("maxplayers", getLocalizedString(
                    R.string.console_hint_max_players
                ))

            // 密码
            m.contains("server password") ->
                addHint("password", getLocalizedString(
                    R.string.console_hint_password
                ))

            // 服务器启动成功
            m.contains("listening on port") || m.contains("server started") -> {
                // 尝试提取端口号
                val portMatch = Regex("""port\s*:?\s*(\d+)""", RegexOption.IGNORE_CASE).find(msg)
                val port = portMatch?.groupValues?.get(1) ?: "7777"
                addHint("server_ready",
                    getLocalizedString(
                        R.string.console_hint_server_ready,
                        port
                    )
                )
            }

            // 自动转发
            m.contains("auto-forwarding port") || m.contains("upnp") ->
                addHint("upnp", getLocalizedString(
                    R.string.console_hint_upnp
                ))

            // Mods 加载
            m.contains("loading mods") || m.contains("loading mod") ->
                addHint("mods_loading", getLocalizedString(
                    R.string.console_hint_mods_loading
                ))

            // 世界生成中
            m.contains("generating world") || m.contains("world generation") ->
                addHint("worldgen", getLocalizedString(
                    R.string.console_hint_world_generating
                ))

            // 世界保存
            m.contains("saving world") ->
                addHint("saving", getLocalizedString(
                    R.string.console_hint_saving_world
                ))
        }
    }

    private fun getLocalizedString(
        @StringRes resId: Int,
        vararg formatArgs: Any
    ): String {
        val appContext = RALApp.context()
        return runCatching {
            val localizedContext = LocaleManager.applyLanguage(appContext) ?: appContext
            if (formatArgs.isEmpty()) localizedContext.getString(resId)
            else localizedContext.getString(resId, *formatArgs)
        }.getOrElse {
            if (formatArgs.isEmpty()) appContext.getString(resId)
            else appContext.getString(resId, *formatArgs)
        }
    }

    fun toggleConsole() {
        _consoleVisible.value = !_consoleVisible.value
    }

    fun setConsoleVisible(visible: Boolean) {
        _consoleVisible.value = visible
    }

    fun toggleDebugLog() {
        _debugLogVisible.value = !_debugLogVisible.value
    }

    fun setDebugLogVisible(visible: Boolean) {
        _debugLogVisible.value = visible
    }

    @Synchronized
    fun clearLogs() {
        logBuffer.clear()
        _logs.value = emptyList()
        _recentLogs.value = emptyList()
    }
}
