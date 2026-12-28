package com.app.ralaunch.ui.controls.views

import android.view.View
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import kotlin.math.sqrt

internal fun mouseRangeRadius(shortSide: Float, fraction: Float): Float =
    shortSide * 0.5f * fraction.coerceIn(0.01f, 1f)

/** 鼠标摇杆和触控板双击共用画布坐标，只有双击模拟摇杆受圆形范围限制。 */
internal fun View.moveMouseFromCenter(
    bridge: ControlInputBridge, dx: Float, dy: Float, doubleTap: Boolean = false
) {
    val viewport = parent as? View ?: rootView
    val width = viewport.width
    val height = viewport.height
    if (width <= 0 || height <= 0) return
    val settings = AppConfig.value
    var scale = settings.mouseRightStickSpeed / 100f
    if (doubleTap && settings.mouseRangeEnabled) {
        val radius = mouseRangeRadius(minOf(width, height).toFloat(), settings.mouseRangeRadius)
        val distance = sqrt(dx * dx + dy * dy)
        if (distance * scale > radius) scale = radius / distance
    }
    bridge.sendMousePosition(
        (width * 0.5f + dx * scale).coerceIn(0f, width - 1f),
        (height * 0.5f + dy * scale).coerceIn(0f, height - 1f)
    )
}
