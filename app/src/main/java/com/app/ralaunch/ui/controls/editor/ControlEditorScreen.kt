package com.app.ralaunch.ui.controls.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.ui.controls.layouts.ControlCanvasColor
import com.app.ralaunch.models.ControlLayout
import com.app.ralaunch.ui.controls.views.ControlLayout as ControlLayoutView
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.ui.controls.views.mouseRangeRadius
import com.app.ralaunch.utils.controls.bridges.DummyInputBridge

internal val LocalMouseRangeInteraction = staticCompositionLocalOf { MutableInteractionSource() }

@Composable
fun ControlEditorScreen(
    state: ControlEditorState,
    layout: ControlLayout?,
    selectedControl: ControlData?,
    isPropertyPanelVisible: Boolean,
    isPaletteVisible: Boolean,
    onExit: () -> Unit
) {
    val isGhostMode by state.isGhostMode.collectAsState()
    val isMenuExpanded by state.isMenuExpanded.collectAsState()
    val showExitDialog by state.showExitDialog.collectAsState()
    val showJoystickKeyMapping by state.showJoystickKeyMapping.collectAsState()
    val showEditorSettings by state.showEditorSettings.collectAsState()
    val showPolygonEditor by state.showPolygonEditor.collectAsState()
    val isGridVisible by state.isGridVisible.collectAsState()
    
    var dragging by remember { mutableStateOf(false) }
    val chromeAlpha by animateFloatAsState(
        if (dragging || isGhostMode) 0.35f else 1f,
        label = "editorChromeAlpha"
    )
    fun exitEditor() {
        if (state.requestExit()) onExit()
    }
    BackHandler {
        when {
            isPropertyPanelVisible -> state.selectControl(null)
            isPaletteVisible -> state.togglePalette(false)
            isMenuExpanded -> state.toggleMenu(false)
            else -> exitEditor()
        }
    }

    Box(Modifier.fillMaxSize().background(ControlCanvasColor)) {
        // Layer 0: 游戏预览层 (AndroidView)
        AndroidView(
            factory = { context ->
                ControlLayoutView(context).apply {
                    inputBridge = DummyInputBridge()
                    isModifiable = true
                    setEditControlListener { data ->
                        state.selectControl(data)
                    }
                    setOnControlChangedListener(object : ControlLayoutView.OnControlChangedListener {
                        override fun onControlChanged() = Unit
                        override fun onControlDragging(isDragging: Boolean) {
                            dragging = isDragging
                        }
                    })
                }
            },
            update = { view ->
                if (view.currentLayout != layout) {
                    view.loadLayout(layout)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isGridVisible) EditorGrid()

        EditorPanelLayer(selectedControl?.id.takeIf { isPropertyPanelVisible }, chromeAlpha) { canvasSize ->
            // 点击空白区域关闭菜单和属性面板
            if (isMenuExpanded || isPropertyPanelVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) {
                            state.toggleMenu(false)
                            state.selectControl(null)
                        }
                )
            }
            
            EditorMenuButton(
                visible = !isMenuExpanded && !isPropertyPanelVisible,
                onClick = { state.toggleMenu(true) },
                onDragging = { dragging = it }
            )
            EditorTools(
                expanded = isMenuExpanded,
                isPaletteVisible = isPaletteVisible,
                isGhostMode = isGhostMode,
                isGridVisible = isGridVisible,
                onTogglePalette = { state.togglePalette(!isPaletteVisible) },
                onToggleGhostMode = { state.setGhostMode(!isGhostMode) },
                onToggleGrid = { state.toggleGrid(!isGridVisible) },
                onOpenSettings = { state.toggleEditorSettings(true) },
                onSave = {
                    state.saveLayout()
                    state.toggleMenu(false)
                },
                onCloseMenu = { state.toggleMenu(false) },
                onAddControl = state::addNewControl,
                onExit = ::exitEditor
            )

            PropertyPanel(
                canvasSize = canvasSize,
                control = selectedControl.takeIf { isPropertyPanelVisible },
                onUpdate = state::updateControl,
                onClose = { state.selectControl(null) },
                onDuplicate = state::duplicateSelectedControl,
                onDelete = state::deleteSelectedControl,
                onOpenJoystickKeyMapping = state::showJoystickKeyMapping,
                packId = layout?.id,
                onOpenPolygonEditor = state::showPolygonEditor
            )
        }
    }

    // ========== 对话框组 ==========

    if (showExitDialog) {
        ExitConfirmDialog(
            onSaveAndExit = { state.saveAndExit(onExit) },
            onExitWithoutSaving = { state.exitWithoutSaving(onExit) },
            onDismiss = { state.dismissExitDialog() }
        )
    }

    showJoystickKeyMapping?.let { joystick ->
        JoystickKeyMappingDialog(
            currentKeys = joystick.joystickKeys,
            onUpdateKeys = { state.updateJoystickKeys(joystick, it) },
            onDismiss = { state.dismissJoystickKeyMapping() }
        )
    }

    if (showEditorSettings) {
        EditorSettingsDialog(
            isGridVisible = isGridVisible,
            onToggleGrid = { state.toggleGrid(it) },
            onDismiss = { state.toggleEditorSettings(false) }
        )
    }

    showPolygonEditor?.let { button ->
        PolygonEditorDialog(
            currentPoints = button.polygonPoints,
            onConfirm = { points ->
                state.updatePolygonPoints(button, points)
            },
            onDismiss = { state.dismissPolygonEditor() }
        )
    }
}

/** 独立编辑和游戏内编辑共用滑块交互源，预览不受面板边距和幽灵模式透明度影响。 */
@Composable
internal fun EditorPanelLayer(
    controlId: String?,
    panelAlpha: Float,
    content: @Composable BoxWithConstraintsScope.(IntSize) -> Unit
) {
    val interaction = remember(controlId) { MutableInteractionSource() }
    CompositionLocalProvider(LocalMouseRangeInteraction provides interaction) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val canvasSize = IntSize(constraints.maxWidth, constraints.maxHeight)
            BoxWithConstraints(
                Modifier.fillMaxSize().displayCutoutPadding().padding(12.dp)
                    .graphicsLayer { alpha = panelAlpha }
            ) { content(canvasSize) }
        }
    }
    if (controlId != null) key(controlId) { MouseRangePreview(interaction) }
}

// 覆盖整个游戏画布，不受属性面板位置或安全区边距影响，也不拦截触摸。
@Composable
private fun MouseRangePreview(interaction: MutableInteractionSource) {
    val dragging by interaction.collectIsDraggedAsState()
    if (!dragging) return
    val settings by AppConfig.state.collectAsState()
    if (!settings.mouseRangeEnabled) return
    Canvas(Modifier.fillMaxSize()) {
        val radius = mouseRangeRadius(size.minDimension, settings.mouseRangeRadius)
        drawCircle(Color.Red.copy(alpha = 0.2f), radius)
        drawCircle(Color.Red.copy(alpha = 0.8f), radius, style = Stroke(2.dp.toPx()))
    }
}

// 跟随原生控件的像素吸附间距绘制；纯绘制层不参与游戏触摸分发。
@Composable
internal fun EditorGrid() {
    Canvas(Modifier.fillMaxSize()) {
        val grid = Color(0x33FFFFFF)
        val axis = Color(0x55FFFFFF)
        val width = size.width.toInt()
        val height = size.height.toInt()
        for (x in ControlLayoutView.gridLines(width)) {
            val isCenter = x == width / 2
            drawLine(
                if (isCenter) axis else grid, Offset(x.toFloat(), 0f), Offset(x.toFloat(), size.height),
                if (isCenter) 2f else 0f
            )
        }
        for (y in ControlLayoutView.gridLines(height)) {
            val isCenter = y == height / 2
            drawLine(
                if (isCenter) axis else grid, Offset(0f, y.toFloat()), Offset(size.width, y.toFloat()),
                if (isCenter) 2f else 0f
            )
        }
    }
}
