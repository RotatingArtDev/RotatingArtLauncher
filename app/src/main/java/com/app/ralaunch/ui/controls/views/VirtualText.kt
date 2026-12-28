package com.app.ralaunch.ui.controls.views

import android.content.Context
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import java.io.File

/**
 * 虚拟文本控件View
 * 显示文本内容，不支持按键映射，使用按钮的所有外观功能
 */
class VirtualText(
    context: Context?,
    data: ControlData,
    private val mInputBridge: ControlInputBridge?
) : View(context), ControlView {

    override var controlData: ControlData = data
        set(value) {
            field = value
            updateAppearance()
            invalidate()
        }

    private val castedData: ControlData.Text
        get() = controlData as ControlData.Text

    private val label = ControlLabel(this)
    private val face = ControlFace(this)

    override fun setPackAssetsDir(dir: File?) = face.texture.setPackAssetsDir(dir)

    private fun updateAppearance() {
        face.update(controlData)
        label.update(controlData.textColor, controlData.textOpacity)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateAppearance()
    }

    override fun isTouchInBounds(x: Float, y: Float) = face.hitTest(x, y, face::contains)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawRotated(canvas, controlData.rotation) {
            val text = castedData.displayText
            face.draw(canvas, castedData.texture.background, controlData.opacity, text.isNotEmpty())
            label.draw(canvas, text)
        }
    }

    // ==================== ControlView 接口方法 ====================

    override fun tryAcquireTouch(pointerId: Int, x: Float, y: Float): Boolean {
        // 文本控件不处理触摸
        return false
    }

    override fun handleTouchMove(pointerId: Int, x: Float, y: Float) {
        // 文本控件不处理触摸
    }

    override fun releaseTouch(pointerId: Int) {
        // 文本控件不处理触摸
    }

    override fun cancelAllTouches() {
        // 文本控件不处理触摸
    }

    override fun onTouchEvent(event: MotionEvent?) = false
}
