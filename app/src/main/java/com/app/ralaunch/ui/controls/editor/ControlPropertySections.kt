package com.app.ralaunch.ui.controls.editor

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.ui.component.SettingsEditField

/**
 * 按钮控件属性区
 */
@Composable
fun ButtonPropertySection(
    control: ControlData.Button,
    onUpdate: (ControlData) -> Unit,
    packId: String?,
    onOpenPolygonEditor: ((ControlData.Button) -> Unit)?
) {
    PropertySection(title = Strings.editor.buttonSettings) {
        // 按键选择
        paddedItem {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(Strings.editor.keyMapping, style = MaterialTheme.typography.bodyMedium)
                KeyBindingButton(control.keycode) { code, _ ->
                    val updated = control.deepCopy() as ControlData.Button
                    updated.keycode = code
                    onUpdate(updated)
                }
            }
        }

        // 输入模式选择
        paddedItem {
            Text(Strings.editor.inputMode, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        }
        item {
            PropertySwitchRow(
                title = Strings.editor.toggleMode,
                description = Strings.editor.toggleModeDesc,
                checked = control.isToggle,
                onCheckedChange = {
                    val updated = control.deepCopy() as ControlData.Button
                    updated.isToggle = it
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            Text(Strings.editor.controlShape, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        }

        if (control.shape == ControlData.Button.Shape.POLYGON) {
            paddedItem {
                FilledTonalButton(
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
    }

    // 按钮纹理设置
    PropertySection(title = Strings.editor.texture) {
        item {
            TextureSettingItem(Strings.editor.textureStates.normal, packId, control.texture.normal) { texture ->
                val updated = control.deepCopy() as ControlData.Button
                updated.texture = updated.texture.copy(normal = texture)
                onUpdate(updated)
            }
        }
        item {
            TextureSettingItem(Strings.editor.textureStates.pressed, packId, control.texture.pressed) { texture ->
                val updated = control.deepCopy() as ControlData.Button
                updated.texture = updated.texture.copy(pressed = texture)
                onUpdate(updated)
            }
        }

        if (control.isToggle) {
            item {
                TextureSettingItem(Strings.editor.textureStates.toggled, packId, control.texture.toggled) { texture ->
                    val updated = control.deepCopy() as ControlData.Button
                    updated.texture = updated.texture.copy(toggled = texture)
                    onUpdate(updated)
                }
            }
        }

        if (control.texture.normal.enabled) {
            item {
                PropertySwitchRow(
                    title = Strings.editor.customShape,
                    description = Strings.editor.customShapeHint,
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
    packId: String?
) {
    PropertySection(title = Strings.editor.joystickSettings) {
        paddedItem {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(Strings.editor.keyMapping, style = MaterialTheme.typography.bodyMedium)
                FilledTonalButton(
                    onClick = { onOpenJoystickKeyMapping?.invoke(control) }
                ) {
                    Icon(Icons.Default.Gamepad, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(Strings.editor.set)
                }
            }
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.joystickKnobSize,
                value = control.stickKnobSize,
                onValueChange = {
                    val updated = control.deepCopy() as ControlData.Joystick
                    updated.stickKnobSize = it
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.joystickKnobOpacity,
                value = control.stickOpacity,
                onValueChange = {
                    val updated = control.deepCopy() as ControlData.Joystick
                    updated.stickOpacity = it
                    onUpdate(updated)
                }
            )
        }
        item {
            PropertySwitchRow(
                title = Strings.editor.rightStickMode,
                description = Strings.editor.rightStickModeHint,
                checked = control.isRightStick,
                onCheckedChange = {
                    val updated = control.deepCopy() as ControlData.Joystick
                    updated.isRightStick = it
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            Text(Strings.editor.inputMode, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        }
    }
    if (control.mode == ControlData.Joystick.Mode.MOUSE) MouseModeSettings()

    // 摇杆纹理设置
    PropertySection(title = Strings.editor.texture) {
        item {
            TextureSettingItem(Strings.editor.textureStates.background, packId, control.texture.background) { texture ->
                val updated = control.deepCopy() as ControlData.Joystick
                updated.texture = updated.texture.copy(background = texture)
                onUpdate(updated)
            }
        }
        item {
            TextureSettingItem(Strings.editor.textureStates.knob, packId, control.texture.knob) { texture ->
                val updated = control.deepCopy() as ControlData.Joystick
                updated.texture = updated.texture.copy(knob = texture)
                onUpdate(updated)
            }
        }
    }
}

/**
 * 触控板控件属性区
 */
@Composable
fun TouchPadPropertySection(
    control: ControlData.TouchPad,
    onUpdate: (ControlData) -> Unit,
    packId: String?
) {
    PropertySection(title = Strings.editor.touchpadSettings) {
        item {
            PropertySwitchRow(
                title = Strings.editor.doubleClickJoystick,
                description = Strings.editor.doubleClickJoystickDesc,
                checked = control.isDoubleClickSimulateJoystick,
                onCheckedChange = {
                    val updated = control.deepCopy() as ControlData.TouchPad
                    updated.isDoubleClickSimulateJoystick = it
                    onUpdate(updated)
                }
            )
        }
    }
    MouseModeSettings(showRange = control.isDoubleClickSimulateJoystick)

    PropertySection(title = Strings.editor.texture) {
        item {
            TextureSettingItem(Strings.editor.textureStates.background, packId, control.texture.background) { texture ->
                val updated = control.deepCopy() as ControlData.TouchPad
                updated.texture = updated.texture.copy(background = texture)
                onUpdate(updated)
            }
        }
    }
}

/**
 * 滚轮控件属性区
 */
@Composable
fun MouseWheelPropertySection(
    control: ControlData.MouseWheel,
    onUpdate: (ControlData) -> Unit,
    packId: String?
) {
    PropertySection(title = Strings.editor.mousewheelSettings) {
        paddedItem {
            Text(Strings.editor.wheelDirection, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        }
        item {
            PropertySwitchRow(
                title = Strings.editor.mousewheelReverse,
                description = Strings.editor.mousewheelReverseDesc,
                checked = control.reverseDirection,
                onCheckedChange = {
                    val updated = control.deepCopy() as ControlData.MouseWheel
                    updated.reverseDirection = it
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.mousewheelSensitivity,
                value = (control.scrollSensitivity - 10f) / 90f,
                onValueChange = {
                    val updated = control.deepCopy() as ControlData.MouseWheel
                    updated.scrollSensitivity = 10f + it * 90f
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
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
    }

    PropertySection(title = Strings.editor.texture) {
        item {
            TextureSettingItem(Strings.editor.textureStates.background, packId, control.texture.background) { texture ->
                val updated = control.deepCopy() as ControlData.MouseWheel
                updated.texture = updated.texture.copy(background = texture)
                onUpdate(updated)
            }
        }
    }
}

/**
 * 文本控件属性区
 */
@Composable
fun TextPropertySection(
    control: ControlData.Text,
    onUpdate: (ControlData) -> Unit,
    packId: String?
) {
    PropertySection(title = Strings.editor.textSettings) {
        item {
            SettingsEditField(
                value = control.displayText,
                label = Strings.editor.textContent,
                multiline = true,
                onChange = {
                    val updated = control.deepCopy() as ControlData.Text
                    updated.displayText = it
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            Text(Strings.editor.controlShape, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
    }

    PropertySection(title = Strings.editor.texture) {
        item {
            TextureSettingItem(Strings.editor.textureStates.background, packId, control.texture.background) { texture ->
                val updated = control.deepCopy() as ControlData.Text
                updated.texture = updated.texture.copy(background = texture)
                onUpdate(updated)
            }
        }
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
        item {
            PropertySwitchRow(
                title = Strings.editor.previewExpanded,
                description = Strings.editor.previewExpandedHint,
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
        paddedItem {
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
        }
        paddedItem {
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
        }
        paddedItem {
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
        }
        paddedItem {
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
        }
        item {
            PropertySwitchRow(
                title = Strings.editor.showDividers,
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
        item {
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
        }
        item {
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
    }

    PropertySection(title = Strings.editor.sectorKeyBinding) {
        val sectorCount = control.sectorCount.coerceAtMost(control.sectors.size)
        for (i in 0 until sectorCount) {
            val sector = control.sectors[i]
            val isSectorSelected = control.editorPreviewExpanded && control.editorSelectedSector == i
            paddedItem {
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
        paddedItem {
            DPadKeyRow(
                label = Strings.keys.arrowUp,
                keycode = control.upKeycode,
                onKeycodeChange = { keycode ->
                    val updated = control.deepCopy() as ControlData.DPad
                    updated.upKeycode = keycode
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            DPadKeyRow(
                label = Strings.keys.arrowDown,
                keycode = control.downKeycode,
                onKeycodeChange = { keycode ->
                    val updated = control.deepCopy() as ControlData.DPad
                    updated.downKeycode = keycode
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            DPadKeyRow(
                label = Strings.keys.arrowLeft,
                keycode = control.leftKeycode,
                onKeycodeChange = { keycode ->
                    val updated = control.deepCopy() as ControlData.DPad
                    updated.leftKeycode = keycode
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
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

}
