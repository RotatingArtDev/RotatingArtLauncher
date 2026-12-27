package com.app.ralaunch.ui.controls.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.app.ralaunch.utils.controls.ControlPackManager
import com.app.ralaunch.utils.controls.textures.TextureLoader
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.UUID
import kotlin.math.roundToInt

internal fun packTextures(packId: String, loader: TextureLoader): List<String> {
    val root = ControlPackManager.assetsDirectory(packId)?.toFile() ?: return emptyList()
    return root.walkTopDown()
        .onEnter { !Files.isSymbolicLink(it.toPath()) }
        .filter { it.isFile && !Files.isSymbolicLink(it.toPath()) && loader.isSupportedFormat(it) }
        .map { it.relativeTo(root).invariantSeparatorsPath }
        .sorted()
        .toList()
}

/** Keep the source aspect ratio even though the runtime loader scales to exact dimensions. */
internal fun TextureLoader.preview(file: File, size: Int): Bitmap? {
    val info = getTextureInfo(file.path) ?: return null
    val longest = maxOf(info.width, info.height)
    if (longest <= 0) return loadTexture(file.path, size, size)
    val scale = size.toFloat() / longest
    return loadTexture(file.path, (info.width * scale).roundToInt().coerceAtLeast(1),
        (info.height * scale).roundToInt().coerceAtLeast(1))
}

/** A cancelled picker must not leave a new entry in the pack's texture library. */
internal fun stageTexture(context: Context, uri: Uri): File {
    val resolver = context.contentResolver
    val extension = when (resolver.getType(uri)) {
        "image/svg+xml" -> "svg"
        "image/jpeg" -> "jpg"
        "image/webp" -> "webp"
        "image/bmp", "image/x-ms-bmp" -> "bmp"
        else -> "png"
    }
    val staged = File.createTempFile("texture_", ".$extension", context.cacheDir)
    try {
        val stream = resolver.openInputStream(uri) ?: throw IOException("Cannot open texture")
        stream.use { input -> staged.outputStream().use { input.copyTo(it) } }
        if (TextureLoader.getInstance(context).preview(staged, 640) == null) {
            throw IOException("Invalid texture image")
        }
        return staged
    } catch (e: Exception) {
        staged.delete()
        throw e
    }
}

internal fun importTexture(packId: String, staged: File): String {
    val root = ControlPackManager.createAssetsDirectory(packId) ?: throw IOException("Missing pack")
    val folder = root.resolve("textures")
    if (Files.isSymbolicLink(folder)) throw IOException("Invalid texture directory")
    Files.createDirectories(folder)
    val relativePath = "textures/${UUID.randomUUID()}.${staged.extension}"
    val target = root.resolve(relativePath)
    try {
        Files.copy(staged.toPath(), target)
    } catch (e: IOException) {
        Files.deleteIfExists(target)
        throw e
    }
    return relativePath
}
