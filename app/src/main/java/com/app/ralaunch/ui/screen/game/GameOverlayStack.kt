package com.app.ralaunch.ui.screen.game

import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout

/**
 * Keep Android's native pointer splitting, including history, tool types and cancellation.
 * A full-screen child that already owns a pointer normally gets every subsequent pointer
 * without another hit test. During a new pointer's hit test only, try free HUD layers and
 * gameplay before the busy drag handles. Existing pointers keep their original targets.
 */
internal class GameOverlayStack(game: View, fps: View, menu: View) : FrameLayout(game.context) {
    private class HudLayer(view: View) : FrameLayout(view.context) {
        var busy = false
            private set

        init {
            addView(view)
        }

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            val handled = super.dispatchTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> busy = handled
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> busy = false
            }
            return handled
        }
    }

    private val stats = HudLayer(fps)
    private val controlsMenu = HudLayer(menu)
    private val order = IntArray(3)
    private var testingPointer = false

    init {
        isMotionEventSplittingEnabled = true
        isChildrenDrawingOrderEnabled = true
        addView(game)
        addView(stats)
        addView(controlsMenu)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_POINTER_DOWN) return super.dispatchTouchEvent(event)
        // ViewGroup hit-tests in reverse drawing order.
        var index = 0
        if (stats.busy) order[index++] = 1
        if (controlsMenu.busy) order[index++] = 2
        order[index++] = 0
        if (!stats.busy) order[index++] = 1
        if (!controlsMenu.busy) order[index] = 2
        testingPointer = true
        return try {
            super.dispatchTouchEvent(event)
        } finally {
            testingPointer = false
        }
    }

    override fun getChildDrawingOrder(childCount: Int, drawingPosition: Int): Int =
        if (testingPointer) order[drawingPosition] else drawingPosition
}
