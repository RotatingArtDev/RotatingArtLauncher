package com.app.ralaunch.ui.controls.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.ui.controls.layouts.ControlCanvasColor
import com.app.ralaunch.models.ControlLayout
import com.app.ralaunch.ui.controls.views.ControlLayout as ControlLayoutView
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color
import com.app.ralaunch.utils.controls.bridges.DummyInputBridge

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
    val showKeySelector by state.showKeySelector.collectAsState()
    val showJoystickKeyMapping by state.showJoystickKeyMapping.collectAsState()
    val showEditorSettings by state.showEditorSettings.collectAsState()
    val showTextureSelector by state.showTextureSelector.collectAsState()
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
                        override fun onControlChanged() {
                            state.saveLayout()
                        }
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

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().displayCutoutPadding().padding(12.dp)
                .graphicsLayer { alpha = chromeAlpha }
        ) {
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
                control = selectedControl.takeIf { isPropertyPanelVisible },
                onUpdate = state::updateControl,
                onClose = { state.selectControl(null) },
                onDuplicate = state::duplicateSelectedControl,
                onDelete = state::deleteSelectedControl,
                onOpenKeySelector = state::showKeySelector,
                onOpenJoystickKeyMapping = state::showJoystickKeyMapping,
                onOpenTextureSelector = state::showTextureSelector,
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

    showKeySelector?.let { button ->
        KeyBindingDialog(
            initialGamepadMode = button.keycode.type == ControlData.KeyType.GAMEPAD,
            onKeySelected = { keyCode, _ -> state.updateButtonKeycode(button, keyCode) },
            onDismiss = { state.dismissKeySelector() }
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

    showTextureSelector?.let { (control, textureType) ->
        TextureSelectorDialog(
            control = control,
            textureType = textureType,
            packId = layout?.id,
            onUpdateButtonTexture = { btn, type, path, enabled -> 
                state.updateButtonTexture(btn, type, path, enabled) 
            },
            onUpdateJoystickTexture = { js, type, path, enabled -> 
                state.updateJoystickTexture(js, type, path, enabled) 
            },
            onPickImage = { state.requestPickImage() },
            onDismiss = { state.dismissTextureSelector() }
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

// 跟随原生控件的像素吸附间距绘制；纯绘制层不参与游戏触摸分发。
@Composable
internal fun EditorGrid() {
    Canvas(Modifier.fillMaxSize()) {
        val grid = Color(0x33FFFFFF)
        val axis = Color(0x55FFFFFF)
        for (x in 0..size.width.toInt() step ControlLayoutView.GRID_SIZE) {
            drawLine(grid, Offset(x.toFloat(), 0f), Offset(x.toFloat(), size.height))
        }
        for (y in 0..size.height.toInt() step ControlLayoutView.GRID_SIZE) {
            drawLine(grid, Offset(0f, y.toFloat()), Offset(size.width, y.toFloat()))
        }
        drawLine(axis, Offset(center.x, 0f), Offset(center.x, size.height), 2f)
        drawLine(axis, Offset(0f, center.y), Offset(size.width, center.y), 2f)
    }
}
