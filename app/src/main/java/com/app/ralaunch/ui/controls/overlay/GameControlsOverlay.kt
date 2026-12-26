package com.app.ralaunch.ui.controls.overlay

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.app.ralaunch.utils.logging.ConsoleManager
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.models.ControlLayout
import com.app.ralaunch.utils.controls.ControlPackManager
import com.app.ralaunch.utils.controls.textures.TextureConfig
import com.app.ralaunch.utils.controls.textures.TextureLoader
import com.app.ralaunch.ui.controls.views.ControlLayout as ControlLayoutView
import com.app.ralaunch.ui.controls.editor.*
import com.app.ralaunch.config.AppConfig
import kotlinx.coroutines.flow.SharedFlow

/**
 * 游戏内控制 Overlay
 * 整合悬浮菜单、控件编辑、属性面板
 */
@Composable
fun GameControlsOverlay(
    controlLayoutView: ControlLayoutView,
    toggleFloatingBallEvent: SharedFlow<Unit>,
    onExitGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 菜单状态
    val menuState = remember { FloatingMenuState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    // 调试日志状态
    val debugLogVisible by ConsoleManager.debugLogVisible.collectAsState()
    
    // 初始化菜单状态 & 启动日志收集
    LaunchedEffect(Unit) {
        menuState.isControlsVisible = controlLayoutView.isControlsVisible
        menuState.isFpsDisplayEnabled = AppConfig.c.fpsDisplayEnabled
        menuState.isTouchEventEnabled = AppConfig.c.touchEventEnabled
        ConsoleManager.start()
        
        // 初始化布局切换状态（优先使用快速切换列表，如果为空则显示全部）
        val quickSwitchPacks = ControlPackManager.quickSwitchPacks
        val packsToShow = quickSwitchPacks.ifEmpty { ControlPackManager.currentPacks }
        menuState.availablePacks = packsToShow.map { it.id to it.name }
        menuState.activePackId = ControlPackManager.selectedPackId
    }
    
    // 同步调试日志状态到菜单
    LaunchedEffect(debugLogVisible) {
        menuState.isDebugLogEnabled = debugLogVisible
    }
    
    var selectedControl by remember { mutableStateOf<ControlData?>(null) }
    var showEditorSettings by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(toggleFloatingBallEvent) {
        toggleFloatingBallEvent.collect {
            when {
                selectedControl != null -> selectedControl = null
                menuState.isPaletteVisible -> menuState.isPaletteVisible = false
                menuState.isExpanded -> menuState.closeMenu()
                menuState.isInEditMode -> menuState.isExpanded = true
                else -> menuState.isFloatingBallVisible = !menuState.isFloatingBallVisible
            }
        }
    }

    // 是否有未保存的更改
    var hasUnsavedChanges by remember { mutableStateOf(false) }
    
    // 对话框状态
    var showKeySelector by remember { mutableStateOf<ControlData.Button?>(null) }
    var showJoystickKeyMapping by remember { mutableStateOf<ControlData.Joystick?>(null) }
    var showTextureSelector by remember { mutableStateOf<Pair<ControlData, String>?>(null) }
    var showPolygonEditor by remember { mutableStateOf<ControlData.Button?>(null) }
    
    // 图片选择器
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { selectedUri ->
            // 处理选择的图片
            showTextureSelector?.let { (control, textureType) ->
                handleImagePicked(
                    context = context,
                    uri = selectedUri,
                    control = control,
                    textureType = textureType,
                    controlLayoutView = controlLayoutView,
                    onControlUpdated = { updated ->
                        selectedControl = updated
                        hasUnsavedChanges = true
                    }
                )
                showTextureSelector = null
            }
        }
    }
    
    fun finishEditing() {
        showExitDialog = false
        selectedControl = null
        menuState.closeMenu()
        menuState.isGhostMode = false
        menuState.isInEditMode = false
        controlLayoutView.isModifiable = false
        controlLayoutView.isControlsVisible = menuState.isControlsVisible
        if (hasUnsavedChanges) controlLayoutView.loadLayoutFromPackManager()
        hasUnsavedChanges = false
    }

    fun saveLayout(exit: Boolean) {
        val layout = controlLayoutView.currentLayout ?: return
        val packId = ControlPackManager.selectedPackId ?: return
        if (saving) return
        saving = true
        scope.launch {
            try {
                ControlPackManager.save(packId, layout)
                hasUnsavedChanges = false
                if (exit) finishEditing() else menuState.closeMenu()
            } catch (_: java.io.IOException) {
                Toast.makeText(context, Strings.operationFailed, Toast.LENGTH_SHORT).show()
            } finally {
                saving = false
            }
        }
    }

    val callbacks = remember(controlLayoutView, context) {
        object : FloatingMenuCallbacks {
            override fun onAddControl(type: String) {
                val layout = controlLayoutView.currentLayout ?: return
                val control = createControl(type, layout.controls.size + 1) ?: return
                layout.controls.add(control)
                controlLayoutView.loadLayout(layout)
                hasUnsavedChanges = true
                selectedControl = control
            }

            override fun onOpenSettings() { showEditorSettings = true }
            override fun onSave() = saveLayout(exit = false)

            override fun onEnterEditMode() {
                if (controlLayoutView.currentLayout == null) {
                    Toast.makeText(context, Strings.layouts.emptyTitle, Toast.LENGTH_SHORT).show()
                    return
                }
                menuState.isControlsVisible = controlLayoutView.isControlsVisible
                controlLayoutView.isControlsVisible = true
                controlLayoutView.isModifiable = true
                menuState.isInEditMode = true
            }

            override fun onExitEditMode() {
                if (hasUnsavedChanges) showExitDialog = true else finishEditing()
            }

            override fun onToggleControls() {
                controlLayoutView.toggleControlsVisible()
                menuState.isControlsVisible = controlLayoutView.isControlsVisible
            }

            override fun onFpsDisplayChanged(enabled: Boolean) {
                menuState.isFpsDisplayEnabled = enabled
                AppConfig.s.fpsDisplayEnabled = enabled
            }

            override fun onTouchEventChanged(enabled: Boolean) {
                menuState.isTouchEventEnabled = enabled
                AppConfig.s.touchEventEnabled = enabled
            }

            override fun onExitGame() {
                onExitGame()
            }
            
            // 调试日志回调
            override fun onToggleDebugLog() {
                ConsoleManager.toggleDebugLog()
            }
            
            // ========== 布局切换回调 ==========
            
            override fun onSwitchPack(packId: String) {
                scope.launch {
                    // 切换控件包
                    ControlPackManager.select(packId)
                    controlLayoutView.loadLayoutFromPackManager()

                    // 更新菜单状态
                    menuState.activePackId = packId

                    hasUnsavedChanges = false
                    selectedControl = null
                }
            }
        }
    }
    
    // 设置控件编辑监听
    LaunchedEffect(controlLayoutView) {
        controlLayoutView.setEditControlListener { data ->
            if (menuState.isInEditMode) {
                selectedControl = data
            }
        }
        controlLayoutView.setOnControlChangedListener(object : ControlLayoutView.OnControlChangedListener {
            override fun onControlChanged() {
                hasUnsavedChanges = true
            }
            override fun onControlDragging(isDragging: Boolean) {
                menuState.isDragging = isDragging
            }
            override fun onControlInUse(inUse: Boolean) {
                // 控件正在被使用时，悬浮菜单进入幽灵模式
                menuState.isControlInUse = inUse
            }
        })
    }

    Box(modifier.fillMaxSize()) {
        // 点击空白区域关闭菜单和属性面板
        if (menuState.isExpanded || (menuState.isInEditMode && selectedControl != null)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        menuState.closeMenu()
                        selectedControl = null
                    }
            )
        }
        
        if (menuState.isGridVisible && menuState.isInEditMode) EditorGrid()

        val copySuffix = Strings.editor.copySuffix
        val isPropertyPanelVisible = menuState.isInEditMode && selectedControl != null
        FloatingControlMenu(menuState, callbacks, isPropertyPanelVisible)
        BoxWithConstraints(
            Modifier.fillMaxSize().displayCutoutPadding().padding(12.dp)
                .graphicsLayer { alpha = if (menuState.isGhostMode) 0.35f else 1f }
        ) {
            PropertyPanel(
                control = selectedControl.takeIf { isPropertyPanelVisible },
                onUpdate = { updatedControl ->
                    // 更新控件数据 - 使用 id 作为标识
                    val layout = controlLayoutView.currentLayout ?: return@PropertyPanel
                    if (updateControlInLayout(layout, updatedControl)) {
                        controlLayoutView.loadLayout(layout)
                        hasUnsavedChanges = true
                    }
                    selectedControl = updatedControl
                },
                onClose = { selectedControl = null },
                onOpenKeySelector = { button -> showKeySelector = button },
                onOpenJoystickKeyMapping = { joystick -> showJoystickKeyMapping = joystick },
                onOpenTextureSelector = { control, type -> showTextureSelector = control to type },
                onOpenPolygonEditor = { button -> showPolygonEditor = button },
                onDuplicate = {
                    val layout = controlLayoutView.currentLayout ?: return@PropertyPanel
                    val controlToDuplicate = selectedControl ?: return@PropertyPanel
                    val duplicated = controlToDuplicate.deepCopy().apply {
                        id = java.util.UUID.randomUUID().toString()
                        name = "${controlToDuplicate.name}_$copySuffix"
                        x = (x + 0.05f).coerceAtMost(0.95f)
                        y = (y + 0.05f).coerceAtMost(0.95f)
                    }
                    layout.controls.add(duplicated)
                    controlLayoutView.loadLayout(layout)
                    hasUnsavedChanges = true
                    selectedControl = duplicated
                },
                onDelete = {
                    val layout = controlLayoutView.currentLayout ?: return@PropertyPanel
                    val controlToDelete = selectedControl ?: return@PropertyPanel
                    layout.controls.removeAll { it.id == controlToDelete.id }
                    controlLayoutView.loadLayout(layout)
                    hasUnsavedChanges = true
                    selectedControl = null
                }
            )
        }
        DebugLogOverlay(visible = debugLogVisible)
    }

    // ========== 对话框 ==========
    
    if (showEditorSettings) {
        EditorSettingsDialog(
            isGridVisible = menuState.isGridVisible,
            onToggleGrid = { menuState.isGridVisible = it },
            onDismiss = { showEditorSettings = false }
        )
    }
    if (showExitDialog && !saving) {
        ExitConfirmDialog(
            onSaveAndExit = { saveLayout(exit = true) },
            onExitWithoutSaving = ::finishEditing,
            onDismiss = { showExitDialog = false }
        )
    }
    if (saving) {
        androidx.compose.ui.window.Dialog(onDismissRequest = {}) { CircularProgressIndicator() }
    }

    // 按键绑定选择器对话框
    showKeySelector?.let { button ->
        KeyBindingDialog(
            initialGamepadMode = button.keycode.type == ControlData.KeyType.GAMEPAD,
            onKeySelected = { keyCode, _ ->
                val updated = button.deepCopy() as ControlData.Button
                updated.keycode = keyCode
                // 更新到布局 - 使用 id 作为标识
                val layout = controlLayoutView.currentLayout ?: return@KeyBindingDialog
                if (updateControlInLayout(layout, updated)) {
                    controlLayoutView.loadLayout(layout)
                    hasUnsavedChanges = true
                }
                if (selectedControl?.id == button.id) {
                    selectedControl = updated
                }
                showKeySelector = null
            },
            onDismiss = { showKeySelector = null }
        )
    }

    // 摇杆键位映射
    showJoystickKeyMapping?.let { joystick ->
        JoystickKeyMappingDialog(
            currentKeys = joystick.joystickKeys,
            onUpdateKeys = { keys ->
                val updated = joystick.deepCopy() as ControlData.Joystick
                updated.joystickKeys = keys
                // 更新到布局 - 使用 id 作为标识
                val layout = controlLayoutView.currentLayout ?: return@JoystickKeyMappingDialog
                if (updateControlInLayout(layout, updated)) {
                    controlLayoutView.loadLayout(layout)
                    hasUnsavedChanges = true
                }
                if (selectedControl?.id == joystick.id) {
                    selectedControl = updated
                }
                showJoystickKeyMapping = null
            },
            onDismiss = { showJoystickKeyMapping = null }
        )
    }
    
    // 纹理选择对话框
    showTextureSelector?.let { (control, textureType) ->
        TextureSelectorDialog(
            control = control,
            textureType = textureType,
            packId = controlLayoutView.currentLayout?.id,
            onUpdateButtonTexture = { btn, type, path, enabled -> 
                val updated = btn.deepCopy() as ControlData.Button
                val newConfig = TextureConfig(path = path, enabled = enabled)
                updated.texture = when (type) {
                    "normal" -> updated.texture.copy(normal = newConfig)
                    "pressed" -> updated.texture.copy(pressed = newConfig)
                    "toggled" -> updated.texture.copy(toggled = newConfig)
                    else -> updated.texture
                }
                // 清除纹理缓存
                if (path.isNotEmpty()) {
                    val assetsDir = ControlPackManager.assetsDirectory(controlLayoutView.currentLayout?.id ?: "")
                    assetsDir?.let {
                        val textureLoader = TextureLoader.getInstance(context)
                        textureLoader.evictFromCache(it.resolve(path).toString())
                    }
                }
                // 更新到布局
                val layout = controlLayoutView.currentLayout ?: return@TextureSelectorDialog
                if (updateControlInLayout(layout, updated)) {
                    controlLayoutView.loadLayout(layout)
                    controlLayoutView.invalidate()
                    hasUnsavedChanges = true
                }
                if (selectedControl?.id == btn.id) {
                    selectedControl = updated
                }
                showTextureSelector = null
            },
            onUpdateJoystickTexture = { js, type, path, enabled -> 
                val updated = js.deepCopy() as ControlData.Joystick
                val newConfig = TextureConfig(path = path, enabled = enabled)
                updated.texture = when (type) {
                    "background" -> updated.texture.copy(background = newConfig)
                    "knob" -> updated.texture.copy(knob = newConfig)
                    "backgroundPressed" -> updated.texture.copy(backgroundPressed = newConfig)
                    "knobPressed" -> updated.texture.copy(knobPressed = newConfig)
                    else -> updated.texture
                }
                // 清除纹理缓存
                if (path.isNotEmpty()) {
                    val assetsDir = ControlPackManager.assetsDirectory(controlLayoutView.currentLayout?.id ?: "")
                    assetsDir?.let {
                        val textureLoader = TextureLoader.getInstance(context)
                        textureLoader.evictFromCache(it.resolve(path).toString())
                    }
                }
                // 更新到布局
                val layout = controlLayoutView.currentLayout ?: return@TextureSelectorDialog
                if (updateControlInLayout(layout, updated)) {
                    controlLayoutView.loadLayout(layout)
                    controlLayoutView.invalidate()
                    hasUnsavedChanges = true
                }
                if (selectedControl?.id == js.id) {
                    selectedControl = updated
                }
                showTextureSelector = null
            },
            onPickImage = { imagePickerLauncher.launch("image/*") },
            onDismiss = { showTextureSelector = null }
        )
    }
    
    // 多边形编辑器对话框
    showPolygonEditor?.let { button ->
        PolygonEditorDialog(
            currentPoints = button.polygonPoints,
            onConfirm = { points ->
                val updated = button.deepCopy() as ControlData.Button
                updated.polygonPoints = points
                // 更新到布局
                val layout = controlLayoutView.currentLayout ?: return@PolygonEditorDialog
                if (updateControlInLayout(layout, updated)) {
                    controlLayoutView.loadLayout(layout)
                    hasUnsavedChanges = true
                }
                if (selectedControl?.id == button.id) {
                    selectedControl = updated
                }
                showPolygonEditor = null
            },
            onDismiss = { showPolygonEditor = null }
        )
    }
}

private fun updateControlInLayout(layout: ControlLayout, updatedControl: ControlData): Boolean {
    val index = layout.controls.indexOfFirst { it.id == updatedControl.id }
    if (index < 0) return false
    layout.controls[index] = updatedControl
    return true
}
