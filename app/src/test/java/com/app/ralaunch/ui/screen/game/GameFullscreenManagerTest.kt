package com.app.ralaunch.ui.screen.game

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Looper
import android.view.View
import android.view.WindowManager
import com.app.ralaunch.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28, 35])
class GameFullscreenManagerTest {
    @Suppress("DEPRECATION")
    @Test fun layoutUsesFullWindowBeforeFocusAndAfterQueuedWork() {
        Robolectric.buildActivity(Activity::class.java).use { controller ->
            val activity = controller.get()
            activity.setTheme(R.style.GameTheme)
            controller.create()
            activity.setContentView(View(activity))
            val window = activity.window
            if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(true)
            GameFullscreenManager(activity).enableFullscreen()

            fun assertFullWindow() {
                assertEquals(0, window.attributes.flags and WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
                if (Build.VERSION.SDK_INT >= 30) {
                    assertFalse(ReflectionHelpers.callInstanceMethod<Boolean>(window, "decorFitsSystemWindows"))
                } else {
                    val flags = View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    assertEquals(flags, window.decorView.systemUiVisibility and flags)
                }
            }
            assertFullWindow()
            shadowOf(Looper.getMainLooper()).idle()
            assertFullWindow()
        }
    }
}
