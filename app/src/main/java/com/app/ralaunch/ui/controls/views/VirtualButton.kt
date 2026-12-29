package com.app.ralaunch.ui.controls.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.utils.VibrationManager
import com.app.ralaunch.utils.controls.ControlsSharedState
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import com.app.ralaunch.utils.controls.sendBinding
import java.io.File

/**
 * 虚拟按钮View
 * 支持普通按钮和切换按钮（Toggle）
 */
class VirtualButton(
    context: Context?,
    data: ControlData,
    private val mInputBridge: ControlInputBridge
) : View(context), ControlView {

    override var controlData: ControlData = data
        set(value) {
            field = value
            updateAppearance()
            invalidate()
        }
    
    private val castedData: ControlData.Button
        get() = controlData as ControlData.Button

    private val face = ControlFace(this)
    private val label = ControlLabel(this)
    private var automaticBorder = false

    override fun setPackAssetsDir(dir: File?) = face.texture.setPackAssetsDir(dir)

    // 按钮状态
    private var mIsPressed = false
    private var mIsToggled = false
    private var mActivePointerId = -1 // 跟踪的触摸点 ID

    var isPressedState: Boolean
        get() = mIsPressed
        set(pressed) {
            if (mIsPressed != pressed) {
                mIsPressed = pressed
                postInvalidateOnAnimation()
            }
        }

    private fun updateAppearance() {
        val data = castedData
        face.update(data)
        val gamepad = data.keycode.type == ControlData.KeyType.GAMEPAD
        if (gamepad) face.fill.color = -0x828283
        automaticBorder = Color.alpha(data.strokeColor) == 0
        if (automaticBorder) {
            face.border.color = if (Color.luminance(data.bgColor) < 0.5f) Color.WHITE else Color.BLACK
            face.border.strokeWidth = dpToPx(1f)
        }
        val size = when {
            gamepad -> 0f
            data.keycode == ControlData.KeyCode.SPECIAL_TOUCHPAD_RIGHT_BUTTON -> 32f
            else -> 16f
        }
        label.update(data.textColor, data.textOpacity, gamepad, size)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateAppearance()
    }

    override fun onDetachedFromWindow() {
        cancelAllTouches()
        super.onDetachedFromWindow()
    }

    override fun isTouchInBounds(x: Float, y: Float) = face.hitTest(x, y, ::isLocalTouchInBounds)

    private fun isLocalTouchInBounds(x: Float, y: Float): Boolean {
        if (!face.contains(x, y)) return false
        val texture = castedData.texture
        val config = if (mIsToggled && texture.toggled.enabled) texture.toggled else texture.normal
        return !castedData.useTextureAlphaHitTest || face.texture.hits(config, face.bounds, x, y)
    }

    // ==================== ControlView 接口方法 ====================

    override fun tryAcquireTouch(pointerId: Int, x: Float, y: Float): Boolean {
        // 如果已经在跟踪一个触摸点，拒绝新的
        if (mActivePointerId != -1) {
            return false
        }

        // 验证触摸点是否在控件的实际形状内
        if (!isLocalTouchInBounds(x, y)) {
            return false
        }

        // 记录触摸点
        mActivePointerId = pointerId
        handlePress()
        VibrationManager.vibrateOneShot(50, 30)
        return true
    }

    override fun handleTouchMove(pointerId: Int, x: Float, y: Float) {
        // 按钮不需要处理移动事件
    }

    override fun releaseTouch(pointerId: Int) {
        if (pointerId == mActivePointerId) {
            mActivePointerId = -1
            handleRelease()
        }
    }

    override fun cancelAllTouches() {
        mActivePointerId = -1
        if (mIsPressed) handleRelease()
        resetToggle()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = castedData
        drawRotated(canvas, data.rotation) {
            val active = mIsPressed || mIsToggled
            val multiplier = if (active) 1.2f else 1f
            val texture = data.texture
            val config = when {
                !isEnabled && texture.disabled.enabled -> texture.disabled
                mIsToggled && texture.toggled.enabled -> texture.toggled
                mIsPressed && texture.pressed.enabled -> texture.pressed
                else -> texture.normal
            }
            val textured = face.texture.draw(canvas, config, face.bounds, data.opacity, face.outline)
            val circle = data.shape == ControlData.Button.Shape.CIRCLE
            val gamepadCircle = circle && data.keycode.type == ControlData.KeyType.GAMEPAD
            if (gamepadCircle && !textured) {
                val x = face.bounds.centerX()
                val y = face.bounds.centerY()
                face.fill.color = if (active) data.bgColor else -0x828283
                face.fill.alpha = (data.opacity * 255 * 0.4f).toInt()
                canvas.drawCircle(x, y, face.radius * 0.88f, face.fill)
                face.fill.color = if (active) Color.WHITE else -0x828283
                face.fill.alpha = (data.opacity * 255).toInt()
                canvas.drawCircle(x, y, face.radius * 0.7f, face.fill)
            } else {
                if (!textured) {
                    face.fill.alpha = (data.opacity * 255 * multiplier).toInt().coerceAtMost(255)
                    canvas.drawPath(face.outline, face.fill)
                }
                if (circle && textured) {
                    if (!gamepadCircle) {
                        face.border.color = data.strokeColor
                        face.border.strokeWidth = dpToPx(data.strokeWidth)
                        face.border.alpha = (data.borderOpacity * 255).toInt()
                        canvas.drawPath(face.outline, face.border)
                    }
                } else if (automaticBorder || data.strokeWidth > 0) {
                    val strength = if (automaticBorder) 0.6f else 1f
                    face.border.alpha = (data.borderOpacity * 255 * strength * multiplier).toInt().coerceAtMost(255)
                    canvas.drawPath(face.outline, face.border)
                }
            }
            if (textured) return@drawRotated
            val text = if (data.keycode == ControlData.KeyCode.SPECIAL_TOUCHPAD_RIGHT_BUTTON) {
                if (ControlsSharedState.isTouchPadRightButton) "◑" else "◐"
            } else data.name
            if (text.isNotEmpty()) {
                canvas.save()
                if (circle) {
                    canvas.clipPath(face.outline)
                } else {
                    val padding = dpToPx(2f)
                    canvas.clipRect(padding, padding, width - padding, height - padding)
                }
                label.draw(canvas, text)
                canvas.restore()
            }
        }
    }

    private fun handlePress() {
        mIsPressed = true

        if (castedData.keycode.type == ControlData.KeyType.SPECIAL) {
            mInputBridge.sendBinding(castedData.keycode, true)
            postInvalidateOnAnimation()
            return
        }

        if (castedData.isToggle) {
            // 切换按钮：切换状态
            mIsToggled = !mIsToggled
            mInputBridge.sendBinding(castedData.keycode, mIsToggled)
        } else {
            // 普通按钮：按下
            mInputBridge.sendBinding(castedData.keycode, true)
        }

        postInvalidateOnAnimation()
    }

    private fun handleRelease() {
        mIsPressed = false

        if (!castedData.isToggle) {
            // 普通按钮：释放
            mInputBridge.sendBinding(castedData.keycode, false)
        }

        // 切换按钮不在释放时发送事件
        postInvalidateOnAnimation()
    }

    /**
     * 重置切换按钮状态
     */
    fun resetToggle() {
        if (mIsToggled) {
            mIsToggled = false
            mInputBridge.sendBinding(castedData.keycode, false)
            postInvalidateOnAnimation()
        }
    }
}
