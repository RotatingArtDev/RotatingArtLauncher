package com.app.ralaunch.ui.screen

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.saveable.Saver
import com.app.ralaunch.models.GameItem
import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.runtime.RuntimeSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

@Serializable
internal data class EnvironmentField(val name: String, val value: String, val unset: Boolean) {
    fun isValid(fields: List<EnvironmentField>): Boolean =
        name.isNotBlank() && '=' !in name && '\u0000' !in name && fields.count { it.name == name } == 1
}

@Serializable
internal data class GameEditDraft(
    val name: String,
    val description: String,
    val renderer: String?,
    val runtime: RuntimeSelection,
    val modules: List<String>,
    val environment: List<EnvironmentField>,
    val iconUri: String? = null,
    val removeIcon: Boolean = false
) {
    constructor(game: GameItem) : this(
        game.displayedName, game.displayedDescription, game.rendererOverride, game.runtime,
        game.enabledModules, game.gameEnvVars.map { (key, value) -> EnvironmentField(key, value.orEmpty(), value == null) }
    )

    companion object {
        val saver = Saver<GameEditDraft, String>(
            save = { Json.encodeToString(serializer(), it) },
            restore = { Json.decodeFromString(serializer(), it) }
        )
    }

    suspend fun save(game: GameItem, resolver: ContentResolver) = withContext(Dispatchers.IO) {
        val directory = GameManager.directory(game.id).toFile()
        val bitmap = iconUri?.let { decodeIcon(resolver, Uri.parse(it)) }
        // 新文件与配置一起提交，避免覆盖安装包自带的图标或复用旧图片缓存。
        withContext(NonCancellable) {
            val icon = bitmap?.let { File.createTempFile("ral-icon-", ".png", directory) }
            try {
                if (icon != null) {
                    icon.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                }
                GameManager.configure(game.id) {
                    displayedName = name.trim()
                    displayedDescription = description
                    rendererOverride = renderer
                    runtime = this@GameEditDraft.runtime
                    enabledModules = modules
                    gameEnvVars = environment.associate { it.name to if (it.unset) null else it.value }
                    if (icon != null || removeIcon) iconPathRelative = icon?.name
                }
            } catch (e: Exception) {
                icon?.delete()
                throw e
            }
            if (icon != null || removeIcon) {
                game.iconPathRelative?.takeIf { it.matches(Regex("ral-icon-[0-9]+\\.png")) }
                    ?.let { File(directory, it).delete() }
            }
        }
    }
}

internal class IconReadException(cause: Exception) : IOException(cause)

private fun decodeIcon(resolver: ContentResolver, uri: Uri): Bitmap = try {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val size = info.size
        val scale = maxOf(size.width, size.height) / 512.0
        if (scale > 1) {
            decoder.setTargetSize((size.width / scale).toInt().coerceAtLeast(1), (size.height / scale).toInt().coerceAtLeast(1))
        }
    }
} catch (e: Exception) {
    throw IconReadException(e)
}
