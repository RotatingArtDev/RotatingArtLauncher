package com.app.ralaunch.ui.screen

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.installer.GameFile
import com.app.ralaunch.utils.installer.GameInstaller
import com.app.ralaunch.utils.installer.InstallProgress
import kotlin.io.path.Path
import kotlin.io.path.name
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * 导入槽位：SAF 过滤的 MIME 类型（文件有效性由内容检测判断）
 */
internal enum class ImportSlot(val mimeTypes: Array<String>) {
    GAME(
        mimeTypes = arrayOf(
            "application/zip",
            "application/x-zip-compressed",
            "application/x-sh",
            "text/x-sh",
            "application/octet-stream"
        )
    ),
    MOD_LOADER(
        mimeTypes = arrayOf(
            "application/zip",
            "application/x-zip-compressed",
            "application/octet-stream"
        )
    )
}

internal data class PickedFile(val displayName: String, val gameFile: GameFile, val detectedName: String)

internal data class GameInstallState(
    val gameFile: PickedFile? = null,
    val modLoaderFile: PickedFile? = null,
    val loadingSlot: ImportSlot? = null,
    val installation: InstallProgress? = null,
    val errorMessage: String? = null
) {
    val isImporting get() = installation != null
    val busy get() = isImporting || loadingSlot != null
    val canStart get() = !busy && gameFile != null
    val canCancel get() = installation?.canCancel == true
}

/** 进程级导入任务，页面切换或旋转不会打断安装。 */
internal object GameInstallController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(GameInstallState())
    val state = mutableState.asStateFlow()
    private var task: Job? = null

    fun pick(context: Context, uri: Uri, slot: ImportSlot) {
        if (state.value.busy) return
        val appContext = context.applicationContext
        scope.launch {
            mutableState.update { it.copy(loadingSlot = slot, errorMessage = null) }
            try {
                val picked = withContext(Dispatchers.IO) {
                    val name = queryDisplayName(appContext, uri)?.takeIf { it.isNotBlank() }
                        ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
                        ?: Strings.importScreen.selectedFile
                    val file = GameFile.of(appContext, uri)
                    val definition = when (slot) {
                        ImportSlot.GAME -> GameInstaller.detectGame(file)?.definition
                        ImportSlot.MOD_LOADER -> GameInstaller.detectModLoader(file)?.definition
                    }
                    definition?.let { PickedFile(Path(name).name, file, it.detectedName) }
                }
                mutableState.update {
                    when {
                        picked == null -> it.copy(errorMessage = if (slot == ImportSlot.GAME) {
                            Strings.importScreen.unsupportedGameFile
                        } else {
                            Strings.importScreen.unsupportedModLoaderFile
                        })
                        slot == ImportSlot.GAME -> it.copy(gameFile = picked)
                        else -> it.copy(modLoaderFile = picked)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "读取 SAF 文件失败: $uri")
                mutableState.update { it.copy(errorMessage = Strings.importScreen.readFailed) }
            } finally {
                mutableState.update { it.copy(loadingSlot = null) }
            }
        }
    }

    fun startImport(appContext: Context) {
        val selection = state.value
        if (selection.busy) return
        val game = selection.gameFile ?: return
        mutableState.value = selection.copy(
            installation = InstallProgress(Strings.importScreen.preparing, 0), errorMessage = null
        )
        task = scope.launch {
            try {
                val result = GameInstaller.install(game.gameFile, selection.modLoaderFile?.gameFile) { event ->
                    mutableState.update { it.copy(installation = event) }
                }
                val message = when (result) {
                    is GameInstaller.Result.Success -> {
                        mutableState.value = GameInstallState()
                        Strings.importScreen.addedSuccess
                    }
                    is GameInstaller.Result.Failure -> {
                        mutableState.value = selection.copy(errorMessage = result.message)
                        Strings.importScreen.failed(result.message)
                    }
                }
                Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) {
                mutableState.value = selection.copy(errorMessage = Strings.installer.cancelled)
                throw e
            } finally {
                task = null
            }
        }
    }

    fun cancel() {
        if (state.value.canCancel) task?.cancel()
    }

    fun clearModLoader() {
        if (!state.value.busy) mutableState.update { it.copy(modLoaderFile = null, errorMessage = null) }
    }

    fun dismissError() {
        mutableState.update { it.copy(errorMessage = null) }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
