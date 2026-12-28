package com.app.ralaunch.ui.controls.views

import android.view.View
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge

/** 触控板双击和右摇杆使用同一个游戏画布坐标系，分屏和旋转后不沿用旧的屏幕尺寸。 */
internal fun View.moveMouseFromCenter(bridge: ControlInputBridge, dx: Float, dy: Float) {
    val viewport = parent as? View ?: rootView
    if (viewport.width <= 0 || viewport.height <= 0) return
    val settings = AppConfig.value
    val speed = settings.mouseRightStickSpeed / 100f
    fun axis(size: Int, delta: Float, negative: Float, positive: Float): Float {
        val center = size * 0.5f
        val min = center * (1f - negative.coerceIn(0f, 1f))
        val max = center * (1f + positive.coerceIn(0f, 1f))
        return (center + delta * speed).coerceIn(min, max).coerceAtMost(size - 1f)
    }
    bridge.sendMousePosition(
        axis(viewport.width, dx, settings.mouseRightStickRangeLeft, settings.mouseRightStickRangeRight),
        axis(viewport.height, dy, settings.mouseRightStickRangeTop, settings.mouseRightStickRangeBottom)
    )
}
