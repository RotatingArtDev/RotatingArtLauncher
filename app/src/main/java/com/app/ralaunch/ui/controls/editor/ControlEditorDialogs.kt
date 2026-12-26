package com.app.ralaunch.ui.controls.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.utils.controls.KeyMapper
import com.app.ralaunch.utils.controls.ControlPackManager
import com.app.ralaunch.utils.controls.textures.TextureLoader
import kotlin.io.path.exists

/**
 * DPad 按键选择行
 */
@Composable
fun DPadKeyRow(
    label: String,
    keycode: ControlData.KeyCode,
    onKeycodeChange: (ControlData.KeyCode) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(
                    KeyMapper.getKeyName(keycode),
                    maxLines = 1
                )
            }
            
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.heightIn(max = 300.dp)
            ) {
                val commonKeys = listOf<Pair<ControlData.KeyCode, String>>(
                    ControlData.KeyCode.KEYBOARD_W to "W",
                    ControlData.KeyCode.KEYBOARD_A to "A",
                    ControlData.KeyCode.KEYBOARD_S to "S",
                    ControlData.KeyCode.KEYBOARD_D to "D",
                    ControlData.KeyCode.KEYBOARD_UP to Strings.keys.arrowUp,
                    ControlData.KeyCode.KEYBOARD_DOWN to Strings.keys.arrowDown,
                    ControlData.KeyCode.KEYBOARD_LEFT to Strings.keys.arrowLeft,
                    ControlData.KeyCode.KEYBOARD_RIGHT to Strings.keys.arrowRight,
                    ControlData.KeyCode.XBOX_BUTTON_DPAD_UP to Strings.editor.gamepadArrowUp,
                    ControlData.KeyCode.XBOX_BUTTON_DPAD_DOWN to Strings.editor.gamepadArrowDown,
                    ControlData.KeyCode.XBOX_BUTTON_DPAD_LEFT to Strings.editor.gamepadArrowLeft,
                    ControlData.KeyCode.XBOX_BUTTON_DPAD_RIGHT to Strings.editor.gamepadArrowRight
                )
                
                commonKeys.forEach { pair ->
                    val code = pair.first
                    val name = pair.second
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            onKeycodeChange(code)
                            expanded = false
                        },
                        leadingIcon = {
                            if (code == keycode) {
                                Icon(Icons.Default.Check, contentDescription = null)
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * 退出确认对话框
 */
@Composable
fun ExitConfirmDialog(
    onSaveAndExit: () -> Unit,
    onExitWithoutSaving: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(Strings.editor.exitEditor, fontWeight = FontWeight.Bold) },
        text = { Text(Strings.editor.unsavedChangesExitConfirm) },
        confirmButton = {
            Button(
                onClick = onSaveAndExit,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(Strings.editor.saveAndExit)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss) {
                    Text(Strings.cancel)
                }
                OutlinedButton(
                    onClick = onExitWithoutSaving,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(Strings.editor.doNotSave)
                }
            }
        }
    )
}

/**
 * 摇杆键位映射对话框
 */
@Composable
fun JoystickKeyMappingDialog(
    currentKeys: Array<ControlData.KeyCode>,
    onUpdateKeys: (Array<ControlData.KeyCode>) -> Unit,
    onDismiss: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val maxDialogHeight = configuration.screenHeightDp.dp * 0.85f
    val contentScrollState = rememberScrollState()
    val directions = listOf(
        Strings.keys.arrowUp,
        Strings.keys.arrowRight,
        Strings.keys.arrowDown,
        Strings.keys.arrowLeft
    )
    
    var keys by remember { mutableStateOf(currentKeys.clone()) }
    var selectingDirectionIndex by remember { mutableStateOf<Int?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        val detailsScrollState = rememberScrollState()
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .widthIn(max = 960.dp)
                .heightIn(max = maxDialogHeight),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    Strings.editor.joystickKeyMapping,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(contentScrollState),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SuggestionChip(
                            onClick = {
                                keys = arrayOf(
                                    ControlData.KeyCode.KEYBOARD_W,
                                    ControlData.KeyCode.KEYBOARD_D,
                                    ControlData.KeyCode.KEYBOARD_S,
                                    ControlData.KeyCode.KEYBOARD_A
                                )
                            },
                            label = { Text("WASD") }
                        )
                        SuggestionChip(
                            onClick = {
                                keys = arrayOf(
                                    ControlData.KeyCode.KEYBOARD_UP,
                                    ControlData.KeyCode.KEYBOARD_RIGHT,
                                    ControlData.KeyCode.KEYBOARD_DOWN,
                                    ControlData.KeyCode.KEYBOARD_LEFT
                                )
                            },
                            label = { Text(Strings.editor.arrowKeysCompact) }
                        )
                    }

                    HorizontalDivider()

                    directions.forEachIndexed { index, direction ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                direction,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            val keyCode = keys.getOrNull(index)
                            val displayName = keyCode?.let { KeyMapper.getKeyName(it) }
                                ?: Strings.editor.comboKeysNotSet

                            OutlinedButton(
                                onClick = { selectingDirectionIndex = index },
                                colors = if (selectingDirectionIndex == index) {
                                    ButtonDefaults.outlinedButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                } else {
                                    ButtonDefaults.outlinedButtonColors()
                                }
                            ) {
                                Text(
                                    text = displayName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    HorizontalDivider()
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(Strings.cancel)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { onUpdateKeys(keys) }) {
                        Text(Strings.confirm)
                    }
                }
            }
        }
    }
    
    selectingDirectionIndex?.let { dirIndex ->
        KeyBindingDialog(
            initialGamepadMode = false,
            onKeySelected = { keyCode, _ ->
                val newKeys = keys.clone()
                newKeys[dirIndex] = keyCode
                keys = newKeys
                selectingDirectionIndex = null
            },
            onDismiss = { selectingDirectionIndex = null }
        )
    }
}

/**
 * 编辑器设置对话框
 */
@Composable
fun EditorSettingsDialog(
    isGridVisible: Boolean,
    onToggleGrid: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        Strings.editor.settings,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = Strings.close)
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(Strings.editor.gridDisplay, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            Strings.editor.gridAlignHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isGridVisible,
                        onCheckedChange = onToggleGrid
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(Strings.editor.snapThreshold, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            Strings.editor.snapSensitivityHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "10px",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(Strings.editor.done)
                }
            }
        }
    }
}

/**
 * 纹理设置项组件
 */
@Composable
fun TextureSettingItem(
    label: String,
    hasTexture: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (hasTexture) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (hasTexture) Icons.Default.Image else Icons.Default.ImageNotSupported,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = if (hasTexture) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = if (hasTexture) {
                    Strings.editor.textureStates.enabled
                } else {
                    Strings.editor.textureStates.disabled
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (hasTexture) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 纹理选择器对话框
 */
@Composable
fun TextureSelectorDialog(
    control: ControlData,
    textureType: String,
    packId: String?,
    onUpdateButtonTexture: (ControlData.Button, String, String, Boolean) -> Unit,
    onUpdateJoystickTexture: (ControlData.Joystick, String, String, Boolean) -> Unit,
    onPickImage: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val maxDialogHeight = configuration.screenHeightDp.dp * 0.85f
    val detailsScrollState = rememberScrollState()
    val contentScrollState = rememberScrollState()
    val currentConfig = remember(control, textureType) {
        when (control) {
            is ControlData.Button -> when (textureType) {
                "normal" -> control.texture.normal
                "pressed" -> control.texture.pressed
                "toggled" -> control.texture.toggled
                else -> null
            }
            is ControlData.Joystick -> when (textureType) {
                "background" -> control.texture.background
                "knob" -> control.texture.knob
                "backgroundPressed" -> control.texture.backgroundPressed
                "knobPressed" -> control.texture.knobPressed
                else -> null
            }
            else -> null
        }
    }

    var textureEnabled by remember { mutableStateOf(currentConfig?.enabled ?: false) }
    val currentPath = currentConfig?.path ?: ""
    val previewBitmap = remember(packId, currentPath) {
        val assetsDir = packId?.let { ControlPackManager.assetsDirectory(it) } ?: return@remember null
        if (currentPath.isBlank()) return@remember null
        val textureFile = assetsDir.resolve(currentPath)
        if (!textureFile.exists()) return@remember null
        TextureLoader.getInstance(context).loadTexture(
            path = textureFile.toString(),
            targetWidth = 640,
            targetHeight = 640
        )?.asImageBitmap()
    }

    val textureTypeName = when (textureType) {
        "normal" -> Strings.editor.textureStates.normal
        "pressed" -> Strings.editor.textureStates.pressed
        "toggled" -> Strings.editor.textureStates.toggled
        "background" -> Strings.editor.textureStates.background
        "knob" -> Strings.editor.textureStates.knob
        "backgroundPressed" -> Strings.editor.textureBackgroundPressed
        "knobPressed" -> Strings.editor.textureKnobPressed
        else -> textureType
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .widthIn(max = 960.dp)
                .heightIn(max = maxDialogHeight),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            Strings.editor.customTexture,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(textureTypeName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = Strings.close)
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.52f)
                            .verticalScroll(detailsScrollState),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    Strings.editor.textureSet,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (currentPath.isNotEmpty()) {
                                        currentPath.substringAfterLast("/")
                                    } else {
                                        Strings.editor.textureStates.disabled
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    Strings.layouts.preview,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1.15f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (previewBitmap != null) {
                                        Image(
                                            bitmap = previewBitmap,
                                            contentDescription = currentPath.substringAfterLast("/"),
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Fit
                                        )
                                    } else {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ImageNotSupported,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = if (currentPath.isNotEmpty()) {
                                                    currentPath.substringAfterLast("/")
                                                } else {
                                                    Strings.editor.textureStates.disabled
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    Column(
                        modifier = Modifier
                            .weight(0.48f)
                            .verticalScroll(contentScrollState),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(Strings.editor.enableCustomTexture, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = textureTypeName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = textureEnabled,
                                onCheckedChange = { textureEnabled = it }
                            )
                        }

                        Button(
                            onClick = onPickImage,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = textureEnabled
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (currentPath.isEmpty()) {
                                    Strings.editor.selectImage
                                } else {
                                    Strings.editor.changeImage
                                }
                            )
                        }

                        if (currentPath.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    when (control) {
                                        is ControlData.Button -> onUpdateButtonTexture(control, textureType, "", false)
                                        is ControlData.Joystick -> onUpdateJoystickTexture(control, textureType, "", false)
                                        else -> {}
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(Strings.editor.textureStates.clear)
                            }
                        }

                    }
                }

            }
        }
    }
}
