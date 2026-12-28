package org.libsdl.app

import android.app.Application
import com.app.ralaunch.ui.screen.game.GameActivity
import com.app.ralaunch.utils.logging.ConsoleManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class StartupLogTest {
    @Test fun onlyFirstFrameCommandClosesStartupLog() {
        val activity: SDLActivity = GameActivity()
        ConsoleManager.setDebugLogVisible(true)
        try {
            assertFalse(activity.onUnhandledMessage(0x8002, 0))
            assertTrue(ConsoleManager.debugLogVisible.value)
            assertTrue(activity.onUnhandledMessage(0x8001, 0))
            assertFalse(ConsoleManager.debugLogVisible.value)
            ConsoleManager.toggleDebugLog()
            assertTrue(ConsoleManager.debugLogVisible.value)
        } finally {
            ConsoleManager.setDebugLogVisible(false)
        }
    }
}
