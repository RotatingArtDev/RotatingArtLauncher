package com.app.ralaunch.ui.screen

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.ralaunch.models.GameItem
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.installer.GameDefinition
import com.app.ralaunch.utils.installer.GameFile
import com.app.ralaunch.utils.installer.GameInstaller
import com.app.ralaunch.utils.installer.InstallProgress
import kotlin.io.path.Path
import kotlin.io.path.name
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

internal data class PickedFile(val displayName: String, val gameFile: GameFile, val definition: GameDefinition)

internal data class GameInstallState(
    val gameFile: PickedFile? = null,
    val modLoaderFile: PickedFile? = null,
    val loadingSlot: ImportSlot? = null,
    val installation: InstallProgress? = null,
    val failedTerminal: String? = null,
    val errorMessage: String? = null
) {
    val showsProgress get() = installation != null
    val failed get() = failedTerminal != null
    val busy get() = showsProgress || loadingSlot != null
    fun canStart(updating: Boolean) = !busy && (if (updating) modLoaderFile else gameFile) != null
    val canCancel get() = installation?.canCancel == true

    fun withFailure(failure: GameInstaller.Result.Failure): GameInstallState {
        val step = checkNotNull(installation)
        // 子进程保留输出尾部；无控制台的安装器显示异常和出错位置。
        val output = buildString {
            if (!step.terminal.isNullOrBlank()) {
                appendLine(step.terminal.trimEnd())
            }
            append(failure.cause)
            if (failure.cause.message != failure.message) append("\n${failure.message}")
            if (step.terminal.isNullOrBlank()) {
                failure.cause.stackTrace.take(3).forEach { append("\n  at $it") }
                failure.cause.cause?.let { append("\nCaused by: $it") }
            }
        }
        return copy(
            installation = step.copy(canCancel = false),
            failedTerminal = output
        )
    }

    fun dismissError() = copy(installation = if (failed) null else installation, failedTerminal = null, errorMessage = null)
}

/** 每个导航条目独立持有选包与任务状态，切换标签页和旋转时保留。 */
internal class GameInstallController(val target: GameItem? = null) : ViewModel() {
    private val mutableState = MutableStateFlow(GameInstallState())
    val state = mutableState.asStateFlow()
    private var task: Job? = null

    fun pick(context: Context, uri: Uri, slot: ImportSlot) {
        if (state.value.busy) return
        val appContext = context.applicationContext
        viewModelScope.launch {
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
                    definition?.let { PickedFile(Path(name).name, file, it) }
                }
                mutableState.update {
                    when {
                        target != null && picked?.definition?.gameId != target.gameId -> it.copy(
                            modLoaderFile = null,
                            errorMessage = if (picked == null) Strings.main.invalidModLoader
                                else Strings.importScreen.incompatibleModLoader
                        )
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

    fun start(appContext: Context) {
        val selection = state.value
        if (!selection.canStart(target != null)) return
        val preparing = if (target == null) Strings.importScreen.preparing else Strings.installer.starting
        mutableState.value = selection.copy(installation = InstallProgress(preparing, 0), errorMessage = null)
        task = viewModelScope.launch {
            try {
                val progress: (InstallProgress) -> Unit = { event -> mutableState.update { it.copy(installation = event) } }
                val result = if (target == null) {
                    GameInstaller.install(checkNotNull(selection.gameFile).gameFile, selection.modLoaderFile?.gameFile, progress)
                } else {
                    GameInstaller.updateModLoader(target.id, checkNotNull(selection.modLoaderFile).gameFile, progress)
                }
                when (result) {
                    is GameInstaller.Result.Success -> {
                        mutableState.value = GameInstallState()
                        val message = if (target == null) Strings.importScreen.addedSuccess else Strings.main.modLoaderUpdated
                        Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
                    }
                    is GameInstaller.Result.Failure -> {
                        mutableState.update { it.withFailure(result) }
                    }
                }
            } catch (e: CancellationException) {
                val message = if (target == null) Strings.installer.cancelled else Strings.main.modLoaderUpdateCancelled
                mutableState.value = selection.copy(errorMessage = message)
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
        mutableState.update { it.dismissError() }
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
