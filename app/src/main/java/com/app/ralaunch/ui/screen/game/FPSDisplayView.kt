package com.app.ralaunch.ui.screen.game

import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.models.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 全屏透明层，只在性能面板内开始拖动。 */
class FPSDisplayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 42f
        textAlign = Paint.Align.CENTER
        setShadowLayer(4f, 2f, 2f, Color.BLACK)
    }
    private val smallPaint = Paint(textPaint).apply {
        textSize *= 0.85f
        color = Color.rgb(200, 200, 200)
    }
    private val backgroundPaint = Paint().apply { color = Color.argb(160, 0, 0, 0) }
    private val lineHeight = textPaint.descent() - textPaint.ascent()
    private val bounds = RectF()
    private var lines = emptyList<String>()
    private var fixedX = AppConfig.c.fpsDisplayX
    private var fixedY = AppConfig.c.fpsDisplayY
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var pointer = MotionEvent.INVALID_POINTER_ID
    private var downX = 0f
    private var downY = 0f
    private var startX = 0f
    private var startY = 0f
    private var dragging = false
    private var started = false
    private var aggregatedVisible = false
    private var configJob: Job? = null
    private var samplingJob: Job? = null

    init {
        visibility = GONE
    }

    fun start() {
        started = true
        refreshVisibility()
        observeConfig()
    }

    fun stop() {
        started = false
        stopObserving()
        visibility = GONE
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        observeConfig()
    }

    override fun onDetachedFromWindow() {
        aggregatedVisible = false
        stopObserving()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        aggregatedVisible = isVisible
        updateSampling()
    }

    private fun observeConfig() {
        if (!started || !isAttachedToWindow || configJob != null) return
        configJob = CoroutineScope(Dispatchers.Main.immediate).launch {
            AppConfig.flowOf(AppSettings::fpsDisplayEnabled).collect { refreshVisibility() }
        }
    }

    private fun stopObserving() {
        configJob?.cancel()
        configJob = null
        stopSampling()
    }

    fun refreshVisibility() {
        visibility = if (AppConfig.c.fpsDisplayEnabled) VISIBLE else GONE
        updateSampling()
    }

    private fun updateSampling() {
        if (!started || !isAttachedToWindow || !aggregatedVisible || visibility != VISIBLE) {
            stopSampling()
            return
        }
        if (samplingJob?.isActive == true) return
        val sampler = GamePerformanceSampler(context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager)
        samplingJob = CoroutineScope(Dispatchers.Main.immediate).launch {
            while (isActive) {
                val next = withContext(Dispatchers.IO) { sampler.sample() }
                if (next != lines) {
                    lines = next
                    var widest = textPaint.measureText(lines.first())
                    for (i in 1 until lines.size) widest = maxOf(widest, smallPaint.measureText(lines[i]))
                    bounds.set(0f, 0f, widest + 24f, lineHeight * lines.size + 24f)
                    placePanel()
                    postInvalidateOnAnimation()
                }
                delay(200L)
            }
        }
    }

    private fun stopSampling() {
        samplingJob?.cancel()
        samplingJob = null
        finishDrag(save = false)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        placePanel()
    }

    private fun placePanel() {
        bounds.offsetTo(
            (if (fixedX >= 0f) fixedX else 100f).coerceIn(0f, (width - bounds.width()).coerceAtLeast(0f)),
            (if (fixedY >= 0f) fixedY else 100f).coerceIn(0f, (height - bounds.height()).coerceAtLeast(0f))
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (!started || !bounds.contains(event.x, event.y)) return false
            pointer = event.getPointerId(0)
            downX = event.x
            downY = event.y
            startX = bounds.left
            startY = bounds.top
            return true
        }
        if (pointer == MotionEvent.INVALID_POINTER_ID) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val i = event.findPointerIndex(pointer)
                if (i < 0) {
                    finishDrag(save = false)
                    return true
                }
                val dx = event.getX(i) - downX
                val dy = event.getY(i) - downY
                if (!dragging && dx * dx + dy * dy > slop * slop) {
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) {
                    fixedX = (startX + dx).coerceAtLeast(0f)
                    fixedY = (startY + dy).coerceAtLeast(0f)
                    placePanel()
                    fixedX = bounds.left
                    fixedY = bounds.top
                    postInvalidateOnAnimation()
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                if (event.getPointerId(event.actionIndex) == pointer) finishDrag(save = true)
            }
            MotionEvent.ACTION_CANCEL -> finishDrag(save = false)
        }
        return true
    }

    private fun finishDrag(save: Boolean) {
        pointer = MotionEvent.INVALID_POINTER_ID
        if (!dragging) return
        dragging = false
        parent?.requestDisallowInterceptTouchEvent(false)
        if (save) {
            AppConfig.updateSave { it.copy(fpsDisplayX = fixedX, fpsDisplayY = fixedY) }
        } else {
            fixedX = AppConfig.c.fpsDisplayX
            fixedY = AppConfig.c.fpsDisplayY
            placePanel()
            postInvalidateOnAnimation()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (lines.isEmpty()) return
        canvas.drawRect(bounds, backgroundPaint)
        val x = bounds.centerX()
        val firstBaseline = bounds.top + 12f - textPaint.ascent()
        for (i in lines.indices) {
            canvas.drawText(lines[i], x, firstBaseline + lineHeight * i, if (i == 0) textPaint else smallPaint)
        }
    }
}
