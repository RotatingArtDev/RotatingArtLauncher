package com.app.ralaunch.ui.controls.views

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.util.Size
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.models.ControlLayout as PackControlLayout
import com.app.ralaunch.utils.controls.ControlPackManager
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import com.app.ralaunch.utils.controls.bridges.ControlInputSession

/** 游戏、编辑器和预览共用的控件宿主。游戏触摸与编辑手势互斥。 */
class ControlLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {
    companion object SnapGuide {
        internal const val GRID_SIZE = 50
        internal const val MAX_SNAP_THRESHOLD = GRID_SIZE / 2

        internal fun gridLines(length: Int) = (length / 2 % GRID_SIZE)..length step GRID_SIZE

        internal fun nearestGridLine(position: Int, center: Int): Int =
            center + Math.round((position - center).toFloat() / GRID_SIZE) * GRID_SIZE
    }

    private var previewSize: Size? = null
    internal constructor(context: Context, width: Int, height: Int) : this(context) {
        previewSize = Size(width, height)
    }

    init {
        clipChildren = false
        clipToPadding = false
        isFocusable = false
    }

    private var changeListener: OnControlChangedListener? = null
    private var editListener: EditControlListener? = null
    private val router = ControlTouchRouter(this) { changeListener?.onControlInUse(it) }
    private var editor: ControlEditGesture? = null
    private var session: ControlInputSession? = null
    private var canvasWidth = 0
    private var canvasHeight = 0

    var currentLayout: PackControlLayout? = null
        private set

    var inputBridge: ControlInputBridge? = null
        set(value) {
            if (field === value) return
            field = value
            if (value == null) clearControls() else currentLayout?.let(::loadLayout)
        }

    private var showControls by mutableStateOf(true)
    var isControlsVisible: Boolean
        get() = showControls
        set(value) {
            if (showControls == value) return
            if (!value) cancelActiveInput()
            // 保留宿主参与父层的分指分发，浮层拖动时其他手指仍能操作游戏。
            showControls = value
            invalidate()
        }

    var isModifiable: Boolean = false
        set(value) {
            if (field == value) return
            cancelActiveInput()
            field = value
            editor = if (value) ControlEditGesture(
                this,
                onDrag = { changeListener?.onControlDragging(it) },
                onClick = { editListener?.onEditControl(it.controlData) },
                onCommit = { control, left, top ->
                    control.controlData.x = left.toFloat() / canvasWidth
                    control.controlData.y = top.toFloat() / canvasHeight
                    changeListener?.onControlChanged()
                }
            ) else null
            for (i in 0 until childCount) configureMode(getChildAt(i))
        }

    private fun configureMode(view: View) {
        // “游戏中可见”仅影响绘制；隐藏热区仍接收输入，编辑时始终可见。
        view.alpha = if (isModifiable || (view as ControlView).controlData.isVisible) 1f else 0f
        view.setOnTouchListener(editor)
    }

    fun setSDLSurface(sdlSurface: View?) {
        router.surface = sdlSurface
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = !isModifiable || !showControls

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean =
        if (isModifiable && showControls) super.onTouchEvent(event) else router.dispatch(event, showControls)

    override fun dispatchDraw(canvas: Canvas) {
        if (!showControls) return
        editor?.drawGrid(canvas)
        super.dispatchDraw(canvas)
        editor?.drawGuides(canvas)
    }

    /** 释放捕获、延时手势、保持键和模拟轴；在移除任何子 View 前执行。 */
    fun cancelActiveInput() {
        editor?.cancel()
        router.cancelAll()
        session?.reset()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) cancelActiveInput()
    }

    override fun onDetachedFromWindow() {
        cancelActiveInput()
        super.onDetachedFromWindow()
    }

    fun loadLayout(layout: PackControlLayout?): Boolean {
        clearControls()
        val output = inputBridge ?: return false
        currentLayout = layout ?: return false
        if (layout.controls.isEmpty()) return false
        val inputs = ControlInputSession(output)
        session = inputs
        val assets = ControlPackManager.assetsDirectory(layout.id)?.toFile()
        for (data in layout.controls) {
            val control = createControl(data, inputs.newSource())
            control.setPackAssetsDir(assets)
            val view = control as View
            view.isFocusable = false
            configureMode(view)
            // 控件包坐标以画布左上角为原点，不随界面方向镜像。
            addView(view, LayoutParams(0, 0, Gravity.TOP or Gravity.LEFT))
        }
        canvasWidth = 0 // 下一次测量时按实际画布统一定位。
        return true
    }

    fun loadLayoutFromPackManager(): Boolean = loadLayout(ControlPackManager.currentLayout)

    private fun createControl(data: ControlData, input: ControlInputBridge): ControlView = when (data) {
        is ControlData.Button -> VirtualButton(context, data, input)
        is ControlData.Joystick -> VirtualJoystick(context, data, input)
        is ControlData.TouchPad -> VirtualTouchPad(context, data, input)
        is ControlData.MouseWheel -> VirtualMouseWheel(context, data, input)
        is ControlData.Text -> VirtualText(context, data, input)
        is ControlData.RadialMenu -> VirtualRadialMenu(context, data, input)
        is ControlData.DPad -> VirtualDPad(context, data, input)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = previewSize?.width ?: MeasureSpec.getSize(widthMeasureSpec)
        val height = previewSize?.height ?: MeasureSpec.getSize(heightMeasureSpec)
        if (width > 0 && height > 0 && (canvasWidth != width || canvasHeight != height)) {
            editor?.cancel()
            canvasWidth = width
            canvasHeight = height
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                val data = (child as ControlView).controlData
                val params = child.layoutParams as LayoutParams
                params.leftMargin = (data.x * width).toInt()
                params.topMargin = (data.y * height).toInt()
                // 文件格式中宽高都以画布高度为基准，以保持控件比例。
                params.width = (data.width * height).toInt()
                params.height = (data.height * height).toInt()
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun clearControls() {
        cancelActiveInput()
        session = null
        removeAllViews()
        currentLayout = null
    }

    fun toggleControlsVisible() {
        isControlsVisible = !isControlsVisible
    }

    fun resetAllToggles() {
        for (i in 0 until childCount) (getChildAt(i) as? VirtualButton)?.resetToggle()
    }

    fun setEditControlListener(listener: EditControlListener?) {
        editListener = listener
    }

    fun setOnControlChangedListener(listener: OnControlChangedListener?) {
        changeListener = listener
    }

    fun interface EditControlListener {
        fun onEditControl(data: ControlData?)
    }

    interface OnControlChangedListener {
        fun onControlChanged()
        fun onControlDragging(isDragging: Boolean) {}
        fun onControlInUse(inUse: Boolean) {}
    }
}
