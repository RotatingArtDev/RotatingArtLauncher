package com.app.ralaunch.ui.controls.layouts

import android.net.Uri
import android.widget.Toast
import com.app.ralaunch.R
import com.app.ralaunch.utils.controls.ControlPackManager
import java.nio.file.Files
import kotlin.io.path.deleteIfExists

/**
 * 导出控件包为 ZIP 文件
 */
internal suspend fun exportPackToZip(
    context: android.content.Context,
    uri: Uri,
    packId: String
) {
    try {
        val tempFile = context.cacheDir.toPath().resolve("export_temp.zip")

        val result = ControlPackManager.export(packId, tempFile)

        result.onSuccess { exportedFile ->
            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                Files.newInputStream(exportedFile).use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
            }
            Toast.makeText(context, context.getString(R.string.control_export_success), Toast.LENGTH_SHORT).show()
        }.onFailure { error ->
            Toast.makeText(context, context.getString(R.string.control_export_failed, error.message ?: ""), Toast.LENGTH_SHORT).show()
        }

        tempFile.deleteIfExists()
    } catch (e: Exception) {
        Toast.makeText(context, context.getString(R.string.control_export_failed, e.message ?: ""), Toast.LENGTH_SHORT).show()
    }
}

/**
 * 从 URI 导入控件包
 */
internal suspend fun importPackFromUri(
    context: android.content.Context,
    uri: Uri,
    onSuccess: () -> Unit
) {
    try {
        val tempFile = context.cacheDir.toPath().resolve("import_temp.zip")

        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            Files.newOutputStream(tempFile).use { outputStream ->
                inputStream.copyTo(outputStream)
            }
        }

        val result = ControlPackManager.install(tempFile)

        result.onSuccess { packInfo ->
            onSuccess()
            Toast.makeText(context, context.getString(R.string.control_import_success, packInfo.name), Toast.LENGTH_SHORT).show()
        }.onFailure { error ->
            Toast.makeText(context, context.getString(R.string.control_import_failed, error.message ?: ""), Toast.LENGTH_SHORT).show()
        }

        tempFile.deleteIfExists()

    } catch (e: Exception) {
        Toast.makeText(context, context.getString(R.string.control_import_failed, e.message ?: ""), Toast.LENGTH_SHORT).show()
    }
}
