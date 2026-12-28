package com.app.ralaunch.ui.screen.game

import android.app.Application
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class GameOverlayStackTest {
    private class Target(private val right: Float) : View(RuntimeEnvironment.getApplication()) {
        val events = mutableListOf<Pair<Int, Int>>()

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN && event.x >= right) return false
            events += event.actionMasked to event.getPointerId(event.actionIndex)
            return true
        }
    }

    private val game = Target(300f)
    private val fps = Target(200f)
    private val menu = Target(100f)
    private val stack = GameOverlayStack(game, fps, menu).apply {
        val spec = View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY)
        measure(spec, spec)
        layout(0, 0, 300, 300)
    }

    private fun dispatch(action: Int, vararg points: Pair<Int, Float>) {
        val properties = Array(points.size) { i ->
            MotionEvent.PointerProperties().apply {
                id = points[i].first
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coords = Array(points.size) { i ->
            MotionEvent.PointerCoords().apply {
                x = points[i].second
                y = 50f
                pressure = 1f
            }
        }
        val event = MotionEvent.obtain(
            1L, 2L, action, points.size, properties, coords,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try {
            assertTrue(stack.dispatchTouchEvent(event))
        } finally {
            event.recycle()
        }
    }

    @Test
    fun draggingBothHudLayersAllowsGameplayAndPreservesPointerIds() {
        dispatch(MotionEvent.ACTION_DOWN, 4 to 50f)
        dispatch(MotionEvent.ACTION_POINTER_DOWN or (1 shl 8), 4 to 110f, 7 to 150f)
        dispatch(MotionEvent.ACTION_POINTER_DOWN or (2 shl 8), 4 to 120f, 7 to 160f, 2 to 250f)
        dispatch(MotionEvent.ACTION_POINTER_UP, 4 to 130f, 7 to 170f, 2 to 250f)
        dispatch(MotionEvent.ACTION_POINTER_UP or (1 shl 8), 7 to 170f, 2 to 250f)
        dispatch(MotionEvent.ACTION_UP, 7 to 180f)

        for ((target, id) in listOf(menu to 4, fps to 7, game to 2)) {
            assertEquals(MotionEvent.ACTION_DOWN to id, target.events.first())
            assertEquals(MotionEvent.ACTION_UP to id, target.events.last())
            assertTrue(target.events.all { it.second == id })
        }
    }

    @Test
    fun gameFirstAllowsMenuAndCancellationReleasesBothTargets() {
        dispatch(MotionEvent.ACTION_DOWN, 3 to 250f)
        dispatch(MotionEvent.ACTION_POINTER_DOWN or (1 shl 8), 3 to 250f, 6 to 50f)
        dispatch(MotionEvent.ACTION_CANCEL, 3 to 250f, 6 to 50f)
        assertEquals(MotionEvent.ACTION_CANCEL, menu.events.last().first)
        assertEquals(MotionEvent.ACTION_CANCEL, game.events.last().first)
        assertTrue(fps.events.isEmpty())
        dispatch(MotionEvent.ACTION_DOWN, 1 to 250f)
        dispatch(MotionEvent.ACTION_POINTER_DOWN or (1 shl 8), 1 to 250f, 8 to 50f)
        assertEquals(MotionEvent.ACTION_DOWN to 8, menu.events.last())
    }
}
