package com.app.ralaunch.ui.screen

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.DetailSheet
import com.app.ralaunch.ui.component.QuickAction
import com.app.ralaunch.ui.component.QuickActionListPadding
import com.app.ralaunch.ui.component.QuickActionMenu
import com.app.ralaunch.ui.component.SearchablePane
import com.app.ralaunch.ui.component.SettingsSegment
import com.app.ralaunch.ui.component.Switch
import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.mods.LocalMod
import com.app.ralaunch.utils.mods.ModManager

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LocalModsScreen(
    gameId: String,
    onDetails: (loader: String, module: String, gameId: String) -> Unit,
    onBack: () -> Unit
) {
    val game = remember(gameId) { GameManager.get(gameId) }
    val revision by ModManager.revision.collectAsStateWithLifecycle()
    val model = viewModel(key = gameId) {
        LocalModsViewModel { ModManager.open(checkNotNull(game)) }
    }
    val state by model.state.collectAsStateWithLifecycle()
    // Retain the last scan across detail navigation and defer changes during a local operation.
    LaunchedEffect(revision, state.busy) {
        if (state.revision != revision && !state.busy) {
            model.refresh()
        }
    }
    val context = LocalContext.current
    val resolver = context.contentResolver
    LaunchedEffect(state.message) {
        // A search can hide the newly imported row or even the entire list.
        if (state.mods.isNotEmpty()) state.message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.install(resolver, uri)
    }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val pullState = rememberPullToRefreshState()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
        SearchablePane(
            modifier = Modifier.pullToRefresh(
                isRefreshing = state.refreshing,
                state = pullState,
                onRefresh = model::refresh
            ),
            title = Strings.mods.title,
            hint = Strings.mods.search,
            items = state.mods,
            matches = { mod, text -> mod.name.contains(text, true) || mod.id.contains(text, true) },
            onBack = onBack
        ) { results ->
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = if (results.isEmpty()) PaddingValues(0.dp) else QuickActionListPadding,
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
                ) {
                    if (results.isEmpty() && !state.busy) {
                        item {
                            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                                Text(state.message ?: Strings.mods.empty, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    itemsIndexed(results, key = { _, mod -> mod.id }) { index, mod ->
                        SettingsSegment(index, results.size) {
                            ModRow(
                                mod, state.busy,
                                onDetails = { selected = mod.id },
                                onToggle = { model.setEnabled(mod.id, it) }
                            )
                        }
                    }
                }
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullState,
                    isRefreshing = state.refreshing,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
        QuickActionMenu(
            QuickAction(Strings.mods.add, Icons.Default.FileOpen) {
                if (!state.busy) picker.launch(arrayOf("*/*"))
            }
        )
    }
    state.mods.firstOrNull { it.id == selected }?.let { mod ->
        ModDetailSheet(
            mod = mod,
            busy = state.busy,
            onToggle = { model.setEnabled(mod.id, it) },
            onDelete = { deleting = mod.id },
            onView = { module ->
                selected = null
                if (game != null) onDetails(game.gameId, module, gameId)
            },
            onDismiss = { selected = null }
        )
    }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(Strings.delete) },
            text = { Text(Strings.mods.confirmDelete(id)) },
            confirmButton = {
                TextButton(onClick = { deleting = null; selected = null; model.remove(id) }) {
                    Text(Strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(Strings.cancel) } }
        )
    }
}

@Composable
private fun ModIcon(mod: LocalMod, modifier: Modifier) {
    val bytes = mod.icon ?: return
    AsyncImage(model = bytes, contentDescription = null, modifier = modifier.clip(MaterialTheme.shapes.small))
}

@Composable
private fun ModRow(mod: LocalMod, busy: Boolean, onDetails: () -> Unit, onToggle: (Boolean) -> Unit) {
    val dependencies = mod.modules.sumOf { it.dependencies.size }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onDetails)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ModIcon(mod, Modifier.size(40.dp))
        Column(Modifier.weight(1f)) {
            Text(mod.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!mod.description.isNullOrBlank()) {
                Text(mod.description, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (mod.invalid) {
                Text(Strings.mods.invalidPackage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            } else if (dependencies > 0) {
                val tint = if (mod.hasIssues) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (mod.hasIssues) Strings.mods.dependencyIssue else "${Strings.mods.dependencies} · $dependencies",
                        style = MaterialTheme.typography.labelMedium, color = tint
                    )
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(16.dp), tint = tint)
                }
            }
        }
        Switch(mod.enabled, onToggle, Modifier.semantics { contentDescription = mod.id }, enabled = !busy)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModDetailSheet(
    mod: LocalMod,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onView: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val single = mod.modules.singleOrNull()
    DetailSheet(
        title = single?.label ?: mod.id,
        subtitle = mod.id.takeIf { single != null && it != single.label },
        onDismiss = onDismiss,
        leadingContent = { ModIcon(mod, Modifier.size(56.dp)) }
    ) { padding ->
        val colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        Column(Modifier.padding(horizontal = padding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!mod.description.isNullOrBlank()) {
                Text(mod.description, style = MaterialTheme.typography.bodyMedium)
            }
            SegmentedListItem(
                checked = mod.enabled,
                onCheckedChange = onToggle,
                enabled = !busy,
                shapes = ListItemDefaults.segmentedShapes(0, 1),
                colors = colors,
                leadingContent = { Icon(Icons.Outlined.Extension, null) },
                trailingContent = { Switch(mod.enabled, onCheckedChange = null, enabled = !busy) }
            ) { Text(Strings.mods.enable) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (single != null) OnlineDetailsButton { onView(single.name) }
                TextButton(onClick = onDelete, enabled = !busy, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(Strings.delete)
                }
            }
            if (mod.invalid) {
                Text(Strings.mods.invalidPackage, color = MaterialTheme.colorScheme.error)
            } else if (mod.modules.isEmpty()) {
                Text(Strings.mods.noManifest, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            for (module in mod.modules) {
                if (single != null && module.dependencies.isEmpty()) continue
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (single == null) module.label else Strings.mods.dependencies,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (single == null) OnlineDetailsButton { onView(module.name) }
                }
                if (module.dependencies.isEmpty()) {
                    Text(Strings.mods.noDependencies, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                        module.dependencies.forEachIndexed { index, dep ->
                            DependencyRow(dep, ListItemDefaults.segmentedShapes(index, module.dependencies.size), colors, onView)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineDetailsButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(Strings.remote.view)
    }
}
