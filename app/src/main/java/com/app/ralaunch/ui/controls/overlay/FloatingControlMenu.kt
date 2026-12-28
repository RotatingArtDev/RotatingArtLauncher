package com.app.ralaunch.ui.controls.overlay

import androidx.compose.animation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.models.AppSettings
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.logging.ConsoleManager
import com.app.ralaunch.ui.component.Switch
import com.app.ralaunch.ui.controls.editor.EditorMenuButton
import com.app.ralaunch.ui.controls.editor.EditorTools
import kotlin.math.roundToInt

@Stable
internal class FloatingMenuState(val controlsVisible: () -> Boolean) {
    var isExpanded by mutableStateOf(false)
    var isGhostMode by mutableStateOf(false)
    var isPaletteVisible by mutableStateOf(false)
    var isGridVisible by mutableStateOf(true)
    var isInEditMode by mutableStateOf(false)
    var isFloatingBallVisible by mutableStateOf(true)
    var isDragging by mutableStateOf(false)
    var availablePacks by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var activePackId by mutableStateOf<String?>(null)
    var isLayoutPickerVisible by mutableStateOf(false)

    fun closeMenu() {
        isPaletteVisible = false
        isExpanded = false
    }
}

internal interface FloatingMenuCallbacks {
    fun onAddControl(type: String)
    fun onSave()
    fun onOpenSettings()
    fun onEnterEditMode()
    fun onExitEditMode()
    fun onToggleControls()
    fun onFpsDisplayChanged(enabled: Boolean)
    fun onTouchEventChanged(enabled: Boolean)
    fun onExitGame()
    fun onSwitchPack(packId: String)
    fun onToggleDebugLog()
}

@Composable
internal fun FloatingControlMenu(
    state: FloatingMenuState,
    callbacks: FloatingMenuCallbacks,
    propertyPanelVisible: Boolean
) {
    val showBall = state.isFloatingBallVisible && !state.isExpanded && !propertyPanelVisible
    var draggingBall by remember(showBall) { mutableStateOf(false) }
    BoxWithConstraints(
        Modifier.fillMaxSize().displayCutoutPadding().padding(12.dp).graphicsLayer {
            alpha = if (draggingBall || state.isDragging || state.isGhostMode) 0.35f else 1f
        }
    ) {
        EditorMenuButton(
            visible = showBall,
            onClick = { state.isExpanded = true },
            onDragging = { draggingBall = it }
        )
        if (state.isInEditMode) {
            EditorTools(
                expanded = state.isExpanded,
                isPaletteVisible = state.isPaletteVisible,
                isGhostMode = state.isGhostMode,
                isGridVisible = state.isGridVisible,
                onTogglePalette = { state.isPaletteVisible = !state.isPaletteVisible },
                onToggleGhostMode = { state.isGhostMode = !state.isGhostMode },
                onToggleGrid = { state.isGridVisible = !state.isGridVisible },
                onOpenSettings = callbacks::onOpenSettings,
                onSave = callbacks::onSave,
                onCloseMenu = state::closeMenu,
                onAddControl = callbacks::onAddControl,
                onExit = callbacks::onExitEditMode,
                exitLabel = Strings.editor.exitEditMode
            )
        } else {
            var offset by remember { mutableStateOf(Offset.Zero) }
            var size by remember { mutableStateOf(IntSize.Zero) }
            val maxX = (constraints.maxWidth - size.width).coerceAtLeast(0)
            val maxY = (constraints.maxHeight - size.height).coerceAtLeast(0)
            AnimatedVisibility(
                visible = state.isExpanded,
                modifier = Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset {
                    IntOffset(offset.x.roundToInt().coerceIn(0, maxX), offset.y.roundToInt().coerceIn(0, maxY))
                },
                enter = fadeIn() + slideInHorizontally { -it / 3 },
                exit = fadeOut() + slideOutHorizontally { -it / 3 }
            ) {
                InGameMenu(state, callbacks, Modifier.onSizeChanged { size = it }) { delta ->
                    offset = Offset(
                        (offset.x + delta.x).coerceIn(0f, maxX.toFloat()),
                        (offset.y + delta.y).coerceIn(0f, maxY.toFloat())
                    )
                }
            }
        }
    }
    if (state.isLayoutPickerVisible) {
        LayoutPickerDialog(state.availablePacks, state.activePackId, onSelect = {
            callbacks.onSwitchPack(it)
            state.isLayoutPickerVisible = false
        }, onDismiss = { state.isLayoutPickerVisible = false })
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun InGameMenu(
    state: FloatingMenuState,
    callbacks: FloatingMenuCallbacks,
    modifier: Modifier,
    onDrag: (Offset) -> Unit
) {
    val drag by rememberUpdatedState(onDrag)
    Surface(
        modifier.width(320.dp).heightIn(max = 580.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 4.dp
    ) {
        Column(Modifier.padding(start = 10.dp, top = 10.dp, end = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).heightIn(min = 48.dp).pointerInput(Unit) {
                        detectDragGestures { change, delta ->
                            change.consume()
                            drag(delta)
                        }
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.DragIndicator, Strings.editor.drag)
                    Text(Strings.editor.gameMenu, style = MaterialTheme.typography.titleMedium)
                }
                FilledTonalIconButton(onClick = state::closeMenu) {
                    Icon(Icons.Default.Close, Strings.editor.collapseMenu)
                }
            }
            val density = LocalDensity.current
            var halfButtonHeight by remember { mutableStateOf(24.dp) }
            Box(Modifier.weight(1f, fill = false)) {
                // 列表从按钮中线开始，顶部和底部间距随内容滚动。
                Column(
                    Modifier.padding(top = halfButtonHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(top = halfButtonHeight + 6.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
                ) {
                    InGameMenuItems(state, callbacks)
                }
                Button(
                    onClick = callbacks::onEnterEditMode,
                    modifier = Modifier.fillMaxWidth()
                        .onSizeChanged { halfButtonHeight = with(density) { it.height.toDp() / 2 } }
                ) {
                    Icon(Icons.Default.Edit, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(Strings.editor.enterEditMode)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun InGameMenuItems(state: FloatingMenuState, callbacks: FloatingMenuCallbacks) {
    val colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright)
    val canSwitch = state.availablePacks.size > 1
    val controlsVisible = state.controlsVisible()
    val fpsEnabled by remember { AppConfig.flowOf(AppSettings::fpsDisplayEnabled) }
        .collectAsStateWithLifecycle(AppConfig.c.fpsDisplayEnabled)
    val touchEnabled by remember { AppConfig.flowOf(AppSettings::touchEventEnabled) }
        .collectAsStateWithLifecycle(AppConfig.c.touchEventEnabled)
    val debugEnabled by ConsoleManager.debugLogVisible.collectAsStateWithLifecycle()
    SegmentedListItem(
        onClick = callbacks::onToggleControls,
        colors = colors,
        shapes = ListItemDefaults.segmentedShapes(0, if (canSwitch) 2 else 1),
        leadingContent = { Icon(if (controlsVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) }
    ) { Text(if (controlsVisible) Strings.editor.hideControls else Strings.editor.showControls) }
    if (canSwitch) {
        val name = state.availablePacks.find { it.first == state.activePackId }?.second ?: Strings.editor.notSelected
        SegmentedListItem(
            onClick = { state.isLayoutPickerVisible = true },
            colors = colors,
            shapes = ListItemDefaults.segmentedShapes(1, 2),
            leadingContent = { Icon(Icons.Default.SwapHoriz, null) },
            supportingContent = { Text(Strings.editor.currentLayout(name), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        ) { Text(Strings.editor.layoutSwitch) }
    }
    Spacer(Modifier.height(4.dp))
    MenuSwitchItem(0, Icons.Default.Speed, Strings.editor.fpsDisplay, fpsEnabled, callbacks::onFpsDisplayChanged)
    MenuSwitchItem(1, Icons.Default.TouchApp, Strings.editor.touchControls, touchEnabled, callbacks::onTouchEventChanged)
    MenuSwitchItem(2, Icons.Default.BugReport, Strings.editor.debugLog, debugEnabled) { callbacks.onToggleDebugLog() }
    Spacer(Modifier.height(4.dp))
    SegmentedListItem(
        onClick = {
            state.isFloatingBallVisible = false
            state.closeMenu()
        },
        shapes = ListItemDefaults.segmentedShapes(0, 2),
        colors = colors,
        leadingContent = { Icon(Icons.Default.VisibilityOff, null) },
        supportingContent = { Text(Strings.editor.backToShow) }
    ) { Text(Strings.editor.hideFloatingBall) }
    SegmentedListItem(
        onClick = callbacks::onExitGame,
        shapes = ListItemDefaults.segmentedShapes(1, 2),
        colors = colors,
        leadingContent = { Icon(Icons.AutoMirrored.Filled.ExitToApp, null, tint = MaterialTheme.colorScheme.error) }
    ) { Text(Strings.editor.exitGame, color = MaterialTheme.colorScheme.error) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MenuSwitchItem(index: Int, icon: ImageVector, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SegmentedListItem(
        checked = checked,
        onCheckedChange = onChange,
        shapes = ListItemDefaults.segmentedShapes(index, 3),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = { Icon(icon, null) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) }
    ) { Text(label) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LayoutPickerDialog(
    availablePacks: List<Pair<String, String>>,
    activePackId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.editor.layoutSwitch) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                itemsIndexed(availablePacks, key = { _, pack -> pack.first }) { index, (id, name) ->
                    SegmentedListItem(
                        selected = id == activePackId,
                        onClick = { onSelect(id) },
                        shapes = ListItemDefaults.segmentedShapes(index, availablePacks.size),
                        leadingContent = { RadioButton(selected = id == activePackId, onClick = null) }
                    ) { Text(name) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(Strings.close) } }
    )
}
