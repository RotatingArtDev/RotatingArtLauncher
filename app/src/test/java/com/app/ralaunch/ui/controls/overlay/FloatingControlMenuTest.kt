package com.app.ralaunch.ui.controls.overlay

import android.app.Application
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.descendants
import com.app.ralaunch.strings.StringsResource.Strings
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w800dp-h400dp-land")
class FloatingControlMenuTest {
    @Test fun rtlBallDragsFromPhysicalLeft() = checkDrag(expanded = false)

    @Test fun rtlMenuDragsFromPhysicalLeftWithRtlContents() = checkDrag(expanded = true)

    private fun checkDrag(expanded: Boolean) {
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            val state = FloatingMenuState { true }.apply { isExpanded = expanded }
            val callbacks = mockk<FloatingMenuCallbacks>(relaxed = true)
            activity.setContent {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    FloatingControlMenu(state, callbacks, propertyPanelVisible = false)
                }
            }
            val main = shadowOf(Looper.getMainLooper())
            main.idle()
            val content = activity.findViewById<ViewGroup>(android.R.id.content)
            val root = content.descendants.filterIsInstance<ViewRootForTest>().single()
            fun icon(label: String) = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
                .single { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true }
                .boundsInRoot
            if (expanded) assertTrue(icon(Strings.editor.collapseMenu).left < icon(Strings.editor.drag).left)
            val label = if (expanded) Strings.editor.drag else Strings.editor.menu
            val start = icon(label).center
            assertTrue(start.x < root.view.width / 2f)
            val time = SystemClock.uptimeMillis()
            fun send(action: Int, dx: Float) {
                val event = MotionEvent.obtain(time, SystemClock.uptimeMillis(), action, start.x + dx, start.y, 0)
                event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                assertTrue(root.view.dispatchTouchEvent(event))
                event.recycle()
                Snapshot.sendApplyNotifications()
                main.idleFor(64, TimeUnit.MILLISECONDS)
            }
            send(MotionEvent.ACTION_DOWN, 0f)
            send(MotionEvent.ACTION_MOVE, root.view.width / 8f)
            send(MotionEvent.ACTION_MOVE, root.view.width / 4f)
            assertTrue("$label: $start -> ${icon(label)}", icon(label).center.x > start.x)
            send(MotionEvent.ACTION_MOVE, -start.x)
            send(MotionEvent.ACTION_UP, -start.x)
            assertEquals(start.x, icon(label).center.x, 1f)
        }
    }
}
