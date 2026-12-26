package com.app.ralaunch.utils.logging

import android.app.ApplicationExitInfo
import android.content.Context
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CrashHandlerTest {
    @get:Rule val logs = TemporaryFolder()

    @Test
    fun recognizesNativeCrashesButNotNormalGameShutdownOrSystemKills() {
        assertEquals("SIGABRT", CrashHandler.fatalSignal(ApplicationExitInfo.REASON_SIGNALED, 6))
        assertEquals("SIGSEGV", CrashHandler.fatalSignal(ApplicationExitInfo.REASON_CRASH_NATIVE, 11))
        assertNull(CrashHandler.fatalSignal(ApplicationExitInfo.REASON_SIGNALED, 9))
        assertNull(CrashHandler.fatalSignal(ApplicationExitInfo.REASON_EXIT_SELF, 0))
        assertNull(CrashHandler.fatalSignal(ApplicationExitInfo.REASON_USER_REQUESTED, 6))
        assertNull(CrashHandler.fatalSignal(ApplicationExitInfo.REASON_CRASH, 6))
    }

    @Test
    fun readsOnlyCurrentGameDumpAndBoundsIntentSize() {
        val dump = "pid: 123, tid: 321, uid: 10001\nsignal 6 (SIGABRT), code -1\n"
        val file = logs.newFile("native.log").apply { writeText(dump + "x".repeat(120_000)) }
        val time = file.lastModified()
        assertNull(CrashHandler.readFishnet(logs.root, 12, time))
        assertNull(CrashHandler.readFishnet(logs.root, 123, time + 1))
        assertNull(CrashHandler.readFishnet(logs.root, 123, time, before = time))
        val report = requireNotNull(CrashHandler.readFishnet(logs.root, 123, time))
        assertEquals("signal 6 (SIGABRT)", report.message)
        assertTrue(report.trace.startsWith(dump))
        assertEquals(100_000, report.trace.length)
    }

    @Test
    fun consumedCrashIsNotShownAgainOnResume() = runBlocking {
        val context = mockk<Context>()
        every { context.noBackupFilesDir } returns logs.root
        every { context.filesDir } returns logs.root
        val session = CrashHandler.Session("test:game", 123, System.currentTimeMillis())
        CrashHandler.save(context, session)
        logs.newFolder("crash_logs").resolve("native.log").writeText(
            "pid: 123, tid: 321, uid: 10001\nsignal 11 (SIGSEGV), code 1"
        )
        assertEquals("signal 11 (SIGSEGV)", CrashHandler.pending(context)?.report?.message)
        CrashHandler.acknowledge(context, session.id)
        assertNull(CrashHandler.pending(context))
    }

    @Test
    fun mainProcessRestartKeepsPreviousDumpAndLauncherExceptionSeparate() = runBlocking {
        val context = mockk<Context>()
        every { context.noBackupFilesDir } returns logs.root
        every { context.filesDir } returns logs.root
        val time = System.currentTimeMillis() - 1000
        val main = CrashHandler.Session("test", 123, time)
        val launcher = CrashHandler.Session("test:launcher", 456, time + 1,
            CrashHandler.Report(time + 2, "failed", "stack", "IllegalStateException"))
        CrashHandler.save(context, main)
        CrashHandler.save(context, launcher.copy(report = null))
        CrashHandler.save(context, launcher)
        CrashHandler.save(context, CrashHandler.Session("test", 789, time + 3))
        logs.newFolder("crash_logs").resolve("native.log").writeText(
            "pid: 123, tid: 321, uid: 10001\nsignal 6 (SIGABRT), code -1"
        )
        assertEquals(launcher, CrashHandler.pending(context))
        CrashHandler.acknowledge(context, launcher.id)
        val recovered = requireNotNull(CrashHandler.pending(context))
        assertEquals(main.id, recovered.id)
        assertEquals("signal 6 (SIGABRT)", recovered.report?.message)
        CrashHandler.acknowledge(context, main.id)
        assertNull(CrashHandler.pending(context))
    }

    @Test
    fun ignoresSharedReportsAndJavaExceptions() {
        logs.newFile("crash_20260101_123456.log").writeText("pid: 123, tid: 321\nsignal 6 (SIGABRT)")
        logs.newFile("java.log").writeText("pid: 123, tid: 321\nIllegalStateException")
        assertNull(CrashHandler.readFishnet(logs.root, 123, 0))
    }
}
