package com.app.ralaunch.ui.screen

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.mods.LocalMod
import com.app.ralaunch.utils.mods.LocalMods
import com.app.ralaunch.utils.mods.ModManager
import java.nio.file.FileAlreadyExistsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

internal data class LocalModsState(
    val mods: List<LocalMod> = emptyList(),
    val revision: Int = ModManager.revision.value,
    val busy: Boolean = false,
    val refreshing: Boolean = false,
    val message: String? = null
)

internal class LocalModsViewModel(open: () -> LocalMods) : ViewModel() {
    private val store by lazy(open)
    private val mutableState = MutableStateFlow(LocalModsState())
    val state = mutableState.asStateFlow()

    init { refresh() }

    fun refresh() = runOperation(refreshing = true) {}

    fun setEnabled(id: String, enabled: Boolean) = runOperation { setEnabled(id, enabled) }

    fun remove(id: String) = runOperation { remove(id) }

    fun install(resolver: ContentResolver, uri: Uri) = runOperation(importing = true) {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        checkNotNull(resolver.openInputStream(uri)).use { install(requireNotNull(name), it) }
    }

    private fun runOperation(refreshing: Boolean = false, importing: Boolean = false, action: LocalMods.() -> Unit) {
        val previous = state.value
        if (previous.busy) return
        mutableState.value = previous.copy(busy = true, refreshing = refreshing, message = null)
        viewModelScope.launch {
            mutableState.value = try {
                val (revision, mods) = withContext(Dispatchers.IO) {
                    if (!refreshing) ModManager.change { store.action() }
                    ModManager.revision.value to store.list() // Re-evaluate dependencies against the complete enabled set.
                }
                LocalModsState(mods, revision, message = if (importing) Strings.mods.imported else null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Local mod operation failed")
                previous.copy(revision = ModManager.revision.value, message = when {
                    importing && e is FileAlreadyExistsException -> Strings.mods.duplicate
                    importing && e is IllegalArgumentException -> Strings.mods.invalidPackage
                    else -> Strings.mods.failed
                })
            }
        }
    }
}
