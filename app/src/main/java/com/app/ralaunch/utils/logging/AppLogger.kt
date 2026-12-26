package com.app.ralaunch.utils.logging

import com.app.ralaunch.utils.StoragePaths
import android.app.Application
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

    @Volatile
    private var activeFile: File? = null

    @Synchronized
    fun init() {
        if (activeFile != null) return
        // Load only the shared logging backend, not the game runtime or renderer.
        System.loadLibrary("spdlog")
        nativeInit()
        val process = Application.getProcessName().substringAfter(':', "")
        activeFile = File(StoragePaths.logsDirPathFull(), LogFilePolicy.appLogFileName(process))
        Timber.plant(object : Timber.Tree() {
            override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
                // Timber has already appended the throwable's stack trace.
                val text = if (tag == null || tag == "RAL") message else "[$tag] $message"
                nativeLog(priority, text.encodeToByteArray())
            }
        })
    }

    @Synchronized
    fun updateLoggingConfig() {
        val file = activeFile ?: return
        val config = AppConfig.value
        nativeConfigure(
            file.absolutePath.encodeToByteArray().takeIf { config.logFileEnabled },
            LogLevel.fromName(config.logLevel).priority,
            config.logFileMaxSizeMb.coerceIn(LOG_FILE_MIN_SIZE_MB, LOG_FILE_MAX_SIZE_MB)
        )
    }

    fun recentLogs(): String = if (activeFile == null) "" else nativeRead(false).decodeToString()

    internal fun drainConsole(): String = nativeRead(true).decodeToString()

    fun getLogFiles(): List<File> = activeFile?.parentFile
        ?.listFiles { file -> LogFilePolicy.isManagedLogFile(file) }.orEmpty()
        .sortedByDescending { it.lastModified() }

    @Synchronized
    fun clearLogs() {
        val current = activeFile ?: return
        nativeClear()
        try {
            for (file in getLogFiles()) {
                // Other processes may still have their active file open. Truncate
                // rather than unlinking the inode their sink continues to use.
                if (file != current && file.name in activeNames) {
                    file.outputStream().close()
                } else {
                    file.delete()
                }
            }
        } finally {
            updateLoggingConfig()
        }
    }

    private val activeNames = listOf("", "game", "launcher").map(LogFilePolicy::appLogFileName)
    private external fun nativeInit()
    private external fun nativeConfigure(path: ByteArray?, priority: Int, sizeMb: Int)
    private external fun nativeLog(priority: Int, message: ByteArray)
    private external fun nativeRead(console: Boolean): ByteArray
    private external fun nativeClear()
}
