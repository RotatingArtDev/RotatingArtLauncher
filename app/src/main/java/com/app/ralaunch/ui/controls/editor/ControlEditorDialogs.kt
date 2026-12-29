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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.controls.views.ControlLayout as ControlLayoutView
import kotlin.math.roundToInt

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
