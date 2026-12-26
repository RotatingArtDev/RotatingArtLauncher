@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.app.ralaunch.ui.screen

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.models.GameItem
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.PaneBottomPadding
import com.app.ralaunch.ui.component.PaneContentPadding
import com.app.ralaunch.ui.component.Switch
import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.RendererManager
import com.app.ralaunch.utils.modules.PatchModuleHandler
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeSelection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

@Composable
internal fun GameEditScreen(gameId: String, onBack: () -> Unit) {
    val game = remember(gameId) { GameManager.get(gameId) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var draft by rememberSaveable(gameId, stateSaver = GameEditDraft.saver) {
        mutableStateOf(GameEditDraft(game ?: GameItem()))
    }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val valid = draft.name.isNotBlank() && draft.environment.all { it.isValid(draft.environment) }

    BackHandler(enabled = saving) {}
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.imePadding().padding(PaneContentPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack, enabled = !saving) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, Strings.back)
                }
                Text(Strings.main.editGameInfo, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Button(
                    enabled = game != null && valid && !saving,
                    onClick = {
                        val changes = draft
                        saving = true
                        error = null
                        scope.launch {
                            try {
                                changes.save(requireNotNull(game), context.contentResolver)
                                onBack()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to edit game: $gameId")
                                error = if (e is IconReadException) Strings.game.iconReadFailed
                                    else Strings.game.saveInfoFailed(gameId)
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) { Text(Strings.save) }
            }
            if (game == null) {
                Text(Strings.main.gameNotFound(gameId), color = MaterialTheme.colorScheme.error)
                return@Column
            }
            if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(PaneBottomPadding),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val update: (GameEditDraft) -> Unit = { draft = it; error = null }
                DisplaySettings(game, draft, !saving, update)
                LaunchSettings(draft, !saving, update)
                PatchSettings(game, draft, !saving, update)
                EnvironmentSettings(draft, !saving, update)
            }
        }
    }
}

@Composable
private fun DisplaySettings(game: GameItem, draft: GameEditDraft, enabled: Boolean, update: (GameEditDraft) -> Unit) {
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) update(draft.copy(iconUri = uri.toString(), removeIcon = false))
    }
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        Segment(0, 3) {
            Row(
                Modifier.fillMaxWidth().clickable(enabled = enabled) {
                    picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val iconModifier = Modifier.size(56.dp).clip(MaterialTheme.shapes.medium)
                if (draft.iconUri != null) {
                    AsyncImage(draft.iconUri, null, iconModifier, contentScale = ContentScale.Crop)
                } else {
                    GameIcon(if (draft.removeIcon) null else game.iconPathFull, iconModifier)
                }
                SettingLabel(Strings.game.icon, Strings.editor.changeImage)
                if (draft.iconUri != null || (!draft.removeIcon && game.iconPathRelative != null)) {
                    IconButton(enabled = enabled, onClick = {
                        update(draft.copy(iconUri = null, removeIcon = draft.iconUri == null))
                    }) { Icon(Icons.Filled.Clear, Strings.layouts.clear) }
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }
        }
        Segment(1, 3) {
            EditField(Strings.game.name, draft.name, enabled, error = Strings.game.nameRequired.takeIf { draft.name.isBlank() }) {
                update(draft.copy(name = it))
            }
        }
        Segment(2, 3) {
            EditField(Strings.game.description, draft.description, enabled, multiline = true) {
                update(draft.copy(description = it))
            }
        }
    }
}

@Composable
private fun LaunchSettings(draft: GameEditDraft, enabled: Boolean, update: (GameEditDraft) -> Unit) {
    val renderers = remember { RendererManager.compatible() }
    val globalRenderer = RendererManager.resolve(AppConfig.c.fnaRenderer).name()
    val runtimes by produceState(initialValue = emptyList<RuntimeSelection>()) {
        value = withContext(Dispatchers.IO) {
            RuntimeManager.supportedTypes.flatMap { type ->
                RuntimeManager.getInstalledVersions(type).map { RuntimeSelection(type, it) }
            }
        }
    }
    val global = RuntimeSelection()
    val versions = runtimes.filter { it.type == global.type }.mapNotNull { it.version }
    val version = RuntimeManager.resolveVersion(versions, RuntimeManager.getSelectedRuntimeVersion(global.type))
    val rendererOptions = listOf(null to "${Strings.followGlobal} · $globalRenderer") + renderers.map { it.id to it.name() }
    val runtimeOptions = listOf(global to "${Strings.followGlobal} · ${global.type.displayName} ${version ?: Strings.runtime.notInstalled}") +
        runtimes.map { it to "${it.type.displayName} ${it.version}" }
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        Segment(0, 2) {
            ChoiceRow(Icons.Filled.Memory, Strings.main.rendererOverride, draft.renderer, rendererOptions, enabled) {
                update(draft.copy(renderer = it))
            }
        }
        Segment(1, 2) {
            ChoiceRow(Icons.Filled.Storage, Strings.main.runtimeOverride, draft.runtime, runtimeOptions, enabled) {
                update(draft.copy(runtime = it))
            }
        }
    }
}

@Composable
private fun <T> ChoiceRow(
    icon: ImageVector, title: String, current: T, options: List<Pair<T, String>>, enabled: Boolean, select: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = enabled) { expanded = true }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(icon, null)
            SettingLabel(title, options.firstOrNull { it.first == current }?.second ?: Strings.game.unavailable)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon = { if (current == value) Icon(Icons.Filled.Check, null) },
                    onClick = { expanded = false; select(value) }
                )
            }
        }
    }
}

@Composable
private fun PatchSettings(game: GameItem, draft: GameEditDraft, enabled: Boolean, update: (GameEditDraft) -> Unit) {
    val patches = remember(game.gameId) { PatchModuleHandler.getApplicablePatches(game.gameId) }
    if (patches.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        SectionLabel(Strings.settings.launcher.patches)
        patches.forEachIndexed { index, patch ->
            Segment(index, patches.size) {
                val checked = patch.id in draft.modules
                Row(
                    Modifier.fillMaxWidth()
                        .toggleable(checked, enabled = enabled, role = Role.Switch) { selected ->
                            val modules = if (selected) draft.modules + patch.id else draft.modules.filterNot { it == patch.id }
                            update(draft.copy(modules = modules))
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(Icons.Filled.Extension, null)
                    SettingLabel(
                        patch.module.name.ifBlank { patch.id },
                        if (patch.module.enabled) patch.module.description else Strings.game.pluginDisabled
                    )
                    Switch(checked = checked, enabled = enabled, onCheckedChange = null)
                }
            }
        }
    }
}

@Composable
private fun EnvironmentSettings(draft: GameEditDraft, enabled: Boolean, update: (GameEditDraft) -> Unit) {
    val fields = draft.environment
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        SectionLabel(Strings.game.environment)
        fields.forEachIndexed { index, field ->
            fun replace(newField: EnvironmentField) {
                update(draft.copy(environment = fields.toMutableList().apply { set(index, newField) }))
            }
            Segment(index, fields.size + 1) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            EditField(Strings.game.variableName, field.name, enabled,
                                error = Strings.game.invalidEnvironmentKey.takeUnless { field.isValid(fields) }) {
                                replace(field.copy(name = it))
                            }
                        }
                        if (!field.unset) {
                            Box(Modifier.weight(1f)) {
                                EditField(Strings.game.variableValue, field.value, enabled, multiline = true) {
                                    replace(field.copy(value = it))
                                }
                            }
                        }
                        IconButton(
                            enabled = enabled,
                            colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            onClick = {
                                update(draft.copy(environment = fields.filterIndexed { i, _ -> i != index }))
                            }
                        ) { Icon(Icons.Filled.Delete, Strings.delete) }
                    }
                    Row(
                        Modifier.fillMaxWidth()
                            .toggleable(field.unset, enabled = enabled, role = Role.Switch) { replace(field.copy(unset = it)) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(Strings.game.unsetVariable, Modifier.weight(1f))
                        Switch(checked = field.unset, enabled = enabled, onCheckedChange = null)
                    }
                }
            }
        }
        Segment(fields.size, fields.size + 1) {
            TextButton(enabled = enabled, onClick = {
                update(draft.copy(environment = fields + EnvironmentField("", "", false)))
            }) {
                Icon(Icons.Filled.Add, null)
                Text(Strings.game.addVariable)
            }
        }
    }
}

@Composable
private fun Segment(index: Int, count: Int, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ListItemDefaults.segmentedShapes(index, count).shape,
        color = MaterialTheme.colorScheme.surfaceBright,
        content = content
    )
}

@Composable
private fun SectionLabel(title: String) {
    Text(title, Modifier.padding(start = 16.dp, bottom = 6.dp), color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun RowScope.SettingLabel(title: String, detail: String) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail.isNotBlank()) {
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EditField(
    label: String, value: String, enabled: Boolean, multiline: Boolean = false, error: String? = null,
    onChange: (String) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    TextField(
        interactionSource = interactionSource,
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        enabled = enabled,
        label = { Text(label) },
        singleLine = !multiline,
        maxLines = if (multiline) 6 else 1,
        isError = error != null,
        supportingText = if (error != null) { { Text(error) } } else null,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = if (focused) MaterialTheme.colorScheme.error else Color.Transparent
        )
    )
}
