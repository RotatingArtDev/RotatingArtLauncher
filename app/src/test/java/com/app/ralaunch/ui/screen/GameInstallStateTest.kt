package com.app.ralaunch.ui.screen

import com.app.ralaunch.utils.installer.GameInstaller
import com.app.ralaunch.utils.installer.InstallProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameInstallStateTest {
    @Test
    fun installerFailureKeepsProgressAndTerminalUntilClosed() {
        val state = GameInstallState(installation = InstallProgress("MiniInstaller", 90, terminal = "patching\n"))
        val failed = state.withFailure(GameInstaller.Result.Failure("exit 1", Exception("exit 1")))
        assertTrue(failed.showsProgress)
        assertTrue(failed.failed)
        assertFalse(failed.canCancel)
        assertEquals(90, failed.installation?.progress)
        assertEquals("MiniInstaller", failed.installation?.message)
        assertEquals("patching\njava.lang.Exception: exit 1", failed.failedTerminal)
        assertNull(failed.dismissError().installation)
        assertNull(failed.dismissError().errorMessage)
    }

    @Test
    fun exceptionWithoutConsoleCreatesTerminalWithCause() {
        val state = GameInstallState(installation = InstallProgress("extract", 42))
        val error = IllegalStateException("extract failed", Exception("invalid archive"))
        val failed = state.withFailure(GameInstaller.Result.Failure("extract failed", error))
        val output = failed.failedTerminal!!
        assertTrue(output.contains("IllegalStateException: extract failed"))
        assertTrue(output.contains("invalid archive"))
        assertTrue(output.contains("GameInstallStateTest"))
    }

    @Test
    fun cancellationAndPickerErrorsStayOnSelectionPage() {
        val state = GameInstallState(errorMessage = "cancelled")
        assertFalse(state.failed)
        assertFalse(state.showsProgress)
        assertFalse(state.busy)
    }
}
