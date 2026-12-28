package com.app.ralaunch.ui.controls.views

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Typeface
import android.text.TextPaint
import android.view.View
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.utils.controls.textures.TextureConfig

internal fun View.dpToPx(dp: Float) = dp * resources.displayMetrics.density

internal inline fun View.drawRotated(canvas: Canvas, degrees: Float, draw: () -> Unit) {
    if (degrees == 0f) return draw()
    val save = canvas.save()
    canvas.rotate(degrees, width / 2f, height / 2f)
    try {
        draw()
    } finally {
        canvas.restoreToCount(save)
    }
}

/** Rebuild the outline and its hit region only on layout or editor changes. */
internal class ControlFace(private val view: View) {
    val texture = ControlBackgroundTexture(view)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    val bounds = RectF()
    val outline = Path()
    private val clip = Region()
    private val region = Region()
    private val parentBounds = Rect()
    private var circle = false
    val radius get() = minOf(bounds.width(), bounds.height()) / 2f

    fun update(data: ControlData) {
        fill.color = data.bgColor
        fill.alpha = (data.opacity * 255).toInt()
        border.color = data.strokeColor
        border.alpha = (data.borderOpacity * 255).toInt()
        border.strokeWidth = view.dpToPx(data.strokeWidth)
        val w = view.width
        val h = view.height
        bounds.set(0f, 0f, w.toFloat(), h.toFloat())
        outline.rewind()
        circle = (data is ControlData.Text && data.shape == ControlData.Text.Shape.CIRCLE) ||
            (data is ControlData.Button && data.shape == ControlData.Button.Shape.CIRCLE)
        when {
            circle -> {
                val r = radius
                val x = bounds.centerX()
                val y = bounds.centerY()
                outline.addCircle(x, y, r, Path.Direction.CW)
                // Buttons map the full image before clipping; text uses an inscribed image.
                if (data is ControlData.Text) bounds.set(x - r, y - r, x + r, y + r)
                return
            }
            data is ControlData.Button && data.shape == ControlData.Button.Shape.POLYGON -> {
                val points = data.polygonPoints
                if (points.size < 3) {
                    outline.addRect(bounds, Path.Direction.CW)
                } else {
                    outline.moveTo(points[0].x * w, points[0].y * h)
                    for (i in 1 until points.size) outline.lineTo(points[i].x * w, points[i].y * h)
                    outline.close()
                }
            }
            else -> {
                val corner = view.dpToPx(data.cornerRadius)
                outline.addRoundRect(bounds, corner, corner, Path.Direction.CW)
            }
        }
        clip.set(0, 0, w, h)
        region.setPath(outline, clip)
    }

    fun contains(x: Float, y: Float): Boolean {
        if (circle) {
            val dx = x - bounds.centerX()
            val dy = y - bounds.centerY()
            return dx * dx + dy * dy <= radius * radius
        }
        return x >= 0 && y >= 0 && region.contains(x.toInt(), y.toInt())
    }

    inline fun hitTest(x: Float, y: Float, test: (Float, Float) -> Boolean): Boolean {
        view.getHitRect(parentBounds)
        return test(x - parentBounds.left, y - parentBounds.top)
    }

    fun draw(canvas: Canvas, config: TextureConfig, opacity: Float, solidFallback: Boolean = true) {
        if (!texture.draw(canvas, config, bounds, opacity, outline)) {
            if (!solidFallback) return
            canvas.drawPath(outline, fill)
        }
        canvas.drawPath(outline, border)
    }
}

/** A single centered label, laid out again only if its text, bounds or style changes. */
internal class ControlLabel(private val view: View) {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val bounds = Rect()
    private var measured: String? = null
    private var baseline = 0f
    private var preferredSize = 0f

    fun update(color: Int, opacity: Float, bold: Boolean = false, sizeDp: Float = 0f) {
        paint.color = color
        paint.alpha = (opacity * 255).toInt()
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        preferredSize = view.dpToPx(sizeDp)
        measured = null
    }

    fun draw(canvas: Canvas, text: String) {
        if (text.isEmpty()) return
        if (measured != text) {
            measured = text
            if (preferredSize == 0f) {
                paint.textSize = 20f
                paint.getTextBounds(text, 0, text.length, bounds)
                val aspect = bounds.width() / bounds.height().coerceAtLeast(1).toFloat()
                paint.textSize = minOf(view.height / 2f, view.width / aspect.coerceAtLeast(1f))
            } else {
                paint.textSize = preferredSize
                if (preferredSize == view.dpToPx(16f)) {
                    val available = (view.width - view.dpToPx(4f)).coerceAtLeast(0f)
                    val width = paint.measureText(text)
                    if (width > available) paint.textSize *= available / width
                }
            }
            baseline = view.height / 2f - (paint.descent() + paint.ascent()) / 2f
        }
        canvas.drawText(text, view.width / 2f, baseline, paint)
    }
}
