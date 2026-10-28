package com.app.ralaunch.ui.controls.layouts

import android.content.Context
import com.app.ralaunch.R
import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.utils.controls.ControlPackManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import kotlin.io.path.exists

data class ControlLayoutUiState(
    val layouts: List<ControlPackInfo> = emptyList(),
    val selectedPackId: String? = null,
    val quickSwitchIds: List<String> = emptyList(),
    val selectedLayoutId: String? = null,
    val showCreateDialog: Boolean = false,
    val showDeleteDialogId: String? = null,
    val showRenameDialogId: String? = null,
    val showMoreMenuId: String? = null,
    val previewPackId: String? = null
) {
    val selectedLayout: ControlPackInfo?
        get() = layouts.find { it.id == selectedLayoutId }

    val deleteDialogPack: ControlPackInfo?
        get() = layouts.find { it.id == showDeleteDialogId }

    val renameDialogPack: ControlPackInfo?
        get() = layouts.find { it.id == showRenameDialogId }

    val moreMenuPack: ControlPackInfo?
        get() = layouts.find { it.id == showMoreMenuId }

    val previewPack: ControlPackInfo?
        get() = layouts.find { it.id == previewPackId }
}

class ControlLayoutState(
    private val appContext: Context
) {
    private val _uiState = MutableStateFlow(ControlLayoutUiState())
    val uiState: StateFlow<ControlLayoutUiState> = _uiState.asStateFlow()

    init {
        loadLayouts()
    }

    /** 从管理器内存状态刷新 UI；initialize 后读取不触盘，可直接在主线程调用。 */
    fun loadLayouts() {
        val layouts = ControlPackManager.currentPacks
        val selectedPackId = ControlPackManager.selectedPackId
        val quickSwitchIds = ControlPackManager.quickSwitchIds
        val selectedLayoutId = _uiState.value.selectedLayoutId
            ?.takeIf { id -> layouts.any { it.id == id } }
            ?: selectedPackId
            ?: layouts.firstOrNull()?.id

        _uiState.value = _uiState.value.copy(
            layouts = layouts,
            selectedPackId = selectedPackId,
            quickSwitchIds = quickSwitchIds,
            selectedLayoutId = selectedLayoutId,
            showDeleteDialogId = _uiState.value.showDeleteDialogId?.takeIf { id -> layouts.any { it.id == id } },
            showRenameDialogId = _uiState.value.showRenameDialogId?.takeIf { id -> layouts.any { it.id == id } },
            showMoreMenuId = _uiState.value.showMoreMenuId?.takeIf { id -> layouts.any { it.id == id } },
            previewPackId = _uiState.value.previewPackId?.takeIf { id -> layouts.any { it.id == id } }
        )
    }

    fun selectLayout(pack: ControlPackInfo) {
        _uiState.update { it.copy(selectedLayoutId = pack.id) }
    }

    fun showCreateDialog() {
        _uiState.update { it.copy(showCreateDialog = true) }
    }

    fun dismissCreateDialog() {
        _uiState.update { it.copy(showCreateDialog = false) }
    }

    fun showRenameDialog(pack: ControlPackInfo) {
        _uiState.update { it.copy(showRenameDialogId = pack.id, showMoreMenuId = null) }
    }

    fun dismissRenameDialog() {
        _uiState.update { it.copy(showRenameDialogId = null) }
    }

    fun showDeleteDialog(pack: ControlPackInfo) {
        _uiState.update { it.copy(showDeleteDialogId = pack.id, showMoreMenuId = null) }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(showDeleteDialogId = null) }
    }

    fun showMoreMenu(pack: ControlPackInfo) {
        _uiState.update { it.copy(showMoreMenuId = pack.id) }
    }

    fun dismissMoreMenu() {
        _uiState.update { it.copy(showMoreMenuId = null) }
    }

    fun showPreview(pack: ControlPackInfo) {
        _uiState.update { it.copy(previewPackId = pack.id) }
    }

    fun dismissPreview() {
        _uiState.update { it.copy(previewPackId = null) }
    }

    /** 校验由调用方完成后在协程中执行；成功后自动选中首个布局。 */
    suspend fun createNewLayout(name: String): Result<ControlPackInfo> {
        if (name.isBlank()) {
            return Result.failure(IllegalArgumentException(appContext.getString(R.string.layout_name_hint)))
        }

        if (ControlPackManager.currentPacks.any { it.name.equals(name, ignoreCase = true) }) {
            return Result.failure(IllegalArgumentException(appContext.getString(R.string.control_layout_name_exists)))
        }

        return runCatching {
            val newPack = ControlPackManager.create(name)
            if (ControlPackManager.selectedPackId == null) {
                ControlPackManager.select(newPack.id)
            }
            _uiState.update { it.copy(showCreateDialog = false, selectedLayoutId = newPack.id) }
            loadLayouts()
            newPack
        }
    }

    suspend fun setDefaultLayout(pack: ControlPackInfo) {
        ControlPackManager.select(pack.id)
        loadLayouts()
    }

    suspend fun toggleQuickSwitch(packId: String, enabled: Boolean) {
        ControlPackManager.setQuickSwitch(packId, enabled)
        loadLayouts()
    }

    suspend fun renameLayout(pack: ControlPackInfo, newName: String): Result<Unit> {
        if (newName.isBlank()) {
            return Result.failure(IllegalArgumentException(appContext.getString(R.string.layout_name_hint)))
        }

        if (ControlPackManager.currentPacks.any { it.id != pack.id && it.name.equals(newName, ignoreCase = true) }) {
            return Result.failure(IllegalArgumentException(appContext.getString(R.string.control_layout_name_exists)))
        }

        return runCatching { ControlPackManager.rename(pack.id, newName) }
            .onSuccess {
                _uiState.update { state -> state.copy(showRenameDialogId = null) }
                loadLayouts()
            }
    }

    suspend fun deleteLayout(pack: ControlPackInfo): Boolean {
        val deleted = ControlPackManager.remove(pack.id)
        if (deleted) {
            loadLayouts()
        }
        _uiState.update { it.copy(showDeleteDialogId = null) }
        return deleted
    }

    fun getPreviewImages(pack: ControlPackInfo): List<File> {
        val packDir = ControlPackManager.directory(pack.id)
        return if (pack.previewImagePaths.isNotEmpty()) {
            pack.previewImagePaths.mapNotNull { path ->
                packDir.resolve(path).takeIf { it.exists() }?.toFile()
            }
        } else {
            listOf("preview.jpg", "preview.png", "preview.webp").mapNotNull { name ->
                packDir.resolve(name).takeIf { it.exists() }?.toFile()
            }
        }
    }
}
