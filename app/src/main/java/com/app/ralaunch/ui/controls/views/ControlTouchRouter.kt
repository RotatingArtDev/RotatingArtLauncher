package com.app.ralaunch.ui.controls.views

import android.graphics.Matrix
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.app.ralaunch.models.ControlData

/** 按 pointer ID 捕获，手指跨越控件时不重新命中。穿透控件同时拥有控件和游戏两条流。 */
internal class ControlTouchRouter(
    private val host: ViewGroup,
    private val onUsageChanged: (Boolean) -> Unit
) {
    // Android pointer ID 取值为 0..31；事件中的 index 会随手指抬起而改变。
    private val owners = arrayOfNulls<ControlView>(32)
    private var capturedMask = 0
    private val local = FloatArray(2)
    private val inverse = Matrix()
    private var game: SurfaceTouchStream? = null

    var surface: View? = null
        set(value) {
            if (field === value) return
            game?.cancel()
            game = value?.let(::SurfaceTouchStream)
            field = value
        }

    fun dispatch(event: MotionEvent, controlsVisible: Boolean): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_MOUSE) || event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) {
            return surface?.dispatchTouchEvent(event) ?: false
        }
        val index = event.actionIndex
        val id = event.getPointerId(index)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    if (capturedMask != 0) cancelAll() else game?.cancel()
                } else {
                    cancelMissing(event, index)
                }
                val owner = if (controlsVisible) acquire(id, event.getX(index), event.getY(index)) else null
                if (owner != null) {
                    owners[id] = owner
                    val first = capturedMask == 0
                    capturedMask = capturedMask or (1 shl id)
                    if (first) onUsageChanged(true)
                }
                if (owner == null || owner.controlData.isPassThrough) {
                    game?.down(event, id)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                cancelMissing(event)
                for (i in 0 until event.pointerCount) {
                    val pointer = event.getPointerId(i)
                    val owner = owners[pointer] ?: continue
                    mapToControl(owner, event.getX(i), event.getY(i))
                    owner.handleTouchMove(pointer, local[0], local[1])
                }
                game?.move(event)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                cancelMissing(event)
                // Android 13+ 可单独撤销被判定为手掌误触的指针。
                release(id, canceled = event.flags and MotionEvent.FLAG_CANCELED != 0)
                game?.up(event, id)
            }
            MotionEvent.ACTION_CANCEL -> cancelAll()
            else -> return surface?.dispatchTouchEvent(event) ?: false
        }
        return true
    }

    // 漏掉 POINTER_UP 时立即松开消失指针持有的键；新按下的指针可能复用旧 ID。
    private fun cancelMissing(event: MotionEvent, newIndex: Int = -1) {
        var missing = capturedMask
        if (missing == 0) return
        for (i in 0 until event.pointerCount) {
            if (i != newIndex) missing = missing and (1 shl event.getPointerId(i)).inv()
        }
        while (missing != 0) {
            release(missing.countTrailingZeroBits(), canceled = true)
            missing = missing and (missing - 1)
        }
    }

    private fun release(id: Int, canceled: Boolean) {
        val owner = owners[id] ?: return
        owners[id] = null
        capturedMask = capturedMask and (1 shl id).inv()
        if (canceled) owner.cancelAllTouches() else owner.releaseTouch(id)
        if (capturedMask == 0) onUsageChanged(false)
    }

    private fun acquire(id: Int, x: Float, y: Float): ControlView? {
        for (i in host.childCount - 1 downTo 0) {
            val view = host.getChildAt(i)
            val control = view as? ControlView ?: continue
            if (view.visibility != View.VISIBLE || !view.isEnabled) continue
            mapToControl(control, x, y)
            if (local[0] < 0 || local[0] >= view.width || local[1] < 0 || local[1] >= view.height) continue
            if (control.tryAcquireTouch(id, local[0], local[1])) return control
        }
        return null
    }

    private fun mapToControl(control: ControlView, x: Float, y: Float) {
        val view = control as View
        local[0] = x - view.x
        local[1] = y - view.y
        val data = control.controlData
        // 摇杆、触控板按屏幕方向输出；按钮、方向键和滚轮按绘制方向命中。
        if (data.rotation != 0f && (data is ControlData.Button || data is ControlData.DPad || data is ControlData.MouseWheel)) {
            inverse.setRotate(-data.rotation, view.width / 2f, view.height / 2f)
            inverse.mapPoints(local)
        }
    }

    fun cancelAll() {
        for (i in 0 until host.childCount) (host.getChildAt(i) as? ControlView)?.cancelAllTouches()
        if (capturedMask != 0) {
            owners.fill(null)
            capturedMask = 0
            onUsageChanged(false)
        }
        game?.cancel()
    }
}

/** SDL 只能收到自己见过 DOWN 的手指，且首尾事件、actionIndex 和 downTime 均相对这条流。 */
private class SurfaceTouchStream(private val surface: View) {
    private var pointers = 0
    private var downTime = 0L
    private val properties = Array(32) { MotionEvent.PointerProperties() }
    private val coords = Array(32) { MotionEvent.PointerCoords() }
    private var last: MotionEvent? = null

    fun down(event: MotionEvent, id: Int) {
        if (pointers == 0) downTime = event.eventTime
        pointers = pointers or (1 shl id)
        forward(event, MotionEvent.ACTION_DOWN, id)
    }

    fun move(event: MotionEvent) {
        if (pointers != 0) forward(event, MotionEvent.ACTION_MOVE)
    }

    fun up(event: MotionEvent, id: Int) {
        if (!contains(id)) return
        forward(event, MotionEvent.ACTION_UP, id)
        pointers = pointers and (1 shl id).inv()
        if (pointers == 0) clear()
    }

    private fun contains(id: Int) = pointers and (1 shl id) != 0

    private fun forward(event: MotionEvent, action: Int, changedId: Int = -1) {
        var count = 0
        var index = 0
        for (i in 0 until event.pointerCount) {
            val id = event.getPointerId(i)
            if (!contains(id)) continue
            if (id == changedId) index = count
            event.getPointerProperties(i, properties[count])
            event.getPointerCoords(i, coords[count])
            count++
        }
        if (count == 0) return
        val masked = when {
            count == 1 -> action
            action == MotionEvent.ACTION_DOWN -> MotionEvent.ACTION_POINTER_DOWN
            action == MotionEvent.ACTION_UP -> MotionEvent.ACTION_POINTER_UP
            else -> action
        }
        val projected = MotionEvent.obtain(
            downTime, event.eventTime, masked or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            count, properties, coords, event.metaState, event.buttonState, event.xPrecision, event.yPrecision,
            event.deviceId, event.edgeFlags, event.source, event.flags
        )
        // 持有最近一次投影供失焦/切换布局时合成 CANCEL，不保留来自上层的事件。
        last?.recycle()
        last = projected
        surface.dispatchTouchEvent(projected)
    }

    fun cancel() {
        val event = last ?: return
        try {
            forward(event, MotionEvent.ACTION_CANCEL)
        } finally {
            clear()
        }
    }

    private fun clear() {
        last?.recycle()
        last = null
        pointers = 0
    }
}
