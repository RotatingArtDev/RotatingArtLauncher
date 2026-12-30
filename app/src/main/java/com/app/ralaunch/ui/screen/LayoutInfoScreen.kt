@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.app.ralaunch.ui.screen

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.Pane
import com.app.ralaunch.ui.component.PaneBottomPadding
import com.app.ralaunch.ui.component.SettingsEditField
import com.app.ralaunch.ui.component.SettingsSegment
import com.app.ralaunch.utils.controls.ControlPackManager
import com.app.ralaunch.utils.installer.GameDefinition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import timber.log.Timber

@Composable
internal fun LayoutInfoScreen(packId: String, onBack: () -> Unit) {
    val pack = remember(packId) { ControlPackManager.get(packId) }
    val scope = rememberCoroutineScope()
    val resolver = LocalContext.current.contentResolver
    val originalImages = remember(packId) {
        ControlPackManager.previewImages(packId).associateBy { Uri.fromFile(it.toFile()) }
    }
    var images by rememberSaveable(packId) { mutableStateOf(originalImages.keys.toList()) }
    var id by rememberSaveable(packId) { mutableStateOf(packId) }
    var name by rememberSaveable(packId) { mutableStateOf(pack?.name.orEmpty()) }
    var author by rememberSaveable(packId) { mutableStateOf(pack?.author.orEmpty()) }
    var description by rememberSaveable(packId) { mutableStateOf(pack?.description.orEmpty()) }
    var version by rememberSaveable(packId) { mutableStateOf(pack?.version.orEmpty()) }
    var gameId by rememberSaveable(packId) { mutableStateOf(pack?.gameId.orEmpty()) }
    var tags by rememberSaveable(packId) { mutableStateOf(pack?.tags.orEmpty().distinct()) }
    var tag by rememberSaveable(packId) { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val validVersion = ControlPackInfo.isValidVersion(version.trim())
    val labels = Strings.layouts
    val idError = when {
        !ControlPackInfo.isValidId(id) -> labels.idHint
        id != packId && ControlPackManager.get(id) != null -> labels.idExists
        else -> null
    }
    val nameError = when {
        name.isBlank() -> labels.nameHint
        name.trim() != pack?.name && ControlPackManager.currentPacks.any {
            it.id != packId && it.name.equals(name.trim(), ignoreCase = true)
        } -> labels.nameExists
        else -> null
    }

    BackHandler(enabled = saving) {}
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Pane(title = labels.editInfoTitle, onBack = onBack, backEnabled = !saving, actions = {
            Button(
                enabled = pack != null && idError == null && nameError == null && validVersion && !saving,
                onClick = {
                    val changes = requireNotNull(pack).copy(
                        id = id, name = name, author = author, description = description,
                        version = version, gameId = gameId,
                        tags = withTag(tags, tag)
                    )
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            ControlPackManager.updateInfo(
                                packId, changes,
                                removedPreviews = originalImages.filterKeys { it !in images }.values.toList(),
                                newPreviews = images.filter { it.scheme == ContentResolver.SCHEME_CONTENT }.map { uri ->
                                    { requireNotNull(resolver.openInputStream(uri)) }
                                }
                            )
                            onBack()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to edit layout: %s", packId)
                            error = if (e is IllegalArgumentException) e.message else Strings.operationFailed
                        } finally {
                            saving = false
                        }
                    }
                }
            ) { Text(Strings.save) }
        }) {
            if (pack == null) {
                Text(Strings.controlPack.notFound(packId), color = MaterialTheme.colorScheme.error)
                return@Pane
            }
            if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(PaneBottomPadding),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    SettingsSegment(0, 4) {
                        SettingsEditField(labels.packId, id, !saving, error = idError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)) { id = it }
                    }
                    SettingsSegment(1, 4) {
                        SettingsEditField(labels.nameHint, name, !saving, error = nameError) { name = it }
                    }
                    SettingsSegment(2, 4) {
                        SettingsEditField(labels.author, author, !saving) { author = it }
                    }
                    SettingsSegment(3, 4) {
                        SettingsEditField(labels.description, description, !saving, multiline = true) { description = it }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    SettingsSegment(0, 3) {
                        SettingsEditField(labels.version, version, !saving,
                            error = labels.invalidVersion.takeUnless { validVersion },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)) { version = it }
                    }
                    SettingsSegment(1, 3) {
                        GameCategoryEditor(gameId, !saving) { gameId = it }
                    }
                    SettingsSegment(2, 3) {
                        TagEditor(tags, tag, !saving, onInput = { tag = it }, onAdd = {
                            tags = withTag(tags, tag)
                            tag = ""
                        }, onRemove = { tags = tags - it })
                    }
                }
                SettingsSegment(0, 1) {
                    PreviewEditor(images, !saving, onChange = { images = it; error = null })
                }
            }
        }
    }
}

@Composable
private fun GameCategoryEditor(gameId: String, enabled: Boolean, onChange: (String) -> Unit) {
    val games = listOf(GameDefinition.TERRARIA, GameDefinition.CELESTE, GameDefinition.STARDEW_VALLEY)
    Column {
        SettingsEditField(Strings.layouts.gameId, gameId, enabled, onChange = onChange)
        FlowRow(
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            games.forEach { game ->
                val selected = gameId == game.gameId
                FilterChip(
                    selected = selected, enabled = enabled,
                    onClick = { onChange(if (selected) "" else game.gameId) },
                    label = { Text(game.displayName) }
                )
            }
        }
    }
}

private fun withTag(tags: List<String>, input: String): List<String> {
    val tag = input.trim()
    return if (tag.isEmpty() || tag in tags) tags else tags + tag
}

@Composable
private fun TagEditor(
    tags: List<String>, input: String, enabled: Boolean,
    onInput: (String) -> Unit, onAdd: () -> Unit, onRemove: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tags.forEach { tag ->
                    InputChip(
                        selected = true, enabled = enabled, onClick = { onRemove(tag) },
                        label = { Text(tag) },
                        trailingIcon = { Icon(Icons.Default.Close, Strings.delete, Modifier.size(18.dp)) }
                    )
                }
            }
        }
        TextField(
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent
            ),
            value = input, onValueChange = onInput, enabled = enabled, singleLine = true,
            modifier = Modifier.fillMaxWidth(), label = { Text(Strings.layouts.tags) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
            trailingIcon = {
                IconButton(enabled = enabled && input.isNotBlank(), onClick = onAdd) {
                    Icon(Icons.Default.Add, Strings.layouts.tags)
                }
            }
        )
    }
}

@Composable
private fun PreviewEditor(images: List<Uri>, enabled: Boolean, onChange: (List<Uri>) -> Unit) {
    val focus = LocalFocusManager.current
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { selected ->
        if (selected.isNotEmpty()) {
            onChange((images + selected.filter { it.scheme == ContentResolver.SCHEME_CONTENT }).distinct())
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(Strings.layouts.previewImage, style = MaterialTheme.typography.titleMedium)
            TextButton(enabled = enabled, onClick = {
                focus.clearFocus()
                picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            }) {
                Icon(Icons.Default.AddPhotoAlternate, null, Modifier.size(18.dp))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(Strings.layouts.addPreview)
            }
        }
        if (images.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(images, key = { it.toString() }) { uri ->
                    Box(Modifier.size(192.dp, 108.dp).clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainer)) {
                        val context = LocalContext.current
                        AsyncImage(
                            model = remember(context, uri) {
                                ImageRequest.Builder(context).data(uri).allowHardware(false).build()
                            },
                            contentDescription = Strings.layouts.previewImage,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                            onError = { Timber.w(it.result.throwable, "Cannot display layout preview") }
                        )
                        FilledTonalIconButton(
                            modifier = Modifier.align(Alignment.TopEnd), enabled = enabled,
                            onClick = { onChange(images - uri) }
                        ) { Icon(Icons.Default.Close, Strings.delete, Modifier.size(18.dp)) }
                    }
                }
            }
        }
    }
}
