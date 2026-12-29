package com.app.ralaunch.ui.screen.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.PaneBottomPadding
import com.app.ralaunch.ui.component.SearchablePane
import com.app.ralaunch.utils.extractor.ArchiveSource
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.nio.file.FileAlreadyExistsException

@Composable
internal fun RuntimeVersionsScreen(type: RuntimeType, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var versions by remember { mutableStateOf(emptyList<String>()) }
    var pinned by remember { mutableStateOf(emptySet<String>()) }
    var selected by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var pendingDeletion by remember { mutableStateOf<String?>(null) }
    var confirmImport by remember { mutableStateOf(false) }

    fun update(refreshList: Boolean = true, operation: () -> String? = { null }) {
        if (busy) return
        busy = true
        refreshing = refreshList
        scope.launch {
            try {
                val message = withContext(Dispatchers.IO) { operation() }
                if (refreshList) {
                    versions = withContext(Dispatchers.IO) { RuntimeManager.getInstalledVersions(type) }
                    pinned = withContext(Dispatchers.IO) { RuntimeManager.pinnedVersions(type) }
                }
                selected = RuntimeManager.getSelectedRuntimeVersion(type)?.takeIf { it in versions }
                if (message != null) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Runtime operation failed: %s", type)
                val message = when (e) {
                    is FileAlreadyExistsException -> Strings.runtime.duplicate
                    is IllegalArgumentException -> Strings.runtime.invalidPackage(type.displayName)
                    else -> Strings.runtime.failed
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            } finally {
                refreshing = false
                busy = false
            }
        }
    }

    LaunchedEffect(type) { update() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) update {
            val version = RuntimeManager.install(type, ArchiveSource.of(context, uri))
            Strings.runtime.imported(version)
        }
    }
    val active = RuntimeManager.resolveVersion(versions, selected)
    fun select(version: String?) = update(refreshList = false) {
        RuntimeManager.setSelectedRuntimeVersion(type, version.orEmpty())
        null
    }

    SearchablePane(
        title = "${type.displayName} · ${Strings.runtime.versions}",
        hint = Strings.runtime.search, items = versions,
        matches = { version, term -> version.contains(term, ignoreCase = true) },
        onBack = onBack,
        actions = {
            IconButton(enabled = !refreshing, onClick = { confirmImport = true }) {
                Icon(Icons.Filled.Add, Strings.runtime.add)
            }
        }
    ) { results ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(), contentPadding = PaneBottomPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (versions.isEmpty()) {
                if (!refreshing) item { Text(Strings.runtime.notInstalled, Modifier.padding(16.dp)) }
            } else {
                item {
                    VersionCard(Strings.runtime.latest, versions.firstOrNull(), selected == null, !refreshing, { select(null) })
                }
                items(results, key = { it }) { version ->
                    val status = when {
                        version == active -> Strings.runtime.currentVersion
                        version in pinned -> Strings.runtime.inUse
                        else -> null
                    }
                    VersionCard("${type.displayName} $version", status, version == selected, !refreshing,
                        onSelect = { select(version) },
                        onDelete = if (status == null) ({ pendingDeletion = version }) else null)
                }
            }
        }
    }
    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text(Strings.runtime.add) },
            text = { Text(Strings.runtime.trustedArchive(type.displayName)) },
            confirmButton = {
                TextButton(onClick = { confirmImport = false; picker.launch("*/*") }) { Text(Strings.runtime.add) }
            },
            dismissButton = { TextButton(onClick = { confirmImport = false }) { Text(Strings.cancel) } }
        )
    }
    pendingDeletion?.let { version ->
        AlertDialog(
            onDismissRequest = { pendingDeletion = null },
            title = { Text(Strings.plugins.delete) },
            text = { Text(Strings.runtime.deleteMessage("${type.displayName} $version")) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeletion = null
                    update { RuntimeManager.remove(type, version); null }
                }) { Text(Strings.plugins.delete) }
            },
            dismissButton = { TextButton(onClick = { pendingDeletion = null }) { Text(Strings.cancel) } }
        )
    }
}

@Composable
private fun VersionCard(
    title: String, subtitle: String?, selected: Boolean, enabled: Boolean,
    onSelect: () -> Unit, onDelete: (() -> Unit)? = null
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright)) {
        Row(
            Modifier.fillMaxWidth().selectable(selected, enabled, Role.RadioButton, onClick = onSelect)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Outlined.Storage, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onDelete != null) {
                IconButton(enabled = enabled, onClick = onDelete) {
                    Icon(Icons.Filled.Delete, Strings.plugins.delete, tint = MaterialTheme.colorScheme.error)
                }
            }
            RadioButton(selected, onClick = null, enabled = enabled)
        }
    }
}
