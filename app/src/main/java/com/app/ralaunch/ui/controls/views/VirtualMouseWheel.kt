package com.app.ralaunch.ui.controls.views

import android.content.Context
import android.graphics.Canvas
import android.view.View
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.utils.VibrationManager
import java.io.File
import kotlin.math.abs

/**
 * 虚拟鼠标滚轮控件View
 * 支持滚轮滑动操作，通过垂直滑动发送鼠标滚轮事件
 * 向上滑动 = 向上滚动（正值），向下滑动 = 向下滚动（负值）
 */
class VirtualMouseWheel(
    context: Context,
    data: ControlData,
    private val mInputBridge: ControlInputBridge,
) : View(context), ControlView {

    private fun triggerVibration() {
        VibrationManager.vibrateOneShot(10, 20)
    }

    override var controlData: ControlData = data
        set(value) {
            field = value
            updateAppearance()
            invalidate()
        }

    private val castedData: ControlData.MouseWheel
        get() = controlData as ControlData.MouseWheel

    private val face = ControlFace(this)

    override fun setPackAssetsDir(dir: File?) = face.texture.setPackAssetsDir(dir)

    private fun updateAppearance() {
        face.update(controlData)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateAppearance()
    }

    override fun isTouchInBounds(x: Float, y: Float) = face.hitTest(x, y, face::contains)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawRotated(canvas, controlData.rotation) {
            face.draw(canvas, castedData.texture.background, controlData.opacity)
        }
    }

    // 触摸状态
    private var activePointerId = -1 // 跟踪的触摸点 ID
    private var lastTouchX = 0f // 上一次触摸的X坐标（用于水平模式）
    private var lastTouchY = 0f // 上一次触摸的Y坐标（用于垂直模式）
    private var accumulatedScrollDelta = 0f // 累积的滚动增量

    // ==================== ControlView 接口方法 ====================

    override fun tryAcquireTouch(pointerId: Int, x: Float, y: Float): Boolean {
        // 如果已经在跟踪一个触摸点，拒绝新的
        if (activePointerId != -1) {
            return false
        }

        // 验证触摸点是否在控件的实际形状内
        if (!face.contains(x, y)) {
            return false
        }

        // 记录触摸点
        activePointerId = pointerId
        lastTouchX = x
        lastTouchY = y
        accumulatedScrollDelta = 0f

        // 触摸按下时提供轻微反馈
        triggerVibration()

        return true
    }

    override fun handleTouchMove(pointerId: Int, x: Float, y: Float) {
        if (activePointerId != pointerId) {
            return
        }

        // 根据方向计算移动增量
        val delta = when (castedData.orientation) {
            ControlData.MouseWheel.Orientation.VERTICAL -> {
                // 垂直模式：上滑为正值，下滑为负值
                lastTouchY - y
            }
            ControlData.MouseWheel.Orientation.HORIZONTAL -> {
                // 水平模式：左滑为正值，右滑为负值（更符合触摸板习惯）
                lastTouchX - x
            }
        }

        // 如果启用了反转方向，则反转delta
        val finalDelta = if (castedData.reverseDirection) -delta else delta

        // 累积滚动增量
        accumulatedScrollDelta += finalDelta

        // 获取配置的灵敏度阈值
        val scrollThreshold = castedData.scrollSensitivity

        // 当累积的增量超过阈值时，发送滚轮事件
        if (abs(accumulatedScrollDelta) >= scrollThreshold) {
            // 计算滚轮滚动方向和次数
            val scrollAmount = (accumulatedScrollDelta / scrollThreshold).toInt()

            // 发送滚轮事件
            // 正值 = 向上滚动，负值 = 向下滚动
            val scrollY = scrollAmount.toFloat() * castedData.scrollRatio
            if (scrollY != 0f) {
                mInputBridge.sendMouseWheel(scrollY)

                // 提供触觉反馈
                triggerVibration()

                // 减去已处理的增量
                accumulatedScrollDelta -= scrollAmount * scrollThreshold
            }
        }

        // 更新上一次的触摸位置
        lastTouchX = x
        lastTouchY = y
    }

    override fun releaseTouch(pointerId: Int) {
        if (pointerId == activePointerId) {
            activePointerId = -1
            accumulatedScrollDelta = 0f
        }
    }

    override fun cancelAllTouches() {
        activePointerId = -1
        accumulatedScrollDelta = 0f
    }

    override fun onDetachedFromWindow() {
        cancelAllTouches()
        super.onDetachedFromWindow()
    }
}
