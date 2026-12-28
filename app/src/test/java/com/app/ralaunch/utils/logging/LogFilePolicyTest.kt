package com.app.ralaunch.utils.logging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LogFilePolicyTest {
    @get:Rule
    val dir = TemporaryFolder()

    @Test
    fun eachProcessHasAnIndependentLogAndNumberedBackups() {
        val names = mapOf(
            "" to "ralaunch.log",
            "game" to "ralaunch-game.log",
            "launcher" to "ralaunch-launcher.log",
            "installer" to "ralaunch-installer.log"
        )
        for ((process, name) in names) {
            assertEquals(name, LogFilePolicy.appLogFileName(process))
            assertTrue(LogFilePolicy.isManagedLogFile(dir.newFile(name)))
            for (index in 1..2) {
                val backup = dir.newFile(name.removeSuffix(".log") + ".$index.log")
                assertTrue(LogFilePolicy.isManagedLogFile(backup))
            }
        }
    }

    @Test
    fun ignoresDatedLogsAndRollovers() {
        assertFalse(LogFilePolicy.isManagedLogFile(dir.newFile("ralaunch_2026-04-25.log")))
        assertFalse(LogFilePolicy.isManagedLogFile(dir.newFile("ralaunch_2026-04-25_13-45-02.log")))
    }

    @Test
    fun ignoresUnmanagedFilesAndDirectories() {
        for (name in listOf(
            "ralaunch_2026-04-25_logcat.log", "ralaunch_2026-04-25_1234.log",
            "ralaunch-other.log", "ralaunch.0.log", "ralaunch-game.01.log",
            "ralaunch-launcher.log.1", "other.log"
        )) {
            assertFalse(name, LogFilePolicy.isManagedLogFile(dir.newFile(name)))
        }
        assertFalse(LogFilePolicy.isManagedLogFile(dir.newFolder("ralaunch.log")))
    }

    @Test
    fun onlyTwoNumberedBackupsAreManagedPerProcess() {
        for (base in listOf("ralaunch", "ralaunch-game", "ralaunch-launcher", "ralaunch-installer")) {
            for (index in listOf(3, 10, 19)) {
                assertFalse(LogFilePolicy.isManagedLogFile(dir.newFile("$base.$index.log")))
            }
        }
    }
}
