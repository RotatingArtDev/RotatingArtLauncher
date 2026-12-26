package com.app.ralaunch.utils.logging

import java.io.File

object LogFilePolicy {
    private val rotatingLog = Regex("""ralaunch(?:-game|-launcher)?(?:\.([12]))?\.log""")

    fun appLogFileName(process: String = ""): String = when (process) {
        "" -> "ralaunch.log"
        "game", "launcher" -> "ralaunch-$process.log"
        else -> throw IllegalArgumentException("Unknown log process: $process")
    }

    fun isManagedLogFile(file: File): Boolean =
        file.isFile && rotatingLog.matches(file.name)

    internal fun rotationIndex(file: File): Int =
        rotatingLog.matchEntire(file.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0
}
