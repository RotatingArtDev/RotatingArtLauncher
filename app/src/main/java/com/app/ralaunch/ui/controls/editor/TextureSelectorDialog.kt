package com.app.ralaunch.ui.controls.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.Switch
import com.app.ralaunch.ui.component.checkerboardBackground
import com.app.ralaunch.utils.controls.ControlPackManager
import com.app.ralaunch.utils.controls.textures.TextureConfig
import com.app.ralaunch.utils.controls.textures.TextureLoader
import com.app.ralaunch.utils.controls.textures.resolveTextureAsset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import kotlin.math.roundToInt

@Composable
internal fun TextureSettingItem(
    label: String,
    packId: String?,
    config: TextureConfig,
    onUpdate: (TextureConfig) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(enabled = packId != null) { open = true }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        if (packId != null && config.path.isNotBlank()) {
            TextureImage(packId, config.path, null, if (config.enabled) config.opacity else 0.35f, Modifier.size(36.dp))
        } else {
            Icon(Icons.Default.AddPhotoAlternate, null, tint = MaterialTheme.colorScheme.primary)
        }
        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open && packId != null) {
        TextureSelectorDialog(label, packId, config, onConfirm = {
            onUpdate(it)
            open = false
        }, onDismiss = { open = false })
    }
}

@Composable
internal fun TextureSelectorDialog(
    label: String,
    packId: String,
    config: TextureConfig,
    onConfirm: (TextureConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val loader = remember(context) { TextureLoader.getInstance(context) }
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(config) }
    var staged by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val hasImage = staged != null || draft.path.isNotBlank()
    val library by produceState(emptyList<String>(), packId) {
        value = withContext(Dispatchers.IO) { packTextures(packId, loader) }
    }
    DisposableEffect(staged) {
        val file = staged
        onDispose {
            if (file != null) {
                loader.evictFromCache(file.path)
                file.delete()
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            error = null
            var pending: File? = null
            try {
                withContext(Dispatchers.IO) { pending = stageTexture(context, uri) }
                staged = pending
                pending = null
                draft = draft.copy(path = "", enabled = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Cannot preview selected texture")
                error = Strings.game.iconReadFailed
            } finally {
                pending?.delete()
                busy = false
            }
        }
    }
    fun confirm() {
        val file = staged ?: return onConfirm(draft)
        busy = true
        scope.launch {
            try {
                val path = withContext(Dispatchers.IO) { importTexture(packId, file) }
                onConfirm(draft.copy(path = path))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Cannot import texture")
                error = Strings.operationFailed
            } finally {
                busy = false
            }
        }
    }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.displayCutoutPadding().padding(8.dp).widthIn(max = 760.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 8.dp
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.editor.customTexture, style = MaterialTheme.typography.titleMedium)
                    Text(label, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                    if (draft.path.isNotBlank()) {
                        Text(draft.path.substringAfterLast('/'), Modifier.fillMaxWidth(0.26f).wrapContentWidth(Alignment.End),
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onDismiss, enabled = !busy) { Icon(Icons.Default.Close, Strings.close) }
                }
                BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                    val compact = maxWidth < 520.dp
                    val contentHeight = minOf(maxHeight, 268.dp)
                    val preview: @Composable (Modifier) -> Unit = { modifier ->
                        Box(modifier.clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .clickable(enabled = !busy) { picker.launch("image/*") }, contentAlignment = Alignment.Center) {
                            when {
                                busy -> CircularProgressIndicator()
                                hasImage -> TextureImage(packId, draft.path, staged, draft.opacity, Modifier.fillMaxSize(), large = true)
                                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.AddPhotoAlternate, null, Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(Strings.editor.textureStates.disabled, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    val options: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = { picker.launch("image/*") }, enabled = !busy, modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PhotoLibrary, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (hasImage) Strings.editor.changeImage else Strings.editor.selectImage)
                            }
                            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                            if (library.isNotEmpty()) {
                                TextureLibrary(packId, library, draft.path, enabled = !busy) { path ->
                                    staged = null
                                    draft = draft.copy(path = path, enabled = true)
                                    error = null
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(Strings.editor.enableCustomTexture, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = hasImage && draft.enabled, enabled = hasImage && !busy,
                                    onCheckedChange = { draft = draft.copy(enabled = it) })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(Strings.editor.textureOpacity, style = MaterialTheme.typography.labelLarge)
                                Slider(value = draft.opacity, onValueChange = { draft = draft.copy(opacity = it) },
                                    modifier = Modifier.weight(1f), enabled = hasImage && !busy)
                                Text("${(draft.opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    if (compact) {
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            preview(Modifier.fillMaxWidth().height(160.dp))
                            options(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(Modifier.height(contentHeight), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            preview(Modifier.weight(1f).fillMaxHeight())
                            options(Modifier.weight(1.2f).verticalScroll(rememberScrollState()))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (hasImage) {
                        TextButton(onClick = {
                            staged = null
                            draft = TextureConfig.empty()
                            error = null
                        }, enabled = !busy, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                            Icon(Icons.Default.DeleteOutline, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(Strings.editor.textureStates.clear)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss, enabled = !busy) { Text(Strings.cancel) }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = ::confirm, enabled = !busy && (staged != null || draft != config)) { Text(Strings.confirm) }
                }
            }
        }
    }
}

@Composable
private fun TextureLibrary(
    packId: String,
    paths: List<String>,
    current: String,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    Text(Strings.editor.textureLibrary, style = MaterialTheme.typography.labelLarge)
    val shape = MaterialTheme.shapes.medium
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(paths, key = { it }) { path ->
            val active = path == current
            val border = if (active) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier
            TextureImage(packId, path, null, 1f, Modifier.size(56.dp).clip(shape).then(border)
                .semantics { selected = active }
                .clickable(enabled = enabled) { onSelect(path) }
                .padding(3.dp))
        }
    }
}

@Composable
private fun TextureImage(packId: String, path: String, staged: File?, opacity: Float, modifier: Modifier, large: Boolean = false) {
    val context = LocalContext.current
    val bitmap by key(packId, path, staged, large) {
        produceState<ImageBitmap?>(null) {
            value = withContext(Dispatchers.IO) {
                val file = staged ?: ControlPackManager.assetsDirectory(packId)?.let { resolveTextureAsset(it.toFile(), path) }
                file?.let { TextureLoader.getInstance(context).preview(it, if (large) 640 else 144)?.asImageBitmap() }
            }
        }
    }
    Box(modifier.clip(MaterialTheme.shapes.small).checkerboardBackground(if (large) 12.dp else 5.dp),
        contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) {
            Image(image, path.substringAfterLast('/'), Modifier.fillMaxSize(), alpha = opacity.coerceIn(0f, 1f), contentScale = ContentScale.Fit)
        } else {
            Icon(Icons.Default.ImageNotSupported, Strings.layouts.noPreview, tint = MaterialTheme.colorScheme.outline)
        }
    }
}
