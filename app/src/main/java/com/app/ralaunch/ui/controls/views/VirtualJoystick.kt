package com.app.ralaunch.ui.controls.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.utils.VibrationManager
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import com.app.ralaunch.utils.controls.sendBinding
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 虚拟摇杆View
 * 支持8方向移动，触摸拖拽控制
 */
class VirtualJoystick(
    context: Context,
    data: ControlData,
    private val mInputBridge: ControlInputBridge
) : View(context), ControlView {

    override var controlData: ControlData = data
        set(value) {
            field = value
            updateAppearance()
            invalidate()
        }

    private val castedData: ControlData.Joystick
        get() = controlData as ControlData.Joystick
    
    private val baseTexture = ControlBackgroundTexture(this)
    private val knobTexture = ControlBackgroundTexture(this)
    private val baseBounds = RectF()
    private val knobBounds = RectF()
    private val baseClip = Path()
    private val knobClip = Path()
    private var mouseDown = false

    override fun setPackAssetsDir(dir: File?) {
        baseTexture.setPackAssetsDir(dir)
        knobTexture.setPackAssetsDir(dir)
    }

    companion object {

        // 8个方向常量（对应游戏中的实际方向）
        const val DIR_NONE: Int = -1
        const val DIR_UP: Int = 0 // 上 (W)
        const val DIR_UP_RIGHT: Int = 1 // 右上 (W+D)
        const val DIR_RIGHT: Int = 2 // 右 (D)
        const val DIR_DOWN_RIGHT: Int = 3 // 右下 (S+D)
        const val DIR_DOWN: Int = 4 // 下 (S)
        const val DIR_DOWN_LEFT: Int = 5 // 左下 (S+A)
        const val DIR_LEFT: Int = 6 // 左 (A)
        const val DIR_UP_LEFT: Int = 7 // 左上 (W+A)

        private const val STICK_BACKGROUND_SIZE = 0.75f // 背景圆占摇杆半径的比例

        // 死区（防止漂移）- 改为较小值以提高触摸灵敏度
        private const val DEADZONE_PERCENT = 0.05f
        private const val DEADZONE_KEYBOARD_PERCENT = 0.4f

        // 8方向角度映射表（从角度计算结果映射到实际方向）
        // 角度计算：0度=正右, 90度=正上, 180度=正左, 270度=正下
        private val ANGLE_TO_DIR = intArrayOf(
            DIR_RIGHT,  // 0: 正右 (0度)
            DIR_UP_RIGHT,  // 1: 右上 (45度)
            DIR_UP,  // 2: 正上 (90度)
            DIR_UP_LEFT,  // 3: 左上 (135度)
            DIR_LEFT,  // 4: 正左 (180度)
            DIR_DOWN_LEFT,  // 5: 左下 (225度)
            DIR_DOWN,  // 6: 正下 (270度)
            DIR_DOWN_RIGHT // 7: 右下 (315度)
        )
    }


    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var idleColor = 0
    private var drawBorder = false

    // 摇杆状态
    private var mCenterX = 0f
    private var mCenterY = 0f
    private var mStickX = 0f
    private var mStickY = 0f
    private var mRadius = 0f
    private var mStickRadius = 0f
    private var mCurrentDirection: Int = DIR_NONE
    private var mIsTouching = false
    private var mActivePointerId = -1 // 跟踪的触摸点 ID

    private var directionBindings = emptyArray<Array<ControlData.KeyCode>>()

    private fun updateAppearance() {
        val data = castedData
        val keys = data.joystickKeys
        fun binding(first: Int, second: Int = -1): Array<ControlData.KeyCode> {
            val primary = keys.getOrNull(first) ?: ControlData.KeyCode.UNKNOWN
            val secondary = keys.getOrNull(second)
            return if (secondary == null || secondary == primary) arrayOf(primary) else arrayOf(primary, secondary)
        }
        // Index zero is DIR_NONE. Diagonals retain vertical-before-horizontal dispatch.
        directionBindings = arrayOf(
            emptyArray(), binding(0), binding(0, 1), binding(1), binding(2, 1),
            binding(2), binding(2, 3), binding(3), binding(0, 3)
        )
        val dark = Color.luminance(data.bgColor) < 0.5f
        val custom = Color.alpha(data.strokeColor) > 0
        val alpha = (data.opacity * 255).toInt()
        idleColor = if (dark) -0x828283 else Color.LTGRAY
        basePaint.color = -0x828283
        borderPaint.color = if (custom) data.strokeColor else if (dark) Color.WHITE else Color.BLACK
        borderPaint.alpha = if (custom) (data.borderOpacity * 255).toInt() else (alpha * 0.3f).toInt()
        borderPaint.strokeWidth = dpToPx(if (custom) data.strokeWidth else 1.5f)
        drawBorder = data.strokeWidth > 0 || !custom
        highlightPaint.color = Color.WHITE
        highlightPaint.alpha = ((data.stickOpacity * 255).toInt() * 0.4f).toInt()
        highlightPaint.strokeWidth = dpToPx(1f)
        val r = mRadius * STICK_BACKGROUND_SIZE
        baseBounds.set(mCenterX - r, mCenterY - r, mCenterX + r, mCenterY + r)
        baseClip.rewind()
        baseClip.addCircle(mCenterX, mCenterY, r, Path.Direction.CW)
        mStickRadius = mRadius * data.stickKnobSize
        knobBounds.set(-mStickRadius, -mStickRadius, mStickRadius, mStickRadius)
        knobClip.rewind()
        knobClip.addCircle(0f, 0f, mStickRadius, Path.Direction.CW)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)

        // 强制保持正方形（取最小边）
        val size = min(measuredWidth, measuredHeight)
        setMeasuredDimension(size, size)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)

        // 由于已经强制为正方形，w 和 h 应该相等
        mCenterX = w / 2f
        mCenterY = h / 2f
        mRadius = min(w, h) / 2f


        updateAppearance()
        resetStick()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = castedData
        val texture = data.texture
        drawRotated(canvas, data.rotation) {
            val base = if (mIsTouching && texture.backgroundPressed.enabled) texture.backgroundPressed else texture.background
            val knob = if (mIsTouching && texture.knobPressed.enabled) texture.knobPressed else texture.knob
            val radius = mRadius * STICK_BACKGROUND_SIZE
            val textured = baseTexture.draw(canvas, base, baseBounds, data.opacity, baseClip)
            if (!textured) {
                val alpha = (data.opacity * 255).toInt()
                basePaint.alpha = if (knob.enabled) alpha else (alpha * 0.8f).toInt()
                canvas.drawCircle(mCenterX, mCenterY, radius, basePaint)
                if (!knob.enabled && drawBorder) canvas.drawCircle(mCenterX, mCenterY, radius, borderPaint)
            }
            if (mStickRadius <= 0f) return@drawRotated
            // Move the canvas, not the cached path and bitmap bounds.
            canvas.save()
            canvas.translate(mStickX, mStickY)
            if (!knobTexture.draw(canvas, knob, knobBounds, data.stickOpacity, knobClip)) {
                knobPaint.color = when {
                    textured -> -0x828283
                    mIsTouching -> 0xFF6200EE.toInt()
                    else -> idleColor
                }
                knobPaint.alpha = (data.stickOpacity * 255).toInt()
                canvas.drawCircle(0f, 0f, mStickRadius, knobPaint)
                if (!textured) canvas.drawCircle(0f, 0f, mStickRadius * 0.8f, highlightPaint)
            }
            canvas.restore()
        }
    }

    override fun isTouchInBounds(x: Float, y: Float): Boolean {
        val dx = x - this.x - mCenterX
        val dy = y - this.y - mCenterY
        return dx * dx + dy * dy <= mRadius * mRadius
    }

    // ==================== ControlView 接口方法 ====================

    override fun tryAcquireTouch(pointerId: Int, x: Float, y: Float): Boolean {
        // 如果已经在跟踪一个触摸点，拒绝新的
        if (mIsTouching) {
            return false
        }

        // 检查触摸点是否在圆形区域内
        val dx = x - mCenterX
        val dy = y - mCenterY
        val distance = sqrt((dx * dx + dy * dy).toDouble()).toFloat()

        // 只响应圆形区域内的触摸
        if (distance > mRadius) {
            return false
        }

        // 记录触摸点
        mActivePointerId = pointerId

        mIsTouching = true
        handleMove(x, y)
        VibrationManager.vibrateOneShot(50, 30)
        return true
    }

    override fun handleTouchMove(pointerId: Int, x: Float, y: Float) {
        if (!mIsTouching || mActivePointerId != pointerId) {
            return
        }
        handleMove(x, y)
    }

    override fun releaseTouch(pointerId: Int) {
        if (pointerId == mActivePointerId && mIsTouching) {
            mActivePointerId = -1
            handleRelease()
            mIsTouching = false
        }
    }

    override fun cancelAllTouches() {
        mActivePointerId = -1
        if (!mIsTouching && !mouseDown && mCurrentDirection == DIR_NONE) return
        mIsTouching = false
        handleRelease()
    }

    override fun onDetachedFromWindow() {
        cancelAllTouches()
        super.onDetachedFromWindow()
    }

    private fun getAngleForDirection(direction: Int): Float {
        return when (direction) {
            DIR_RIGHT -> 0f
            DIR_UP_RIGHT -> 45f
            DIR_UP -> 90f
            DIR_UP_LEFT -> 135f
            DIR_LEFT -> 180f
            DIR_DOWN_LEFT -> 225f
            DIR_DOWN -> 270f
            DIR_DOWN_RIGHT -> 315f
            else -> -1f
        }
    }

    private fun handleMove(touchX: Float, touchY: Float) {
        // 输入方向使用原始触摸坐标（不受旋转影响）
        val dx = touchX - mCenterX
        val dy = touchY - mCenterY
        val distance = sqrt((dx * dx + dy * dy).toDouble()).toFloat()

        // 计算视觉位置：如果画布有旋转，需要对触摸坐标做反向旋转
        // 这样在旋转画布上绘制时，摇杆圆心能准确出现在手指位置
        var visDx = dx
        var visDy = dy
        if (castedData.rotation != 0f) {
            val rad = Math.toRadians(-castedData.rotation.toDouble())
            val cos = cos(rad).toFloat()
            val sin = sin(rad).toFloat()
            visDx = dx * cos - dy * sin
            visDy = dx * sin + dy * cos
        }

        // 计算摇杆位置（限制在背景圆范围内，与视觉边界一致）
        val maxDistance = mRadius * STICK_BACKGROUND_SIZE
        if (distance > maxDistance) {
            // 触摸点超出摇杆圆，限制在边缘
            val ratio = maxDistance / distance
            mStickX = mCenterX + visDx * ratio
            mStickY = mCenterY + visDy * ratio
        } else {
            // 触摸点在摇杆圆内，摇杆小圆点跟随触摸点（提供视觉反馈）
            // 注意：即使在死区内，小圆点也会移动，但不会触发输入事件（由后续的死区检测处理）
            mStickX = mCenterX + visDx
            mStickY = mCenterY + visDy
        }


        // 根据模式发送不同的输入事件
        when (castedData.mode) {
            ControlData.Joystick.Mode.MOUSE -> {
                val active = distance >= mRadius * DEADZONE_PERCENT
                setMouseDown(active)
                if (active) moveMouseFromCenter(mInputBridge, dx, dy)
            }
            ControlData.Joystick.Mode.GAMEPAD -> {
                // SDL控制器模式：发送模拟摇杆输入
                sendSDLStick(dx, dy, distance, maxDistance)
            }
            ControlData.Joystick.Mode.KEYBOARD -> {
                // 键盘模式：沿用原有输入路径，只将视觉位置改为离散方向
                val newDirection = calculateDirection(dx, dy, distance)
                updateKeyboardStickPosition(newDirection)
                updateDirection(newDirection)
            }
        }

        postInvalidateOnAnimation()
    }

    private fun handleRelease() {
        resetStick()

        // 根据模式执行不同的释放操作
        when (castedData.mode) {
            ControlData.Joystick.Mode.MOUSE -> {
                // 鼠标模式
                setMouseDown(false)
                mCurrentDirection = DIR_NONE
            }
            ControlData.Joystick.Mode.KEYBOARD -> {
                // 键盘模式：释放按键和组合键
                updateDirection(DIR_NONE)
            }
            ControlData.Joystick.Mode.GAMEPAD -> {
                // SDL控制器模式：摇杆回中
                if (castedData.isRightStick) {
                    mInputBridge.sendXboxRightStick(0.0f, 0.0f)
                } else {
                    mInputBridge.sendXboxLeftStick(0.0f, 0.0f)
                }
                mCurrentDirection = DIR_NONE
            }
        }

        postInvalidateOnAnimation()
    }

    private fun resetStick() {
        mStickX = mCenterX
        mStickY = mCenterY
    }

    private fun updateKeyboardStickPosition(direction: Int) {
        if (direction == DIR_NONE) {
            resetStick()
            return
        }

        val angle = Math.toRadians(getAngleForDirection(direction).toDouble())
        val snapDistance = mRadius * STICK_BACKGROUND_SIZE
        val screenDx = cos(angle).toFloat() * snapDistance
        val screenDy = -sin(angle).toFloat() * snapDistance

        var localDx = screenDx
        var localDy = screenDy
        if (castedData.rotation != 0f) {
            val rotation = Math.toRadians(-castedData.rotation.toDouble())
            val cosRotation = cos(rotation).toFloat()
            val sinRotation = sin(rotation).toFloat()
            localDx = screenDx * cosRotation - screenDy * sinRotation
            localDy = screenDx * sinRotation + screenDy * cosRotation
        }

        mStickX = mCenterX + localDx
        mStickY = mCenterY + localDy
    }

    /**
     * 计算摇杆方向（8方向）
     * 优化算法：使用角度映射表确保方向准确
     */
    private fun calculateDirection(dx: Float, dy: Float, distance: Float): Int {
        // 死区检测 - 小范围内不触发方向
        if (distance < mRadius * DEADZONE_KEYBOARD_PERCENT) {
            return DIR_NONE
        }


        // 计算角度（0度为正右方，逆时针）
        // 注意：屏幕坐标系y轴向下为正，所以dy取负使得向上为负角度
        var angle = atan2(-dy.toDouble(), dx.toDouble()) * 180 / Math.PI


        // 标准化角度到0-360度
        if (angle < 0) angle += 360.0


        // 将360度分成8个扇区（每个45度）
        // 添加22.5度偏移使得每个方向占据45度的中心区域
        // 例如：正右方(0度)占据[-22.5, 22.5]度，右上方(45度)占据[22.5, 67.5]度
        val angleIndex = ((angle + 22.5) / 45.0).toInt() % 8


        // 使用映射表转换为实际方向
        val direction: Int = ANGLE_TO_DIR[angleIndex]

        return direction
    }

    private fun updateDirection(direction: Int) {
        if (direction == mCurrentDirection) return

        // 切换到斜向时保留已按住的方向，避免重复触发滚轮或特殊操作。
        val previous = directionBindings[mCurrentDirection + 1]
        val next = directionBindings[direction + 1]
        for (key in previous) {
            if (key !in next) mInputBridge.sendBinding(key, false)
        }
        for (key in next) {
            if (key !in previous) mInputBridge.sendBinding(key, true)
        }
        mCurrentDirection = direction
    }

    private fun setMouseDown(down: Boolean) {
        if (mouseDown == down) return
        mouseDown = down
        mInputBridge.sendMouseButton(ControlData.KeyCode.MOUSE_LEFT, down)
    }

    /**
     * 发送SDL控制器摇杆输入（SDL控制器模式）
     * 将摇杆偏移量转换为标准化的模拟摇杆值
     */
    private fun sendSDLStick(dx: Float, dy: Float, distance: Float, maxDistance: Float) {
        // 标准化偏移量到 [-1, 1] 范围
        var normalizedX = 0.0f
        var normalizedY = 0.0f

        // 死区处理：在死区内返回0，死区外进行平滑映射
        val deadzone: Float = mRadius * DEADZONE_PERCENT
        if (distance > deadzone) {
            // 计算超出死区的距离比例
            val adjustedDistance = distance - deadzone
            val adjustedMax = maxDistance - deadzone
            var ratio = adjustedDistance / adjustedMax

            // 限制在 [0, 1] 范围
            if (ratio > 1.0f) ratio = 1.0f

            // 应用方向
            normalizedX = (dx / distance) * ratio
            normalizedY = (dy / distance) * ratio
        }

        // 发送到对应的Xbox摇杆（左或右）
        if (castedData.isRightStick) {
            mInputBridge.sendXboxRightStick(normalizedX, normalizedY)
        } else {
            mInputBridge.sendXboxLeftStick(normalizedX, normalizedY)
        }
    }
}
