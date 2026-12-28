package com.app.ralaunch.ui.controls.views

import android.content.Context
import android.graphics.Canvas
import android.os.Handler
import android.view.View
import com.app.ralaunch.utils.controls.ControlsSharedState
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.utils.VibrationManager
import com.app.ralaunch.config.AppConfig
import java.io.File

/**
 * 虚拟触控板控件View
 * 支持触摸滑动操作，使用按钮的所有外观功能
 */
class VirtualTouchPad(
    context: Context,
    data: ControlData,
    private val mInputBridge: ControlInputBridge,
) : View(context), ControlView {

    companion object {

        private const val TOUCHPAD_STATE_IDLE_TIMEOUT = 200L // 毫秒
        private const val TOUCHPAD_CLICK_TIMEOUT = 50L // 毫秒
        private const val TOUCHPAD_MOVE_THRESHOLD = 5 // dp, 移动超过这个距离视为移动操作, 应该用dpToPx转换
    }


    enum class TouchPadState {
        IDLE,
        PENDING,
        DOUBLE_CLICK,
        MOVING,
        PRESS_MOVING
    }

    override var controlData: ControlData = data
        set(value) {
            field = value
            updateAppearance()
            invalidate()
        }

    private val castedData: ControlData.TouchPad
        get() = controlData as ControlData.TouchPad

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

    private val timer = Handler(context.mainLooper)
    private var currentState = TouchPadState.IDLE
    private var activePointerId = -1
    private var heldButton: ControlData.KeyCode? = null
    private val finishClick = Runnable { releaseButton() }
    private val resolvePending = Runnable {
        if (currentState == TouchPadState.PENDING) {
            if (activePointerId != -1) {
                currentState = TouchPadState.PRESS_MOVING
                VibrationManager.vibrateOneShot(50, 30)
                pressButton()
            } else {
                currentState = TouchPadState.IDLE
                click()
            }
        }
    }

    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var remainderX = 0f
    private var remainderY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var currentX = 0f
    private var currentY = 0f

    private var currentMouseButton = ControlData.KeyCode.MOUSE_LEFT


    private val mouseMoveRatio
        get() = AppConfig.c.mouseRightStickSpeed.toFloat() / 100f // 移动距离放大倍数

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

        remainderX = 0f
        remainderY = 0f
        lastX = x
        lastY = y
        currentX = lastX
        currentY = lastY
        initialTouchX = currentX
        initialTouchY = currentY

        // Trigger Press!
        handlePress()
        VibrationManager.vibrateOneShot(50, 30)

        return true
    }

    override fun handleTouchMove(pointerId: Int, x: Float, y: Float) {
        if (activePointerId != pointerId) {
            return
        }

        currentX = x
        currentY = y

        // Trigger Move!
        handleMove()

        // Update last position AFTER handleMove() so delta calculation works
        lastX = currentX
        lastY = currentY
    }

    override fun releaseTouch(pointerId: Int) {
        if (pointerId == activePointerId) {
            activePointerId = -1
            // Trigger Release!
            handleRelease()
        }
    }

    override fun cancelAllTouches() {
        timer.removeCallbacksAndMessages(null)
        activePointerId = -1
        currentState = TouchPadState.IDLE
        releaseButton()
    }

    override fun onDetachedFromWindow() {
        cancelAllTouches()
        super.onDetachedFromWindow()
    }

    private fun pressButton() {
        heldButton = currentMouseButton
        mInputBridge.sendMouseButton(currentMouseButton, true)
    }

    private fun releaseButton() {
        val button = heldButton ?: return
        heldButton = null
        mInputBridge.sendMouseButton(button, false)
    }

    private fun click() {
        pressButton()
        timer.postDelayed(finishClick, TOUCHPAD_CLICK_TIMEOUT)
    }

    private fun moveFromCenter() =
        moveMouseFromCenter(mInputBridge, currentX - width / 2f, currentY - height / 2f, doubleTap = true)

    // SDL 将相对位移截为整数；保留小数，避免慢速滑动时每帧都被截成零。
    private fun moveRelative(dx: Float, dy: Float) {
        val speed = mouseMoveRatio
        remainderX += dx * speed
        remainderY += dy * speed
        val x = remainderX.toInt()
        val y = remainderY.toInt()
        if (x == 0 && y == 0) return
        remainderX -= x
        remainderY -= y
        mInputBridge.sendMouseMove(x.toFloat(), y.toFloat())
    }

    private fun handleMove() {
        when (currentState) {
            TouchPadState.IDLE -> Unit
            TouchPadState.PENDING -> {
                val dx = currentX - initialTouchX
                val dy = currentY - initialTouchY
                val threshold = dpToPx(TOUCHPAD_MOVE_THRESHOLD.toFloat())
                if (dx * dx + dy * dy > threshold * threshold) {
                    currentState = TouchPadState.MOVING
                    timer.removeCallbacks(resolvePending)
                    moveRelative(dx, dy)
                }
            }
            TouchPadState.DOUBLE_CLICK -> moveFromCenter()
            TouchPadState.MOVING, TouchPadState.PRESS_MOVING ->
                moveRelative(currentX - lastX, currentY - lastY)
        }
    }

    private fun handlePress() {
        val button = if (ControlsSharedState.isTouchPadRightButton) {
            ControlData.KeyCode.MOUSE_RIGHT
        } else {
            ControlData.KeyCode.MOUSE_LEFT
        }
        // A new gesture may start before the previous 50 ms click has finished.
        timer.removeCallbacks(finishClick)
        releaseButton()
        if (currentState == TouchPadState.PENDING) {
            timer.removeCallbacks(resolvePending)
            if (button == currentMouseButton) {
                currentState = TouchPadState.DOUBLE_CLICK
                moveFromCenter()
                pressButton()
                return
            }
            // 切换左右键后是两次独立点击，不能沿用上一次的按键进入双击拖动。
            click()
        }
        currentMouseButton = button
        currentState = TouchPadState.PENDING
        timer.postDelayed(resolvePending, TOUCHPAD_STATE_IDLE_TIMEOUT)
    }

    private fun handleRelease() {
        val tap = currentState == TouchPadState.PENDING
        if (tap && castedData.isDoubleClickSimulateJoystick) return
        timer.removeCallbacks(resolvePending)
        currentState = TouchPadState.IDLE
        if (tap) click() else releaseButton()
    }
}
