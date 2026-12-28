package com.app.ralaunch.utils.controls.textures

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.withSave
import kotlin.math.min

/** 每个纹理层独立缓存绘制状态。透明像素命中与绘制使用同一变换。 */
internal class TextureRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()
    private val inverse = Matrix()
    private val point = FloatArray(2)
    private val bounds = RectF()
    private var image: Bitmap? = null
    private var style: TextureConfig? = null

    private fun prepare(bitmap: Bitmap, config: TextureConfig, area: RectF) {
        if (image === bitmap && style == config && bounds == area) return
        if (style?.tintColor != config.tintColor) {
            paint.colorFilter = if (config.tintColor == 0) null else {
                PorterDuffColorFilter(config.tintColor, PorterDuff.Mode.SRC_IN)
            }
        }
        image = bitmap
        style = config
        bounds.set(area)
        if (config.scaleMode == TextureConfig.ScaleMode.TILE) {
            paint.shader = BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            return
        }
        paint.shader = null
        val padding = min(area.width(), area.height()) * config.padding
        val sx = (area.width() - 2 * padding) / bitmap.width
        val sy = (area.height() - 2 * padding) / bitmap.height
        val cx = area.centerX()
        val cy = area.centerY()
        val scale = when (config.scaleMode) {
            TextureConfig.ScaleMode.FIT -> minOf(sx, sy)
            TextureConfig.ScaleMode.FILL -> maxOf(sx, sy)
            else -> 1f
        }
        val stretch = config.scaleMode == TextureConfig.ScaleMode.STRETCH
        matrix.setTranslate(-bitmap.width / 2f, -bitmap.height / 2f)
        matrix.postScale(if (stretch) sx else scale, if (stretch) sy else scale)
        if (config.rotation != 0f) matrix.postRotate(config.rotation)
        if (config.flipHorizontal || config.flipVertical) {
            matrix.postScale(if (config.flipHorizontal) -1f else 1f, if (config.flipVertical) -1f else 1f)
        }
        matrix.postTranslate(cx, cy)
    }

    fun render(canvas: Canvas, bitmap: Bitmap, config: TextureConfig, area: RectF, clip: Path, opacity: Float) {
        prepare(bitmap, config, area)
        paint.alpha = (255f * config.opacity.coerceIn(0f, 1f) * opacity.coerceIn(0f, 1f)).toInt()
        canvas.withSave {
            if (config.clipToShape) clipPath(clip)
            if (paint.shader != null) drawRect(area, paint) else drawBitmap(bitmap, this@TextureRenderer.matrix, paint)
        }
    }

    fun hits(bitmap: Bitmap, config: TextureConfig, area: RectF, x: Float, y: Float): Boolean {
        prepare(bitmap, config, area)
        if (config.scaleMode == TextureConfig.ScaleMode.TILE) {
            point[0] = x.mod(bitmap.width.toFloat())
            point[1] = y.mod(bitmap.height.toFloat())
        } else {
            if (!matrix.invert(inverse)) return false
            point[0] = x
            point[1] = y
            inverse.mapPoints(point)
        }
        if (point[0] < 0 || point[0] >= bitmap.width || point[1] < 0 || point[1] >= bitmap.height) return false
        return Color.alpha(bitmap.getPixel(point[0].toInt(), point[1].toInt())) > 50
    }
}
