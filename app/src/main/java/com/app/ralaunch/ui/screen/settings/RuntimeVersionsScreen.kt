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
import com.app.ralaunch.utils.runtime.RuntimeManifest
import com.app.ralaunch.utils.runtime.RuntimePackage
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
    var pendingImport by remember(type) { mutableStateOf<Pair<ArchiveSource, RuntimeManifest>?>(null) }

    fun update(refreshList: Boolean = true, operation: suspend () -> String? = { null }) {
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
                    is IllegalArgumentException, is java.util.zip.ZipException -> Strings.runtime.invalidPackage(type.displayName)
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
        if (uri != null) update(refreshList = false) {
            val source = ArchiveSource.of(context, uri)
            val manifest = RuntimePackage.preview(source, type)
            withContext(Dispatchers.Main) { pendingImport = source to manifest }
            null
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
            IconButton(enabled = !busy, onClick = { picker.launch("*/*") }) {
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
    pendingImport?.let { (source, manifest) ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(Strings.runtime.add) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(manifest.name, style = MaterialTheme.typography.titleMedium)
                    manifest.author?.let { Text(Strings.runtime.packageAuthor(it)) }
                    Text("${type.displayName} ${manifest.version} · ${manifest.abi}")
                    Text(Strings.runtime.trustedArchive(type.displayName))
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    pendingImport = null
                    update { Strings.runtime.imported(RuntimeManager.install(source, manifest)) }
                }) { Text(Strings.runtime.add) }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(Strings.cancel) } }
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
