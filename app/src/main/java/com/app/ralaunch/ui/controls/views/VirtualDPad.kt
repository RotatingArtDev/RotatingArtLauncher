package com.app.ralaunch.ui.controls.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.utils.VibrationManager
import com.app.ralaunch.utils.controls.sendBinding
import android.graphics.Path
import kotlin.math.max
import kotlin.math.min

/**
 * 虚拟D-Pad控件View
 * 3x3网格布局，包含4个方向按钮（上、右、下、左）
 * 对角位置按下时会同时触发两个相邻的方向键
 */
class VirtualDPad(
    context: Context?,
    data: ControlData,
    private val mInputBridge: ControlInputBridge
) : View(context), ControlView {

    companion object {

        // D-Pad方向索引（仅4个主方向）
        private const val DIR_UP = 0
        private const val DIR_RIGHT = 1
        private const val DIR_DOWN = 2
        private const val DIR_LEFT = 3
        private const val UP = 1 shl DIR_UP
        private const val RIGHT = 1 shl DIR_RIGHT
        private const val DOWN = 1 shl DIR_DOWN
        private const val LEFT = 1 shl DIR_LEFT
        private val CELL_MASKS = intArrayOf(
            UP or LEFT, UP, UP or RIGHT,
            LEFT, 0, RIGHT,
            DOWN or LEFT, DOWN, DOWN or RIGHT
        )
    }


    override var controlData: ControlData = data
        set(value) {
            field = value
            updateAppearance()
            invalidate()
        }

    private val castedData: ControlData.DPad
        get() = controlData as ControlData.DPad

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pressed = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val cells = Array(9) { Path() }
    private val border = RectF()
    private val corners = FloatArray(8)
    private var activePointerId = -1
    private var activeMask = 0

    private fun updateAppearance() {
        fill.color = controlData.bgColor
        fill.alpha = (controlData.opacity * 255).toInt()
        pressed.color = castedData.activeColor
        pressed.alpha = fill.alpha.coerceAtLeast(100)
        stroke.color = controlData.strokeColor
        stroke.alpha = (controlData.borderOpacity * 255).toInt()
        stroke.strokeWidth = dpToPx(controlData.strokeWidth)
        val inset = stroke.strokeWidth / 2f
        border.set(inset, inset, width - inset, height - inset)
        val w = width / 3f
        val h = height / 3f
        val radius = dpToPx(controlData.cornerRadius)
        for (i in cells.indices) {
            val left = (i % 3) * w
            val top = (i / 3) * h
            corners.fill(0f)
            val offset = when (i) {
                0 -> 0
                2 -> 2
                8 -> 4
                6 -> 6
                else -> -1
            }
            if (offset >= 0) {
                corners[offset] = radius
                corners[offset + 1] = radius
            }
            cells[i].rewind()
            cells[i].addRoundRect(left, top, left + w, top + h, corners, Path.Direction.CW)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateAppearance()
    }

    override fun isTouchInBounds(x: Float, y: Float) = containsLocal(x - this.x, y - this.y)

    private fun containsLocal(x: Float, y: Float) = x >= 0 && x <= width && y >= 0 && y <= height

    override fun tryAcquireTouch(pointerId: Int, x: Float, y: Float): Boolean {
        if (activePointerId != -1) return false
        if (!containsLocal(x, y)) return false

        activePointerId = pointerId
        handleTouchAtPosition(x, y)
        VibrationManager.vibrateOneShot(50, 30)
        return true
    }

    override fun handleTouchMove(pointerId: Int, x: Float, y: Float) {
        if (pointerId != activePointerId) return
        handleTouchAtPosition(x, y)
    }

    override fun releaseTouch(pointerId: Int) {
        if (pointerId != activePointerId) return
        activePointerId = -1
        updateButtonStates(0)
    }

    override fun cancelAllTouches() {
        if (activePointerId != -1) {
            activePointerId = -1
            updateButtonStates(0)
        }
    }

    private fun handleTouchAtPosition(x: Float, y: Float) {
        // 确定触摸在3x3网格中的哪个单元格
        val cellWidth = width / 3f
        val cellHeight = height / 3f
        val col = min(2, max(0, (x / cellWidth).toInt()))
        val row = min(2, max(0, (y / cellHeight).toInt()))

        updateButtonStates(CELL_MASKS[row * 3 + col])
    }

    private fun updateButtonStates(mask: Int) {
        if (activeMask == mask) return
        val previous = activeMask
        activeMask = mask
        // 多个方向可绑定同一个键，斜向移到相邻方向时不能提前松开。
        var remaining = previous xor mask
        while (remaining != 0) {
            val key = getKeycode(remaining.countTrailingZeroBits())
            var directions = 0
            for (direction in DIR_UP..DIR_LEFT) {
                if (getKeycode(direction) == key) directions = directions or (1 shl direction)
            }
            remaining = remaining and directions.inv()
            val down = mask and directions != 0
            if (down == (previous and directions != 0)) continue
            mInputBridge.sendBinding(key, down)
            if (down) VibrationManager.vibrateOneShot(30, 20)
        }
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        cancelAllTouches()
        super.onDetachedFromWindow()
    }

    /**
     * 根据方向索引获取对应的按键码
     */
    private fun getKeycode(direction: Int): ControlData.KeyCode {
        return when (direction) {
            DIR_UP -> castedData.upKeycode
            DIR_RIGHT -> castedData.rightKeycode
            DIR_DOWN -> castedData.downKeycode
            DIR_LEFT -> castedData.leftKeycode
            else -> ControlData.KeyCode.UNKNOWN
        }
    }

    // ==================== 绘制 ====================

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        drawRotated(canvas, controlData.rotation) {
            for (i in cells.indices) {
                val mask = CELL_MASKS[i]
                val highlight = mask != 0 && (activeMask and mask) == mask
                canvas.drawPath(cells[i], if (highlight) pressed else fill)
            }
            if (stroke.strokeWidth > 0f) {
                val w = width / 3f
                val h = height / 3f
                for (i in 1..2) {
                    canvas.drawLine(w * i, 0f, w * i, height.toFloat(), stroke)
                    canvas.drawLine(0f, h * i, width.toFloat(), h * i, stroke)
                }
                val radius = dpToPx(controlData.cornerRadius)
                canvas.drawRoundRect(border, radius, radius, stroke)
            }
        }
    }
}
