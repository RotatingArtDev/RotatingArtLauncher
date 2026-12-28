package com.app.ralaunch.utils.logging

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Process
import androidx.core.content.ContextCompat
import com.app.ralaunch.RALApp
import com.app.ralaunch.utils.StoragePaths
import com.app.ralaunch.config.AppConfig
import timber.log.Timber
import java.io.File

object AppLogger {
    const val LOG_FILE_MIN_SIZE_MB = 1
    const val LOG_FILE_MAX_SIZE_MB = 20

    enum class LogLevel(val priority: Int) {
        VERBOSE(2), DEBUG(3), INFO(4), WARN(5), ERROR(6), ASSERT(7), NONE(8);

        companion object {
            fun fromName(name: String) = entries.find { it.name == name } ?: INFO
        }
    }

    private const val LOGCAT_CONFIG = "com.app.ralaunch.LOGCAT_CONFIG"
    private var logcat: LogcatCapture? = null
    private val processName by lazy { Application.getProcessName().substringAfter(':', "") }
    private val logDir by lazy { File(StoragePaths.logsDirPathFull()).apply { mkdirs() } }
    private val logSizeMb: Int
        get() = AppConfig.value.logFileMaxSizeMb.coerceIn(LOG_FILE_MIN_SIZE_MB, LOG_FILE_MAX_SIZE_MB)

    internal fun initLogcat(app: Application) {
        val main = processName.isEmpty()
        val capture = LogcatCapture(logDir, processName, if (main) null else Process.myPid())
        logcat = capture
        if (main) return // 主进程在 updateLoggingConfig 中应用配置。

        // 已经运行的子进程不会重新加载 settings.json，单独同步抓取开关和大小限制。
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.getBooleanExtra("clear", false)) capture.clear()
                capture.configure(intent.getBooleanExtra("enabled", false), intent.getLongExtra("limit", 0L))
            }
        }
        ContextCompat.registerReceiver(app, receiver, IntentFilter(LOGCAT_CONFIG), ContextCompat.RECEIVER_NOT_EXPORTED)
        capture.configure(AppConfig.value.captureLogcat, logSizeMb * 1024L * 1024L)
    }

    @Volatile
    private var activeFile: File? = null

    @Synchronized
    fun init() {
        if (activeFile != null) return
        // Load only the shared logging backend, not the game runtime or renderer.
        System.loadLibrary("spdlog")
        nativeInit()
        activeFile = File(logDir, LogFilePolicy.appLogFileName(processName))
        Timber.plant(object : Timber.Tree() {
            override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
                // Timber has already appended the throwable's stack trace.
                val text = if (tag == null || tag == "RAL") message else "[$tag] $message"
                nativeLog(priority, text.encodeToByteArray())
            }
        })
    }

    @Synchronized
    fun updateLoggingConfig(clearLogcat: Boolean = false) {
        val file = activeFile ?: return
        val config = AppConfig.value
        val sizeMb = logSizeMb
        if (processName.isEmpty()) {
            val limit = sizeMb * 1024L * 1024L
            logcat?.configure(config.captureLogcat, limit)
            val app = RALApp.context()
            app.sendBroadcast(Intent(LOGCAT_CONFIG).setPackage(app.packageName)
                .putExtra("enabled", config.captureLogcat)
                .putExtra("limit", limit)
                .putExtra("clear", clearLogcat))
        }
        nativeConfigure(
            file.absolutePath.encodeToByteArray().takeIf { config.logFileEnabled },
            LogLevel.fromName(config.logLevel).priority,
            sizeMb
        )
    }

    fun recentLogs(): String = if (activeFile == null) "" else nativeRead(false).decodeToString()

    internal fun drainConsole(): String = nativeRead(true).decodeToString()

    fun getLogFiles(): List<File> = appLogFiles() + LogFilePolicy.logcatFiles(logDir)

    private fun appLogFiles(): List<File> = activeFile?.parentFile
        ?.listFiles { file -> LogFilePolicy.isManagedLogFile(file) }.orEmpty()
        .sortedByDescending { it.lastModified() }

    @Synchronized
    fun clearLogs() {
        val current = activeFile ?: return
        nativeClear()
        try {
            logcat?.clear()
            LogFilePolicy.logcatFiles(logDir).forEach { it.delete() }
            for (file in appLogFiles()) {
                // Other processes may still have their active file open. Truncate
                // rather than unlinking the inode their sink continues to use.
                if (file != current && file.name in activeNames) {
                    file.outputStream().close()
                } else {
                    file.delete()
                }
            }
        } finally {
            updateLoggingConfig(clearLogcat = true)
        }
    }

    private val activeNames = listOf("", "game", "launcher").map(LogFilePolicy::appLogFileName)
    private external fun nativeInit()
    private external fun nativeConfigure(path: ByteArray?, priority: Int, sizeMb: Int)
    private external fun nativeLog(priority: Int, message: ByteArray)
    private external fun nativeRead(console: Boolean): ByteArray
    private external fun nativeClear()
}
