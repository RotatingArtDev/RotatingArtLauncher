package com.app.ralaunch.ui.controls.editor

import androidx.compose.animation.*
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.Switch
import com.app.ralaunch.ui.component.SettingsEditField
import com.app.ralaunch.ui.component.SettingsSegment
import com.app.ralaunch.ui.component.SettingsSectionLabel
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.config.AppConfig
import kotlin.math.roundToInt

private val PropertyPanelWidth = 376.dp

@Composable
internal fun BoxWithConstraintsScope.PropertyPanel(
    control: ControlData?,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onUpdate: (ControlData) -> Unit,
    onClose: () -> Unit,
    onOpenKeySelector: ((ControlData.Button) -> Unit)? = null,
    onOpenJoystickKeyMapping: ((ControlData.Joystick) -> Unit)? = null,
    onOpenTextureSelector: ((ControlData, String) -> Unit)? = null,
    onOpenPolygonEditor: ((ControlData.Button) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val panelWidth = minOf(maxWidth, PropertyPanelWidth)
    val minX = with(LocalDensity.current) { panelWidth.roundToPx() } - constraints.maxWidth
    val maxY = constraints.maxHeight * 0.65f
    var offset by remember(minX, maxY) { mutableStateOf(Offset.Zero) }
    AnimatedVisibility(
        visible = control != null,
        enter = slideInHorizontally { it } + fadeIn(),
        exit = slideOutHorizontally { it } + fadeOut(),
        modifier = modifier.align(AbsoluteAlignment.CenterRight)
            .absoluteOffset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
    ) {
        Surface(
            modifier = Modifier.width(panelWidth).fillMaxHeight(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 4.dp
        ) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).pointerInput(minX, maxY) {
                            detectDragGestures { change, delta ->
                                change.consume()
                                offset = Offset(
                                    (offset.x + delta.x).coerceIn(minX.coerceAtMost(0).toFloat(), 0f),
                                    (offset.y + delta.y).coerceIn(0f, maxY)
                                )
                            }
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.DragIndicator, Strings.editor.drag, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            Strings.editor.editControlProperties,
                            Modifier.weight(1f).clipToBounds().basicMarquee(),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    IconButton(onClick = onDuplicate) {
                        Icon(Icons.Default.ContentCopy, Strings.editor.copy)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, Strings.editor.deleteControl, tint = MaterialTheme.colorScheme.error)
                    }
                    FilledTonalIconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, Strings.close)
                    }
                }
                if (control != null) key(control.id) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ControlProperties(
                            control, onUpdate, onOpenKeySelector, onOpenJoystickKeyMapping,
                            onOpenTextureSelector, onOpenPolygonEditor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlProperties(
    control: ControlData,
    onUpdate: (ControlData) -> Unit,
    onOpenKeySelector: ((ControlData.Button) -> Unit)?,
    onOpenJoystickKeyMapping: ((ControlData.Joystick) -> Unit)?,
    onOpenTextureSelector: ((ControlData, String) -> Unit)?,
    onOpenPolygonEditor: ((ControlData.Button) -> Unit)?
) {
    PropertySection(title = Strings.editor.categoryBasic) {
        item {
            SettingsEditField(
                value = control.name,
                label = Strings.editor.controlName,
                onChange = { name -> onUpdate(control.deepCopy().apply { this.name = name }) }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.opacityTitle,
                value = control.opacity,
                onValueChange = {
                    val updated = control.deepCopy().apply { opacity = it }
                    onUpdate(updated)
                }
            )
        }
    }

    // ===== 尺寸与位置 =====
    PropertySection(title = Strings.editor.categoryPosition) {
        paddedItem {
            PropertySlider(
                label = Strings.editor.positionX,
                value = control.x,
                onValueChange = {
                    val updated = control.deepCopy().apply { x = it }
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.positionY,
                value = control.y,
                onValueChange = {
                    val updated = control.deepCopy().apply { y = it }
                    onUpdate(updated)
                }
            )
        }
        item {
            PropertySwitchRow(
                title = Strings.editor.autoSize,
                checked = control.isSizeRatioLocked,
                onCheckedChange = {
                    val updated = control.deepCopy().apply {
                        isSizeRatioLocked = it
                    }
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.width,
                value = control.width,
                valueRange = 0.02f..0.5f,
                snapStep = 0.005f,
                valueLabel = { formatPercentWithSingleDecimal(it) },
                onValueChange = { newWidth ->
                    val updated = control.deepCopy().apply {
                        width = newWidth
                        if (isSizeRatioLocked) {
                            height = newWidth
                        }
                    }
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.height,
                value = control.height,
                valueRange = 0.02f..0.5f,
                snapStep = 0.005f,
                valueLabel = { formatPercentWithSingleDecimal(it) },
                onValueChange = { newHeight ->
                    val updated = control.deepCopy().apply {
                        height = newHeight
                        if (isSizeRatioLocked) {
                            width = newHeight
                        }
                    }
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.rotation,
                value = control.rotation / 360f,
                valueLabel = { "${(it * 360).roundToInt()}°" },
                onValueChange = {
                    val updated = control.deepCopy().apply { rotation = it * 360f }
                    onUpdate(updated)
                }
            )
        }
    }

    // ===== 各控件类型专属属性 =====
    when (control) {
        is ControlData.Button -> {
            ButtonPropertySection(
                control = control,
                onUpdate = onUpdate,
                onOpenKeySelector = onOpenKeySelector,
                onOpenTextureSelector = onOpenTextureSelector,
                onOpenPolygonEditor = onOpenPolygonEditor
            )
        }
        is ControlData.Joystick -> {
            JoystickPropertySection(
                control = control,
                onUpdate = onUpdate,
                onOpenJoystickKeyMapping = onOpenJoystickKeyMapping,
                onOpenTextureSelector = onOpenTextureSelector
            )
        }
        is ControlData.TouchPad -> {
            TouchPadPropertySection(
                control = control,
                onUpdate = onUpdate,
                onOpenTextureSelector = onOpenTextureSelector
            )
        }
        is ControlData.MouseWheel -> {
            MouseWheelPropertySection(
                control = control,
                onUpdate = onUpdate,
                onOpenTextureSelector = onOpenTextureSelector
            )
        }
        is ControlData.Text -> {
            TextPropertySection(
                control = control,
                onUpdate = onUpdate,
                onOpenTextureSelector = onOpenTextureSelector
            )
        }
        is ControlData.RadialMenu -> {
            RadialMenuPropertySection(
                control = control,
                onUpdate = onUpdate
            )
        }
        is ControlData.DPad -> {
            DPadPropertySection(
                control = control,
                onUpdate = onUpdate
            )
        }
    }

    // ===== 外观设置 =====
    PropertySection(title = Strings.editor.categoryAppearance) {
        item {
            ColorPickerRow(
                label = Strings.editor.bgColor,
                color = Color(control.bgColor),
                onColorSelected = { color ->
                    val updated = control.deepCopy().apply { bgColor = color.toArgb() }
                    onUpdate(updated)
                }
            )
        }
        item {
            ColorPickerRow(
                label = Strings.editor.strokeColor,
                color = Color(control.strokeColor),
                onColorSelected = { color ->
                    val updated = control.deepCopy().apply { strokeColor = color.toArgb() }
                    onUpdate(updated)
                }
            )
        }
        item {
            ColorPickerRow(
                label = Strings.editor.textColor,
                color = Color(control.textColor),
                onColorSelected = { color ->
                    val updated = control.deepCopy().apply { textColor = color.toArgb() }
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.cornerRadius,
                value = control.cornerRadius / 50f,
                onValueChange = {
                    val updated = control.deepCopy().apply { cornerRadius = it * 50f }
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.borderWidth,
                value = control.strokeWidth / 10f,
                onValueChange = {
                    val updated = control.deepCopy().apply { strokeWidth = it * 10f }
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.borderOpacity,
                value = control.borderOpacity,
                onValueChange = {
                    val updated = control.deepCopy().apply { borderOpacity = it }
                    onUpdate(updated)
                }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.textOpacity,
                value = control.textOpacity,
                onValueChange = {
                    val updated = control.deepCopy().apply { textOpacity = it }
                    onUpdate(updated)
                }
            )
        }
    }

    // ===== 高级设置 =====
    PropertySection(title = Strings.editor.advanced) {
        item {
            PropertySwitchRow(
                title = Strings.editor.visibleInGame,
                description = Strings.editor.visibilityHint,
                checked = control.isVisible,
                onCheckedChange = {
                    val updated = control.deepCopy().apply { isVisible = it }
                    onUpdate(updated)
                }
            )
        }
        item {
            PropertySwitchRow(
                title = Strings.editor.passThrough,
                description = Strings.editor.passThroughDesc,
                checked = control.isPassThrough,
                onCheckedChange = {
                    val updated = control.deepCopy().apply { isPassThrough = it }
                    onUpdate(updated)
                }
            )
        }
    }
}

// 先收集可见行，条件项增减时按实际顺序计算首尾圆角。
internal class PropertySectionScope {
    val rows = mutableListOf<@Composable () -> Unit>()

    fun item(content: @Composable () -> Unit) {
        rows.add(content)
    }

    fun paddedItem(content: @Composable ColumnScope.() -> Unit) {
        item { Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), content = content) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PropertySection(title: String, content: PropertySectionScope.() -> Unit) {
    val rows = PropertySectionScope().apply(content).rows
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        SettingsSectionLabel(title)
        rows.forEachIndexed { index, row -> SettingsSegment(index, rows.size, row) }
    }
}

@Composable
internal fun PropertySwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    description: String? = null,
    inset: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
            .then(if (inset) Modifier.padding(horizontal = 16.dp, vertical = 10.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null
        )
    }
}

@Composable
fun PropertySlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    snapStep: Float? = null,
    onValueChangeFinished: (() -> Unit)? = null,
    valueLabel: (Float) -> String = { "${(it * 100).toInt()}%" }
) {
    val normalizedStep = snapStep?.takeIf { it > 0f }

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(valueLabel(value), Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
        Slider(
            value = value,
            onValueChange = { rawValue ->
                val snappedValue = normalizedStep?.let { step ->
                    val snappedOffset = ((rawValue - valueRange.start) / step).roundToInt() * step
                    (valueRange.start + snappedOffset).coerceIn(valueRange.start, valueRange.endInclusive)
                } ?: rawValue
                onValueChange(snappedValue)
            },
            valueRange = valueRange,
            onValueChangeFinished = onValueChangeFinished
        )
    }
}

private fun formatPercentWithSingleDecimal(value: Float): String {
    val percent = (value * 1000f).roundToInt() / 10f
    return "$percent%"
}

/**
 * 鼠标模式设置组件 - 用于摇杆和触控板的鼠标速度和范围设置
 */
@Composable
internal fun MouseModeSettings() {
    var mouseSpeed by remember {
        mutableStateOf(AppConfig.c.mouseRightStickSpeed.coerceIn(60, 500))
    }
    var rangeLeft by remember { mutableStateOf(AppConfig.c.mouseRightStickRangeLeft) }
    var rangeTop by remember { mutableStateOf(AppConfig.c.mouseRightStickRangeTop) }
    var rangeRight by remember { mutableStateOf(AppConfig.c.mouseRightStickRangeRight) }
    var rangeBottom by remember { mutableStateOf(AppConfig.c.mouseRightStickRangeBottom) }

    PropertySection(Strings.editor.mouse) {
        paddedItem {
            PropertySlider(
                label = Strings.editor.mouseSpeed,
                value = mouseSpeed.toFloat(),
                valueRange = 60f..500f,
                valueLabel = { "${it.toInt()}%" },
                onValueChange = {
                    mouseSpeed = it.roundToInt()
                    AppConfig.c.mouseRightStickSpeed = mouseSpeed
                },
                onValueChangeFinished = { AppConfig.s.mouseRightStickSpeed = mouseSpeed }
            )
        }
        paddedItem {
            Text(Strings.editor.mouseRange, style = MaterialTheme.typography.bodyMedium)
            Text(
                Strings.editor.mouseRangeHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SuggestionChip(
                    onClick = {
                        rangeLeft = 1f; rangeTop = 1f; rangeRight = 1f; rangeBottom = 1f
                        AppConfig.updateSave {
                            it.copy(
                                mouseRightStickRangeLeft = 1f,
                                mouseRightStickRangeTop = 1f,
                                mouseRightStickRangeRight = 1f,
                                mouseRightStickRangeBottom = 1f
                            )
                        }
                    },
                    label = { Text(Strings.editor.fullScreen) }
                )
                SuggestionChip(
                    onClick = {
                        rangeLeft = 0.5f; rangeTop = 0.5f; rangeRight = 0.5f; rangeBottom = 0.5f
                        AppConfig.updateSave {
                            it.copy(
                                mouseRightStickRangeLeft = 0.5f,
                                mouseRightStickRangeTop = 0.5f,
                                mouseRightStickRangeRight = 0.5f,
                                mouseRightStickRangeBottom = 0.5f
                            )
                        }
                    },
                    label = { Text(Strings.editor.halfScreen) }
                )
            }
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.mouseRangeLeft,
                value = rangeLeft,
                onValueChange = {
                    rangeLeft = it
                    AppConfig.c.mouseRightStickRangeLeft = it
                },
                onValueChangeFinished = { AppConfig.s.mouseRightStickRangeLeft = rangeLeft }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.mouseRangeTop,
                value = rangeTop,
                onValueChange = {
                    rangeTop = it
                    AppConfig.c.mouseRightStickRangeTop = it
                },
                onValueChangeFinished = { AppConfig.s.mouseRightStickRangeTop = rangeTop }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.mouseRangeRight,
                value = rangeRight,
                onValueChange = {
                    rangeRight = it
                    AppConfig.c.mouseRightStickRangeRight = it
                },
                onValueChangeFinished = { AppConfig.s.mouseRightStickRangeRight = rangeRight }
            )
        }
        paddedItem {
            PropertySlider(
                label = Strings.editor.mouseRangeBottom,
                value = rangeBottom,
                onValueChange = {
                    rangeBottom = it
                    AppConfig.c.mouseRightStickRangeBottom = it
                },
                onValueChangeFinished = { AppConfig.s.mouseRightStickRangeBottom = rangeBottom }
            )
        }
    }
}

/**
 * 颜色选择行 - 显示颜色预览和触发颜色选择器
 */
@Composable
fun ColorPickerRow(
    label: String,
    color: Color,
    onColorSelected: (Color) -> Unit
) {
    var showColorPicker by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth().clickable { showColorPicker = true }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = String.format("#%08X", color.toArgb()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // 底色让半透明颜色也能看清
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            colors = listOf(Color(0xFF404040), Color(0xFF606060))
                        )
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(color)
                )
            }
        }
    }

    if (showColorPicker) {
        com.app.ralaunch.ui.component.ColorPickerDialog(
            currentColor = color.toArgb(),
            onSelect = { selectedColor ->
                onColorSelected(Color(selectedColor))
            },
            onDismiss = { showColorPicker = false }
        )
    }
}
