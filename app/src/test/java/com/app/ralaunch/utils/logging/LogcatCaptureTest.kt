package com.app.ralaunch.utils.logging

import com.app.ralaunch.models.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class LogcatCaptureTest {
    @get:Rule val dir = TemporaryFolder()

    private class TestProcess(private val data: ByteArray) : Process() {
        val drained = CountDownLatch(1)
        val stopped = CountDownLatch(1)
        override fun getInputStream() = data.inputStream()
        override fun getErrorStream() = byteArrayOf().inputStream()
        override fun getOutputStream() = ByteArrayOutputStream()
        override fun exitValue() = 0
        override fun waitFor(): Int {
            drained.countDown()
            stopped.await(5, TimeUnit.SECONDS)
            return 0
        }
        override fun destroy() = stopped.countDown()
    }

    @Test fun disabledByDefaultAndStopsWithoutDeletingCapturedLogs() {
        val starts = AtomicInteger()
        val process = TestProcess("window changed".toByteArray())
        val capture = LogcatCapture(dir.root) { starts.incrementAndGet(); process }
        assertFalse(AppSettings().captureLogcat)
        capture.configure(false, 1024)
        assertTrue(capture.files().isEmpty())
        capture.configure(true, 1024)
        assertTrue(process.drained.await(5, TimeUnit.SECONDS))
        capture.configure(true, 2048)
        capture.configure(false, 2048)
        assertEquals(1, starts.get())
        assertEquals(0L, process.stopped.count)
        assertEquals("window changed", capture.files().single().readText())
        capture.clear()
        assertTrue(capture.files().isEmpty())
    }

    @Test fun eachChildCapturesItsOwnPidAndExportsBothFilesWithoutOverwritingMain() {
        val names = listOf("", "game", "launcher", "crash")
        val captures = names.mapIndexed { index, name ->
            val child = TestProcess(ByteArray(DEFAULT_BUFFER_SIZE * 2) { index.toByte() })
            val pid = if (index == 0) null else 1000 + index
            var command = emptyList<String>()
            val capture = LogcatCapture(dir.root, name, pid) { command = it; child }
            capture.configure(true, DEFAULT_BUFFER_SIZE.toLong())
            assertTrue(child.drained.await(5, TimeUnit.SECONDS))
            assertEquals(pid?.let { listOf("--pid=$it") }.orEmpty(), command.filter { it.startsWith("--pid") })
            capture
        }
        dir.newFile("logcat-unrelated.log")
        dir.newFile("logcat-game.2.log")
        val files = LogFilePolicy.logcatFiles(dir.root)
        assertEquals(8, files.size)
        names.forEachIndexed { index, name ->
            val base = if (name.isEmpty()) "logcat" else "logcat-$name"
            for (fileName in listOf("$base.log", "$base.1.log")) {
                val file = files.single { it.name == fileName }
                assertEquals(index.toByte(), file.readBytes().first())
                assertFalse(LogFilePolicy.isManagedLogFile(file))
            }
        }
        captures.forEach { it.clear() }
        assertTrue(LogFilePolicy.logcatFiles(dir.root).isEmpty())
    }

    @Test fun rotatesOneBackupAndClearsWhileRunning() {
        val data = ByteArray(DEFAULT_BUFFER_SIZE * 3) { (it / DEFAULT_BUFFER_SIZE).toByte() }
        val process = TestProcess(data)
        val capture = LogcatCapture(dir.root) { process }
        capture.configure(true, DEFAULT_BUFFER_SIZE.toLong())
        assertTrue(process.drained.await(5, TimeUnit.SECONDS))
        assertEquals(listOf("logcat.1.log", "logcat.log"), capture.files().map { it.name })
        assertEquals(listOf(1, 2), capture.files().map { it.readBytes().first().toInt() })
        capture.clear()
        assertEquals(0L, process.stopped.count)
        assertTrue(capture.files().isEmpty())
    }
}
