package com.app.ralaunch.ui.controls.layouts

import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.controls.ControlPackManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import java.nio.file.Path
import kotlin.io.path.createTempFile
import kotlin.io.path.deleteIfExists
import kotlin.io.path.inputStream
import kotlin.io.path.outputStream

/** 每次传输独占临时文件，文件选择器返回的流也只在 IO 线程读写。 */
private suspend fun <T> Context.withPackZip(block: suspend (Path) -> T): Result<T> =
    withContext(Dispatchers.IO) {
        try {
            val zip = createTempFile(cacheDir.toPath(), "control-pack-", ".zip")
            try {
                Result.success(block(zip))
            } finally {
                runCatching { zip.deleteIfExists() }.onFailure { Timber.w(it, "Cannot clean %s", zip) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

internal suspend fun exportPackToZip(context: Context, uri: Uri, packId: String) {
    val result = context.withPackZip { zip ->
        ControlPackManager.export(packId, zip).getOrThrow()
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException(uri.toString())
        output.use { sink -> zip.inputStream().use { it.copyTo(sink) } }
    }
    val message = result.fold(
        onSuccess = { Strings.layouts.exportSuccess },
        onFailure = { Strings.layouts.exportFailed(it.message.orEmpty()) }
    )
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

internal suspend fun importPackFromUri(context: Context, uri: Uri, onSuccess: () -> Unit) {
    val result = context.withPackZip { zip ->
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException(uri.toString())
        input.use { source -> zip.outputStream().use { source.copyTo(it) } }
        ControlPackManager.install(zip).getOrThrow()
    }
    val message = result.fold(
        onSuccess = { pack ->
            onSuccess()
            Strings.layouts.importSuccess(pack.name)
        },
        onFailure = { Strings.layouts.importFailed(it.message.orEmpty()) }
    )
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
