package com.app.ralaunch.ui.controls.views

import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.app.ralaunch.utils.controls.textures.TextureConfig
import com.app.ralaunch.utils.controls.textures.TextureLoader
import com.app.ralaunch.utils.controls.textures.TextureRenderer
import com.app.ralaunch.utils.controls.textures.resolveTextureAsset
import java.io.File

internal class ControlBackgroundTexture(private val view: View) {
    private var assetsDir: File? = null
    private var asset: File? = null
    private var assetPath: String? = null
    private val clipPath = Path()
    private val circleBounds = RectF()

    fun setPackAssetsDir(dir: File?) {
        assetsDir = dir
        assetPath = null
        view.invalidate()
    }

    /** A null corner radius selects the inscribed circle. Returns false for a solid fill fallback. */
    fun draw(
        canvas: Canvas,
        config: TextureConfig,
        bounds: RectF,
        opacity: Float,
        cornerRadius: Float?
    ): Boolean {
        if (!config.enabled || bounds.isEmpty) return false
        if (assetPath != config.path) {
            asset = resolveTextureAsset(assetsDir ?: return false, config.path)
            assetPath = config.path
        }
        val file = asset ?: return false
        clipPath.rewind()
        val target = if (cornerRadius == null) {
            val radius = minOf(bounds.width(), bounds.height()) / 2f
            val x = bounds.centerX()
            val y = bounds.centerY()
            circleBounds.set(x - radius, y - radius, x + radius, y + radius)
            clipPath.addCircle(x, y, radius, Path.Direction.CW)
            circleBounds
        } else {
            clipPath.addRoundRect(bounds, cornerRadius, cornerRadius, Path.Direction.CW)
            bounds
        }
        val bitmap = TextureLoader.getInstance(view.context)
            .loadTexture(file.path, target.width().toInt(), target.height().toInt()) ?: return false
        if (bitmap.isRecycled) return false
        if (config.scaleMode == TextureConfig.ScaleMode.TILE) {
            TextureRenderer.renderTiled(canvas, bitmap, config, target, clipPath, opacity)
        } else {
            TextureRenderer.render(canvas, bitmap, config, target, clipPath, opacity)
        }
        return true
    }
}
