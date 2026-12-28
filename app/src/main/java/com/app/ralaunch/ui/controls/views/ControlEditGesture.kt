package com.app.ralaunch.ui.controls.views

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout.LayoutParams
import com.app.ralaunch.config.AppConfig
import kotlin.math.abs

/** 编辑模式只允许一个拖动目标。仅在 UP 提交坐标，取消时丢弃预览位移。 */
internal class ControlEditGesture(
    private val host: ControlLayout,
    private val onDrag: (Boolean) -> Unit,
    private val onClick: (ControlView) -> Unit,
    private val onCommit: (ControlView, Int, Int) -> Unit
) : View.OnTouchListener {
    private val slop = ViewConfiguration.get(host.context).scaledTouchSlop.toFloat()
    private var target: View? = null
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private val horizontal = SnapAxis()
    private val vertical = SnapAxis()
    private val grid = Paint().apply { color = 0x28FFFFFF; strokeWidth = 1f }
    private val center = Paint().apply { color = 0x44FFFFFF; strokeWidth = 1.5f }
    private val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC00E5FF.toInt()
        strokeWidth = 1.5f
        pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (target != null) return false
            target = view
            downX = event.rawX
            downY = event.rawY
            (view as? VirtualButton)?.isPressedState = true
            return true
        }
        if (view !== target) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!dragging && dx * dx + dy * dy > slop * slop) {
                    dragging = true
                    (view as? VirtualButton)?.isPressedState = false
                    view.alpha = 0.6f
                    horizontal.prepare(host, view, true)
                    vertical.prepare(host, view, false)
                    onDrag(true)
                }
                if (dragging) {
                    val threshold = AppConfig.c.controlSnapThresholdPx.coerceIn(0, ControlLayout.MAX_SNAP_THRESHOLD)
                    view.translationX = horizontal.snap(view.left + dx.toInt(), view.width, threshold) - view.left.toFloat()
                    view.translationY = vertical.snap(view.top + dy.toInt(), view.height, threshold) - view.top.toFloat()
                    host.postInvalidateOnAnimation()
                }
            }
            MotionEvent.ACTION_UP -> {
                val wasDragging = dragging
                val left = view.left + view.translationX.toInt()
                val top = view.top + view.translationY.toInt()
                cancel()
                if (wasDragging) {
                    val params = view.layoutParams as LayoutParams
                    params.leftMargin = left
                    params.topMargin = top
                    view.layoutParams = params
                    onCommit(view as ControlView, left, top)
                } else {
                    onClick(view as ControlView)
                }
            }
            MotionEvent.ACTION_CANCEL -> cancel()
        }
        return true
    }

    fun cancel() {
        val view = target ?: return
        target = null
        (view as? VirtualButton)?.isPressedState = false
        if (!dragging) return
        dragging = false
        view.alpha = 1f
        view.translationX = 0f
        view.translationY = 0f
        host.postInvalidateOnAnimation()
        onDrag(false)
    }

    fun drawGrid(canvas: Canvas) {
        if (!dragging) return
        for (x in ControlLayout.gridLines(host.width)) {
            canvas.drawLine(x.toFloat(), 0f, x.toFloat(), host.height.toFloat(), if (x == host.width / 2) center else grid)
        }
        for (y in ControlLayout.gridLines(host.height)) {
            canvas.drawLine(0f, y.toFloat(), host.width.toFloat(), y.toFloat(), if (y == host.height / 2) center else grid)
        }
    }

    fun drawGuides(canvas: Canvas) {
        if (!dragging) return
        val x = horizontal.guide
        val y = vertical.guide
        if (x >= 0) canvas.drawLine(x, 0f, x, host.height.toFloat(), guide)
        if (y >= 0) canvas.drawLine(0f, y, host.width.toFloat(), y, guide)
    }
}

/** 每个轴只缓存一次其他控件的边缘和中心，MOVE 路径不创建列表或 Pair。 */
private class SnapAxis {
    private var targets = IntArray(0)
    private var size = 0
    private var center = 0
    private var distance = 0
    private var result = 0
    var guide = -1f
        private set

    fun prepare(host: ControlLayout, selected: View, horizontal: Boolean) {
        center = (if (horizontal) host.width else host.height) / 2
        if (targets.size < host.childCount * 3) targets = IntArray(host.childCount * 3)
        size = 0
        for (i in 0 until host.childCount) {
            val view = host.getChildAt(i)
            if (view === selected || view.visibility != View.VISIBLE) continue
            val start = if (horizontal) view.left else view.top
            val length = if (horizontal) view.width else view.height
            targets[size++] = start
            targets[size++] = start + length / 2
            targets[size++] = start + length
        }
    }

    fun snap(start: Int, length: Int, threshold: Int): Int {
        guide = -1f
        if (threshold == 0) return start
        result = start
        distance = threshold + 1
        consider(start, ControlLayout.nearestGridLine(start, center), 0)
        consider(start, center, length / 2)
        for (i in 0 until size) {
            consider(start, targets[i], 0)
            consider(start, targets[i], length)
            consider(start, targets[i], length / 2)
        }
        return result
    }

    private fun consider(start: Int, line: Int, offset: Int) {
        val delta = abs(start + offset - line)
        if (delta < distance) {
            result = line - offset
            distance = delta
            guide = line.toFloat()
        }
    }
}
