package com.app.ralaunch.ui.controls.editor

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.ui.controls.views.ControlLayout as ControlLayoutView
import kotlin.math.roundToInt

/**
 * DPad 按键选择行
 */
@Composable
fun DPadKeyRow(
    label: String,
    keycode: ControlData.KeyCode,
    onKeycodeChange: (ControlData.KeyCode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        
        KeyBindingButton(keycode) { code, _ -> onKeycodeChange(code) }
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
                onClick = onSaveAndExit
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
    
    var keys by remember { mutableStateOf(Array(4) { currentKeys.getOrNull(it) ?: ControlData.KeyCode.UNKNOWN }) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .widthIn(max = 960.dp)
                .heightIn(max = maxDialogHeight),
            shape = MaterialTheme.shapes.large,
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

                            KeyBindingButton(keys[index]) { code, _ ->
                                keys = keys.clone().also { it[index] = code }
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
    val maxThreshold = ControlLayoutView.MAX_SNAP_THRESHOLD
    var threshold by remember {
        mutableIntStateOf(AppConfig.c.controlSnapThresholdPx.coerceIn(0, maxThreshold))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.editor.settings) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PropertySwitchRow(
                    inset = false,
                    title = Strings.editor.gridDisplay,
                    description = Strings.editor.gridAlignHint,
                    checked = isGridVisible,
                    onCheckedChange = onToggleGrid
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(Strings.editor.snapThreshold, style = MaterialTheme.typography.bodyMedium)
                        Text(Strings.editor.snapSensitivityHint, style = MaterialTheme.typography.bodySmall)
                    }
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(
                            "${threshold}px",
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                Slider(
                    value = threshold.toFloat(),
                    onValueChange = { threshold = it.roundToInt() },
                    onValueChangeFinished = { AppConfig.s.controlSnapThresholdPx = threshold },
                    valueRange = 0f..maxThreshold.toFloat(),
                    steps = maxThreshold - 1
                )
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text(Strings.editor.done) } }
    )
}
