package com.app.ralaunch.utils.logging

import java.io.File

object LogFilePolicy {
    private val logcat = Regex("""logcat(?:-game|-launcher|-crash)?(?:\.1)?\.log""")
    private val rotatingLog = Regex("""ralaunch(?:-game|-launcher)?(?:\.([12]))?\.log""")

    fun appLogFileName(process: String = ""): String = when (process) {
        "" -> "ralaunch.log"
        "game", "launcher" -> "ralaunch-$process.log"
        else -> throw IllegalArgumentException("Unknown log process: $process")
    }

    // 仅在用户主动导出时附带 Logcat，不并入崩溃报告。
    internal fun logcatFiles(directory: File): List<File> =
        directory.listFiles { file -> file.isFile && logcat.matches(file.name) }.orEmpty().sortedBy { it.name }

    fun isManagedLogFile(file: File): Boolean =
        file.isFile && rotatingLog.matches(file.name)

    internal fun rotationIndex(file: File): Int =
        rotatingLog.matchEntire(file.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0
}
