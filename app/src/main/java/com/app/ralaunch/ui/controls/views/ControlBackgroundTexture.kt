package com.app.ralaunch.ui.controls.views

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.app.ralaunch.utils.controls.textures.TextureConfig
import com.app.ralaunch.utils.controls.textures.TextureLoader
import com.app.ralaunch.utils.controls.textures.TextureRenderer
import com.app.ralaunch.utils.controls.textures.resolveTextureAsset
import java.io.File

/** One display slot per layer. The loader owns the bitmap; never recycle it here. */
internal class ControlBackgroundTexture(private val view: View) {
    private var assetsDir: File? = null
    private var path: String? = null
    private var width = 0
    private var height = 0
    private var bitmap: Bitmap? = null
    private val renderer by lazy(LazyThreadSafetyMode.NONE) { TextureRenderer() }

    fun setPackAssetsDir(dir: File?) {
        assetsDir = dir
        path = null
        bitmap = null
        view.invalidate()
    }

    fun load(assetPath: String, w: Int, h: Int): Bitmap? {
        val dir = assetsDir ?: return null
        if (w <= 0 || h <= 0 || assetPath.isEmpty()) return null
        if (path != assetPath || w != width || h != height || bitmap?.isRecycled == true) {
            path = assetPath
            width = w
            height = h
            bitmap = resolveTextureAsset(dir, assetPath)?.let {
                TextureLoader.getInstance(view.context).loadTexture(it.path, w, h)
            }
        }
        return bitmap
    }

    fun draw(canvas: Canvas, config: TextureConfig, bounds: RectF, opacity: Float, clip: Path): Boolean {
        if (!config.enabled) return false
        val image = load(config.path, bounds.width().toInt(), bounds.height().toInt()) ?: return false
        renderer.render(canvas, image, config, bounds, clip, opacity)
        return true
    }

    fun hits(config: TextureConfig, bounds: RectF, x: Float, y: Float): Boolean {
        if (!config.enabled) return true
        val image = load(config.path, bounds.width().toInt(), bounds.height().toInt()) ?: return true
        return renderer.hits(image, config, bounds, x, y)
    }
}
