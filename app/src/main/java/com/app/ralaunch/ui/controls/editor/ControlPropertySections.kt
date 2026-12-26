package com.app.ralaunch.ui.controls.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.controls.KeyMapper
import com.app.ralaunch.models.ControlData

/**
 * 按钮控件属性区
 */
@Composable
fun ButtonPropertySection(
    control: ControlData.Button,
    onUpdate: (ControlData) -> Unit,
    onOpenKeySelector: ((ControlData.Button) -> Unit)?,
    onOpenTextureSelector: ((ControlData, String) -> Unit)?,
    onOpenPolygonEditor: ((ControlData.Button) -> Unit)?
) {
    PropertySection(title = Strings.editor.buttonSettings) {
        // 按键选择
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(Strings.editor.keyMapping, style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                onClick = { onOpenKeySelector?.invoke(control) }
            ) {
                Text(KeyMapper.getKeyName(control.keycode))
            }
        }
        
        // 输入模式选择
        Text(Strings.editor.inputMode, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = control.mode == ControlData.Button.Mode.KEYBOARD,
                onClick = {
                    val updated = control.deepCopy() as ControlData.Button
                    updated.mode = ControlData.Button.Mode.KEYBOARD
                    onUpdate(updated)
                },
                label = { Text(Strings.keys.keyboard) }
            )
            FilterChip(
                selected = control.mode == ControlData.Button.Mode.GAMEPAD,
                onClick = {
                    val updated = control.deepCopy() as ControlData.Button
                    updated.mode = ControlData.Button.Mode.GAMEPAD
                    onUpdate(updated)
                },
                label = { Text(Strings.keys.selectorGamepadMode) }
            )
        }
        
        Spacer(modifier = Modifier.height(4.dp))
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(Strings.editor.toggleMode, style = MaterialTheme.typography.bodyMedium)
                Text(Strings.editor.toggleModeDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = control.isToggle,
                onCheckedChange = {
                    val updated = control.deepCopy() as ControlData.Button
                    updated.isToggle = it
                    onUpdate(updated)
                }
            )
        }

        Text(Strings.editor.controlShape, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = control.shape == ControlData.Button.Shape.RECTANGLE,
                onClick = {
                    val updated = control.deepCopy() as ControlData.Button
                    updated.shape = ControlData.Button.Shape.RECTANGLE
                    onUpdate(updated)
                },
                label = { Text(Strings.editor.shapeRectangle) }
            )
            FilterChip(
                selected = control.shape == ControlData.Button.Shape.CIRCLE,
                onClick = {
                    val updated = control.deepCopy() as ControlData.Button
                    updated.shape = ControlData.Button.Shape.CIRCLE
                    onUpdate(updated)
                },
                label = { Text(Strings.editor.shapeCircle) }
            )
            FilterChip(
                selected = control.shape == ControlData.Button.Shape.POLYGON,
                onClick = {
                    val updated = control.deepCopy() as ControlData.Button
                    updated.shape = ControlData.Button.Shape.POLYGON
                    if (updated.polygonPoints.isEmpty()) {
                        updated.polygonPoints = listOf(
                            ControlData.Button.Point(0.5f, 0.1f),
                            ControlData.Button.Point(0.9f, 0.9f),
                            ControlData.Button.Point(0.1f, 0.9f)
                        )
                    }
                    onUpdate(updated)
                },
                label = { Text(Strings.editor.polygon) }
            )
        }
        
        if (control.shape == ControlData.Button.Shape.POLYGON) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { onOpenPolygonEditor?.invoke(control) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    Strings.editor.polygonEditWithVertexCount(control.polygonPoints.size)
                )
            }
        }
    }

    // 按钮纹理设置
    PropertySection(title = Strings.editor.texture) {
        TextureSettingItem(
            label = Strings.editor.textureStates.normal,
            hasTexture = control.texture.normal.enabled,
            onClick = { onOpenTextureSelector?.invoke(control, "normal") }
        )
        TextureSettingItem(
            label = Strings.editor.textureStates.pressed,
            hasTexture = control.texture.pressed.enabled,
            onClick = { onOpenTextureSelector?.invoke(control, "pressed") }
        )
        if (control.isToggle) {
            TextureSettingItem(
                label = Strings.editor.textureStates.toggled,
                hasTexture = control.texture.toggled.enabled,
                onClick = { onOpenTextureSelector?.invoke(control, "toggled") }
            )
        }
        
        if (control.texture.normal.enabled) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(Strings.editor.customShape, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        Strings.editor.customShapeHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = control.useTextureAlphaHitTest,
                    onCheckedChange = {
                        val updated = control.deepCopy() as ControlData.Button
                        updated.useTextureAlphaHitTest = it
                        onUpdate(updated)
                    }
                )
            }
        }
    }
}

/**
 * 摇杆控件属性区
 */
@Composable
fun JoystickPropertySection(
    control: ControlData.Joystick,
    onUpdate: (ControlData) -> Unit,
    onOpenJoystickKeyMapping: ((ControlData.Joystick) -> Unit)?,
    onOpenTextureSelector: ((ControlData, String) -> Unit)?
) {
    PropertySection(title = Strings.editor.joystickSettings) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(Strings.editor.keyMapping, style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                onClick = { onOpenJoystickKeyMapping?.invoke(control) }
            ) {
                Icon(Icons.Default.Gamepad, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(Strings.editor.set)
            }
        }

        PropertySlider(
            label = Strings.editor.joystickKnobSize,
            value = control.stickKnobSize,
            onValueChange = {
                val updated = control.deepCopy() as ControlData.Joystick
                updated.stickKnobSize = it
                onUpdate(updated)
            }
        )
        
        PropertySlider(
            label = Strings.editor.joystickKnobOpacity,
            value = control.stickOpacity,
            onValueChange = {
                val updated = control.deepCopy() as ControlData.Joystick
                updated.stickOpacity = it
                onUpdate(updated)
            }
        )
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(Strings.editor.rightStickMode, style = MaterialTheme.typography.bodyMedium)
                Text(
                    Strings.editor.rightStickModeHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = control.isRightStick,
                onCheckedChange = {
                    val updated = control.deepCopy() as ControlData.Joystick
                    updated.isRightStick = it
                    onUpdate(updated)
                }
            )
        }

        Text(Strings.editor.inputMode, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = control.mode == ControlData.Joystick.Mode.KEYBOARD,
                onClick = {
                    val updated = control.deepCopy() as ControlData.Joystick
                    updated.mode = ControlData.Joystick.Mode.KEYBOARD
                    onUpdate(updated)
                },
                label = { Text(Strings.keys.keyboard) }
            )
            FilterChip(
                selected = control.mode == ControlData.Joystick.Mode.GAMEPAD,
                onClick = {
                    val updated = control.deepCopy() as ControlData.Joystick
                    updated.mode = ControlData.Joystick.Mode.GAMEPAD
                    onUpdate(updated)
                },
                label = { Text(Strings.keys.selectorGamepadMode) }
            )
            FilterChip(
                selected = control.mode == ControlData.Joystick.Mode.MOUSE,
                onClick = {
                    val updated = control.deepCopy() as ControlData.Joystick
                    updated.mode = ControlData.Joystick.Mode.MOUSE
                    onUpdate(updated)
                },
                label = { Text(Strings.editor.mouse) }
            )
        }
        
        if (control.mode == ControlData.Joystick.Mode.MOUSE) {
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(8.dp))
            MouseModeSettings()
        }
    }

    // 摇杆纹理设置
    PropertySection(title = Strings.editor.texture) {
        TextureSettingItem(
            label = Strings.editor.textureStates.background,
            hasTexture = control.texture.background.enabled,
            onClick = { onOpenTextureSelector?.invoke(control, "background") }
        )
        TextureSettingItem(
            label = Strings.editor.textureStates.knob,
            hasTexture = control.texture.knob.enabled,
            onClick = { onOpenTextureSelector?.invoke(control, "knob") }
        )
    }
}

/**
 * 触控板控件属性区
 */
@Composable
fun TouchPadPropertySection(
    control: ControlData.TouchPad,
    onUpdate: (ControlData) -> Unit,
    onOpenTextureSelector: ((ControlData, String) -> Unit)?
) {
    PropertySection(title = Strings.editor.touchpadSettings) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(Strings.editor.doubleClickJoystick, style = MaterialTheme.typography.bodyMedium)
                Text(
                    Strings.editor.doubleClickJoystickDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = control.isDoubleClickSimulateJoystick,
                onCheckedChange = {
                    val updated = control.deepCopy() as ControlData.TouchPad
                    updated.isDoubleClickSimulateJoystick = it
                    onUpdate(updated)
                }
            )
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(8.dp))
        
        MouseModeSettings()
    }
    
    PropertySection(title = Strings.editor.texture) {
        TextureSettingItem(
            label = Strings.editor.textureStates.background,
            hasTexture = control.texture.background.enabled,
            onClick = { onOpenTextureSelector?.invoke(control, "background") }
        )
    }
}

/**
 * 滚轮控件属性区
 */
@Composable
fun MouseWheelPropertySection(
    control: ControlData.MouseWheel,
    onUpdate: (ControlData) -> Unit,
    onOpenTextureSelector: ((ControlData, String) -> Unit)?
) {
    PropertySection(title = Strings.editor.mousewheelSettings) {
        Text(Strings.editor.wheelDirection, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = control.orientation == ControlData.MouseWheel.Orientation.VERTICAL,
                onClick = {
                    val updated = control.deepCopy() as ControlData.MouseWheel
                    updated.orientation = ControlData.MouseWheel.Orientation.VERTICAL
                    onUpdate(updated)
                },
                label = { Text(Strings.editor.vertical) }
            )
            FilterChip(
                selected = control.orientation == ControlData.MouseWheel.Orientation.HORIZONTAL,
                onClick = {
                    val updated = control.deepCopy() as ControlData.MouseWheel
                    updated.orientation = ControlData.MouseWheel.Orientation.HORIZONTAL
                    onUpdate(updated)
                },
                label = { Text(Strings.editor.horizontal) }
            )
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(Strings.editor.mousewheelReverse, style = MaterialTheme.typography.bodyMedium)
                Text(
                    Strings.editor.mousewheelReverseDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = control.reverseDirection,
                onCheckedChange = {
                    val updated = control.deepCopy() as ControlData.MouseWheel
                    updated.reverseDirection = it
                    onUpdate(updated)
                }
            )
        }
        
        PropertySlider(
            label = Strings.editor.mousewheelSensitivity,
            value = (control.scrollSensitivity - 10f) / 90f,
            onValueChange = {
                val updated = control.deepCopy() as ControlData.MouseWheel
                updated.scrollSensitivity = 10f + it * 90f
                onUpdate(updated)
            }
        )
        
        PropertySlider(
            label = Strings.editor.mousewheelRatio,
            value = (control.scrollRatio - 0.1f) / 4.9f,
            onValueChange = {
                val updated = control.deepCopy() as ControlData.MouseWheel
                updated.scrollRatio = 0.1f + it * 4.9f
                onUpdate(updated)
            }
        )
    }
    
    PropertySection(title = Strings.editor.texture) {
        TextureSettingItem(
            label = Strings.editor.textureStates.background,
            hasTexture = control.texture.background.enabled,
            onClick = { onOpenTextureSelector?.invoke(control, "background") }
        )
    }
}

/**
 * 文本控件属性区
 */
@Composable
fun TextPropertySection(
    control: ControlData.Text,
    onUpdate: (ControlData) -> Unit,
    onOpenTextureSelector: ((ControlData, String) -> Unit)?
) {
    PropertySection(title = Strings.editor.textSettings) {
        OutlinedTextField(
            value = control.displayText,
            onValueChange = { 
                val updated = control.deepCopy() as ControlData.Text
                updated.displayText = it
                onUpdate(updated)
            },
            label = { Text(Strings.editor.textContent) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp)
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(Strings.editor.controlShape, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = control.shape == ControlData.Text.Shape.RECTANGLE,
                onClick = {
                    val updated = control.deepCopy() as ControlData.Text
                    updated.shape = ControlData.Text.Shape.RECTANGLE
                    onUpdate(updated)
                },
                label = { Text(Strings.editor.shapeRectangle) }
            )
            FilterChip(
                selected = control.shape == ControlData.Text.Shape.CIRCLE,
                onClick = {
                    val updated = control.deepCopy() as ControlData.Text
                    updated.shape = ControlData.Text.Shape.CIRCLE
                    onUpdate(updated)
                },
                label = { Text(Strings.editor.shapeCircle) }
            )
        }
    }
    
    PropertySection(title = Strings.editor.texture) {
        TextureSettingItem(
            label = Strings.editor.textureStates.background,
            hasTexture = control.texture.background.enabled,
            onClick = { onOpenTextureSelector?.invoke(control, "background") }
        )
    }
}

/**
 * 轮盘控件属性区
 */
@Composable
fun RadialMenuPropertySection(
    control: ControlData.RadialMenu,
    onUpdate: (ControlData) -> Unit
) {
    PropertySection(title = Strings.editor.radialMenuSettings) {
        // 预览展开开关
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(Strings.editor.previewExpanded, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                Text(
                    Strings.editor.previewExpandedHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = control.editorPreviewExpanded,
                onCheckedChange = {
                    val updated = control.deepCopy() as ControlData.RadialMenu
                    updated.editorPreviewExpanded = it
                    // 关闭预览时重置选中扇区
                    updated.editorSelectedSector = if (it) control.editorSelectedSector else -1
                    onUpdate(updated)
                }
            )
        }
        
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        
        Text(
            Strings.editor.radialSectorCount(control.sectorCount),
            style = MaterialTheme.typography.labelMedium
        )
        Slider(
            value = control.sectorCount.toFloat(),
            onValueChange = {
                val updated = control.deepCopy() as ControlData.RadialMenu
                updated.sectorCount = it.toInt().coerceIn(4, 12)
                while (updated.sectors.size < updated.sectorCount) {
                    updated.sectors.add(ControlData.RadialMenu.Sector(
                        keycode = ControlData.KeyCode.UNKNOWN,
                        label = "${updated.sectors.size + 1}"
                    ))
                }
                // 保持预览状态
                updated.editorPreviewExpanded = control.editorPreviewExpanded
                updated.editorSelectedSector = control.editorSelectedSector
                onUpdate(updated)
            },
            valueRange = 4f..12f,
            steps = 7
        )
        
        PropertySlider(
            label = Strings.editor.expandedSize,
            value = control.expandedScale / 4f,
            onValueChange = { newValue ->
                val updated = control.deepCopy() as ControlData.RadialMenu
                updated.expandedScale = newValue * 4f
                updated.editorPreviewExpanded = control.editorPreviewExpanded
                updated.editorSelectedSector = control.editorSelectedSector
                onUpdate(updated)
            }
        )
        
        PropertySlider(
            label = Strings.editor.deadZone,
            value = control.deadZoneRatio,
            onValueChange = { newValue ->
                val updated = control.deepCopy() as ControlData.RadialMenu
                updated.deadZoneRatio = newValue
                updated.editorPreviewExpanded = control.editorPreviewExpanded
                updated.editorSelectedSector = control.editorSelectedSector
                onUpdate(updated)
            }
        )

        Text(
            Strings.editor.expandAnimationMs(control.expandDuration),
            style = MaterialTheme.typography.labelMedium
        )
        Slider(
            value = control.expandDuration.toFloat(),
            onValueChange = {
                val updated = control.deepCopy() as ControlData.RadialMenu
                updated.expandDuration = it.toInt()
                updated.editorPreviewExpanded = control.editorPreviewExpanded
                updated.editorSelectedSector = control.editorSelectedSector
                onUpdate(updated)
            },
            valueRange = 50f..500f,
            steps = 8
        )
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(Strings.editor.showDividers, style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = control.showDividers,
                onCheckedChange = {
                    val updated = control.deepCopy() as ControlData.RadialMenu
                    updated.showDividers = it
                    updated.editorPreviewExpanded = control.editorPreviewExpanded
                    updated.editorSelectedSector = control.editorSelectedSector
                    onUpdate(updated)
                }
            )
        }
    }

    PropertySection(title = Strings.editor.radialMenuColors) {
        ColorPickerRow(
            label = Strings.editor.selectedHighlight,
            color = Color(control.selectedColor),
            onColorSelected = { color ->
                val updated = control.deepCopy() as ControlData.RadialMenu
                updated.selectedColor = color.toArgb()
                updated.editorPreviewExpanded = control.editorPreviewExpanded
                updated.editorSelectedSector = control.editorSelectedSector
                onUpdate(updated)
            }
        )
        
        ColorPickerRow(
            label = Strings.editor.dividerColor,
            color = Color(control.dividerColor),
            onColorSelected = { color ->
                val updated = control.deepCopy() as ControlData.RadialMenu
                updated.dividerColor = color.toArgb()
                updated.editorPreviewExpanded = control.editorPreviewExpanded
                updated.editorSelectedSector = control.editorSelectedSector
                onUpdate(updated)
            }
        )
    }
    
    PropertySection(title = Strings.editor.sectorKeyBinding) {
        val sectorCount = control.sectorCount.coerceAtMost(control.sectors.size)
        for (i in 0 until sectorCount) {
            val sector = control.sectors[i]
            val isSectorSelected = control.editorPreviewExpanded && control.editorSelectedSector == i
            RadialMenuSectorRow(
                index = i,
                sector = sector,
                isSelected = isSectorSelected,
                onSelect = if (control.editorPreviewExpanded) {
                    {
                        val updated = control.deepCopy() as ControlData.RadialMenu
                        updated.editorPreviewExpanded = control.editorPreviewExpanded
                        // 切换选中：再次点击取消选中
                        updated.editorSelectedSector = if (control.editorSelectedSector == i) -1 else i
                        onUpdate(updated)
                    }
                } else null,
                onSectorChange = { updatedSector ->
                    val updated = control.deepCopy() as ControlData.RadialMenu
                    updated.sectors[i] = updatedSector
                    updated.editorPreviewExpanded = control.editorPreviewExpanded
                    updated.editorSelectedSector = control.editorSelectedSector
                    onUpdate(updated)
                }
            )
            if (i < sectorCount - 1) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                )
            }
        }
    }
}

/**
 * 十字键控件属性区
 */
@Composable
fun DPadPropertySection(
    control: ControlData.DPad,
    onUpdate: (ControlData) -> Unit
) {
    PropertySection(title = Strings.editor.directionKeys) {
        DPadKeyRow(
            label = Strings.keys.arrowUp,
            keycode = control.upKeycode,
            onKeycodeChange = { keycode ->
                val updated = control.deepCopy() as ControlData.DPad
                updated.upKeycode = keycode
                onUpdate(updated)
            }
        )
        
        DPadKeyRow(
            label = Strings.keys.arrowDown,
            keycode = control.downKeycode,
            onKeycodeChange = { keycode ->
                val updated = control.deepCopy() as ControlData.DPad
                updated.downKeycode = keycode
                onUpdate(updated)
            }
        )
        
        DPadKeyRow(
            label = Strings.keys.arrowLeft,
            keycode = control.leftKeycode,
            onKeycodeChange = { keycode ->
                val updated = control.deepCopy() as ControlData.DPad
                updated.leftKeycode = keycode
                onUpdate(updated)
            }
        )
        
        DPadKeyRow(
            label = Strings.keys.arrowRight,
            keycode = control.rightKeycode,
            onKeycodeChange = { keycode ->
                val updated = control.deepCopy() as ControlData.DPad
                updated.rightKeycode = keycode
                onUpdate(updated)
            }
        )
    }
    
}
