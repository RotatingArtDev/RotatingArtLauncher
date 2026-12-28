package com.app.ralaunch.ui.controls.editor

import androidx.compose.animation.*
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.checkerboardBackground
import com.app.ralaunch.ui.component.Switch
import com.app.ralaunch.ui.component.SettingsEditField
import com.app.ralaunch.ui.component.SettingsSegment
import com.app.ralaunch.ui.component.SettingsSectionLabel
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.config.AppConfig
import kotlin.math.roundToInt

private val PropertyPanelWidth = 376.dp

private class PanelPlacement(val openLeft: Boolean, minX: Int) {
    var offset by mutableStateOf(if (openLeft) Offset(minX.toFloat(), 0f) else Offset.Zero)
}

@Composable
internal fun BoxWithConstraintsScope.PropertyPanel(
    control: ControlData?,
    canvasSize: IntSize,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onUpdate: (ControlData) -> Unit,
    onClose: () -> Unit,
    packId: String?,
    onOpenJoystickKeyMapping: ((ControlData.Joystick) -> Unit)? = null,
    onOpenPolygonEditor: ((ControlData.Button) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val panelWidth = minOf(maxWidth, PropertyPanelWidth)
    val minX = with(LocalDensity.current) { panelWidth.roundToPx() } - constraints.maxWidth
    val maxY = constraints.maxHeight * 0.65f
    // 只在打开时选边，调整坐标时不跳位，退出动画沿用原位置。
    var lastPlacement by remember { mutableStateOf(PanelPlacement(false, 0)) }
    val placement = remember(control?.id, canvasSize, minX, maxY) {
        if (control == null) return@remember lastPlacement
        // x 相对画布宽度，控件宽度相对画布高度。
        val centerX = control.x * canvasSize.width + control.width * canvasSize.height / 2f
        PanelPlacement(centerX > canvasSize.width / 2f, minX)
    }
    SideEffect { lastPlacement = placement }
    val openLeft = placement.openLeft
    AnimatedVisibility(
        visible = control != null,
        enter = slideInHorizontally { if (openLeft) -it else it } + fadeIn(),
        exit = slideOutHorizontally { if (openLeft) -it else it } + fadeOut(),
        modifier = modifier.align(AbsoluteAlignment.CenterRight)
            .absoluteOffset { with(placement.offset) { IntOffset(x.roundToInt(), y.roundToInt()) } }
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
                        Modifier.weight(1f).heightIn(min = 48.dp).pointerInput(placement) {
                            detectDragGestures { change, delta ->
                                change.consume()
                                val offset = placement.offset
                                placement.offset = Offset(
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
                            control, onUpdate, onOpenJoystickKeyMapping,
                            packId, onOpenPolygonEditor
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
    onOpenJoystickKeyMapping: ((ControlData.Joystick) -> Unit)?,
    packId: String?,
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
                packId = packId,
                onOpenPolygonEditor = onOpenPolygonEditor
            )
        }
        is ControlData.Joystick -> {
            JoystickPropertySection(
                control = control,
                onUpdate = onUpdate,
                onOpenJoystickKeyMapping = onOpenJoystickKeyMapping,
                packId = packId
            )
        }
        is ControlData.TouchPad -> {
            TouchPadPropertySection(
                control = control,
                onUpdate = onUpdate,
                packId = packId
            )
        }
        is ControlData.MouseWheel -> {
            MouseWheelPropertySection(
                control = control,
                onUpdate = onUpdate,
                packId = packId
            )
        }
        is ControlData.Text -> {
            TextPropertySection(
                control = control,
                onUpdate = onUpdate,
                packId = packId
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
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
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
            interactionSource = interactionSource,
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
internal fun MouseModeSettings(showRange: Boolean = false) {
    var mouseSpeed by remember {
        mutableStateOf(AppConfig.c.mouseRightStickSpeed.coerceIn(60, 500))
    }
    val settings by AppConfig.state.collectAsState()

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
        if (!showRange) return@PropertySection
        item {
            PropertySwitchRow(
                title = Strings.editor.mouseRange,
                description = Strings.editor.mouseRangeHint,
                checked = settings.mouseRangeEnabled,
                onCheckedChange = { AppConfig.s.mouseRangeEnabled = it }
            )
        }
        if (settings.mouseRangeEnabled) {
            paddedItem {
                PropertySlider(
                    label = Strings.editor.mouseRangeRadius,
                    value = settings.mouseRangeRadius,
                    valueRange = 0.01f..1f,
                    valueLabel = { "${(it * 100).roundToInt()}%" },
                    interactionSource = LocalMouseRangeInteraction.current,
                    onValueChange = { AppConfig.c.mouseRangeRadius = it },
                    onValueChangeFinished = { AppConfig.s.mouseRangeRadius = AppConfig.value.mouseRangeRadius }
                )
            }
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
            Box(
                Modifier.size(36.dp).clip(MaterialTheme.shapes.small)
                    .checkerboardBackground(5.dp).background(color)
            )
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
