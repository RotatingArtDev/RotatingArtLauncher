package com.app.ralaunch.ui.controls.editor

import kotlinx.coroutines.CoroutineScope
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.models.ControlLayout
import com.app.ralaunch.utils.controls.ControlPackManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 控件编辑器状态持有者
 * 管理编辑器状态、选中控件以及数据持久化
 */
class ControlEditorState(
    private val scope: CoroutineScope,
    private val onSaveFailed: () -> Unit
) {

    // 菜单是否展开 (悬浮球展开状态)
    private val _isMenuExpanded = MutableStateFlow(false)
    val isMenuExpanded: StateFlow<Boolean> = _isMenuExpanded.asStateFlow()

    // 幽灵模式 (高透明度)
    private val _isGhostMode = MutableStateFlow(false)
    val isGhostMode: StateFlow<Boolean> = _isGhostMode.asStateFlow()

    // 当前编辑的布局数据
    private val _layoutState = MutableStateFlow<ControlLayout?>(null)
    val layoutState: StateFlow<ControlLayout?> = _layoutState.asStateFlow()

    // 当前选中的控件数据
    private val _selectedControl = MutableStateFlow<ControlData?>(null)
    val selectedControl: StateFlow<ControlData?> = _selectedControl.asStateFlow()

    // 属性面板是否展开
    private val _isPropertyPanelVisible = MutableStateFlow(false)
    val isPropertyPanelVisible: StateFlow<Boolean> = _isPropertyPanelVisible.asStateFlow()

    // 组件库是否展开
    private val _isPaletteVisible = MutableStateFlow(false)
    val isPaletteVisible: StateFlow<Boolean> = _isPaletteVisible.asStateFlow()

    // 退出确认对话框是否显示
    private val _showExitDialog = MutableStateFlow(false)
    val showExitDialog: StateFlow<Boolean> = _showExitDialog.asStateFlow()

    // 摇杆键位映射对话框是否显示 (及目标控件)
    private val _showJoystickKeyMapping = MutableStateFlow<ControlData.Joystick?>(null)
    val showJoystickKeyMapping: StateFlow<ControlData.Joystick?> = _showJoystickKeyMapping.asStateFlow()

    // 编辑器设置面板是否显示
    private val _showEditorSettings = MutableStateFlow(false)
    val showEditorSettings: StateFlow<Boolean> = _showEditorSettings.asStateFlow()

    // 多边形编辑器对话框
    private val _showPolygonEditor = MutableStateFlow<ControlData.Button?>(null)
    val showPolygonEditor: StateFlow<ControlData.Button?> = _showPolygonEditor.asStateFlow()

    // 网格显示开关（默认关闭）
    private val _isGridVisible = MutableStateFlow(false)
    val isGridVisible: StateFlow<Boolean> = _isGridVisible.asStateFlow()

    private var saving = false

    // 原始布局快照 (用于检测变更)
    private var originalLayoutSnapshot: String? = null

    private var currentPackId: String? = null

    /**
     * 初始化加载布局
     */
    fun loadLayout(packId: String) {
        currentPackId = packId
        scope.launch {
            val layout = ControlPackManager.layout(packId)
            _layoutState.value = layout
            // 保存原始快照用于检测变更
            originalLayoutSnapshot = layout?.toJson()
        }
    }

    /**
     * 获取当前控件列表
     */
    private fun getActiveControls(): MutableList<ControlData>? {
        val layout = _layoutState.value ?: return null
        return layout.controls
    }
    
    /**
     * 更新布局中的控件列表并刷新状态
     */
    private fun updateLayoutWithControls(newControls: MutableList<ControlData>) {
        val layout = _layoutState.value ?: return
        _layoutState.value = layout.copy(controls = newControls).also { updatedLayout ->
            updatedLayout.id = layout.id
        }
    }

    /**
     * 选中控件
     */
    fun selectControl(data: ControlData?) {
        _selectedControl.value = data
        _isPropertyPanelVisible.value = data != null
    }

    /**
     * 更新控件数据
     */
    fun updateControl(updatedData: ControlData) {
        val controls = getActiveControls() ?: return
        val index = controls.indexOfFirst { it.id == updatedData.id }
        if (index >= 0) {
            val newControls = controls.toMutableList()
            newControls[index] = updatedData
            updateLayoutWithControls(newControls)
            _selectedControl.value = updatedData
        }
    }

    /**
     * 切换属性面板显示
     */
    fun togglePropertyPanel(visible: Boolean) {
        _isPropertyPanelVisible.value = visible
    }

    /**
     * 切换组件库显示
     */
    fun togglePalette(visible: Boolean) {
        _isPaletteVisible.value = visible
    }

    /**
     * 切换菜单展开状态
     */
    fun toggleMenu(expanded: Boolean) {
        _isMenuExpanded.value = expanded
        if (!expanded) {
            _isPaletteVisible.value = false
        }
    }

    /**
     * 设置幽灵模式
     */
    fun setGhostMode(active: Boolean) {
        _isGhostMode.value = active
    }

    /**
     * 添加新控件到布局（添加到当前编辑目标）
     */
    fun addNewControl(type: String) {
        val controls = getActiveControls() ?: return
        
        val newControl = createControl(type, controls.size + 1) ?: return
        val newControls = controls.toMutableList()
        newControls.add(newControl)
        updateLayoutWithControls(newControls)
        selectControl(newControl)
    }

    /**
     * 删除当前选中的控件（从当前编辑目标中删除）
     */
    fun deleteSelectedControl() {
        val selected = _selectedControl.value ?: return
        val controls = getActiveControls() ?: return
        
        val newControls = controls.toMutableList()
        newControls.removeAll { it.id == selected.id }
        
        updateLayoutWithControls(newControls)
        selectControl(null)
    }

    /**
     * 复制当前选中的控件（在当前编辑目标中复制）
     */
    fun duplicateSelectedControl() {
        val selected = _selectedControl.value ?: return
        val controls = getActiveControls() ?: return
        
        // 深拷贝控件并生成新的 ID 和名称
        val duplicated = selected.deepCopy().apply {
            id = UUID.randomUUID().toString()
            name = "${selected.name}_${Strings.editor.copySuffix}"
            // 稍微偏移位置，避免完全重叠
            x = (x + 0.05f).coerceAtMost(0.95f)
            y = (y + 0.05f).coerceAtMost(0.95f)
        }
        
        val newControls = controls.toMutableList()
        newControls.add(duplicated)
        updateLayoutWithControls(newControls)
        selectControl(duplicated)
    }

    /**
     * 保存布局
     */
    fun saveLayout(onSaved: () -> Unit = {}) {
        if (saving) return
        val packId = currentPackId ?: return
        val layout = _layoutState.value ?: return
        // 拖动会直接修改控件，后台写入只能使用点击保存时的快照。
        val snapshot = layout.toJson()
        saving = true
        scope.launch {
            try {
                val savedLayout = ControlLayout.json.decodeFromString(ControlLayout.serializer(), snapshot)
                ControlPackManager.save(packId, savedLayout)
                originalLayoutSnapshot = snapshot
            } catch (_: java.io.IOException) {
                onSaveFailed()
                return@launch
            } finally {
                saving = false
            }
            onSaved()
        }
    }

    // ========== 对话框控制方法 ==========

    /**
     * 请求退出 (会检查未保存变更)
     */
    fun requestExit(): Boolean {
        if (saving) return false
        if (_layoutState.value?.toJson() != originalLayoutSnapshot) {
            _showExitDialog.value = true
            return false // 表示需要确认
        }
        return true // 可以直接退出
    }

    /**
     * 关闭退出确认对话框
     */
    fun dismissExitDialog() {
        if (saving) return
        _showExitDialog.value = false
    }

    /**
     * 保存并退出
     */
    fun saveAndExit(onExit: () -> Unit) {
        saveLayout {
            _showExitDialog.value = false
            onExit()
        }
    }

    /**
     * 不保存直接退出
     */
    fun exitWithoutSaving(onExit: () -> Unit) {
        if (saving) return
        _showExitDialog.value = false
        onExit()
    }

    /**
     * 显示摇杆键位映射对话框
     */
    fun showJoystickKeyMapping(joystick: ControlData.Joystick) {
        _showJoystickKeyMapping.value = joystick
    }

    /**
     * 关闭摇杆键位映射对话框
     */
    fun dismissJoystickKeyMapping() {
        _showJoystickKeyMapping.value = null
    }

    /**
     * 更新摇杆键位映射
     */
    fun updateJoystickKeys(joystick: ControlData.Joystick, keys: Array<ControlData.KeyCode>) {
        val updated = joystick.deepCopy() as ControlData.Joystick
        updated.joystickKeys = keys
        updateControl(updated)
        _showJoystickKeyMapping.value = null
    }

    /**
     * 切换编辑器设置面板
     */
    fun toggleEditorSettings(visible: Boolean) {
        _showEditorSettings.value = visible
    }

    /**
     * 切换网格显示
     */
    fun toggleGrid(visible: Boolean) {
        _isGridVisible.value = visible
    }

    /**
     * 显示多边形编辑器
     */
    fun showPolygonEditor(button: ControlData.Button) {
        _showPolygonEditor.value = button
    }

    /**
     * 关闭多边形编辑器
     */
    fun dismissPolygonEditor() {
        _showPolygonEditor.value = null
    }

    /**
     * 更新多边形顶点
     */
    fun updatePolygonPoints(button: ControlData.Button, points: List<ControlData.Button.Point>) {
        val updated = button.deepCopy() as ControlData.Button
        updated.polygonPoints = points
        updateControl(updated)
        _showPolygonEditor.value = null
    }
}

internal fun createControl(type: String, number: Int): ControlData? = when (type) {
    "button" -> ControlData.Button().apply {
        name = "${Strings.editor.defaultButtonName} $number"
        x = 0.5f
        y = 0.5f
        width = 0.1f
        height = 0.1f
    }
    "joystick" -> ControlData.Joystick().apply {
        name = "${Strings.editor.controlTypeJoystick} $number"
        x = 0.2f
        y = 0.7f
        width = 0.25f
        height = 0.25f
    }
    "touchpad" -> ControlData.TouchPad().apply {
        name = "${Strings.editor.defaultTouchpadName} $number"
        x = 0.7f
        y = 0.7f
        width = 0.3f
        height = 0.3f
    }
    "mousewheel" -> ControlData.MouseWheel().apply {
        name = "${Strings.editor.defaultMousewheelName} $number"
        x = 0.9f
        y = 0.5f
        width = 0.08f
        height = 0.15f
    }
    "text" -> ControlData.Text().apply {
        name = "${Strings.editor.defaultTextName} $number"
        displayText = Strings.editor.defaultTextName
        x = 0.5f
        y = 0.3f
        width = 0.15f
        height = 0.05f
    }
    "radialmenu" -> ControlData.RadialMenu().apply {
        name = "${Strings.editor.radialMenuLabel} $number"
        x = 0.5f
        y = 0.5f
        width = 0.12f
        height = 0.12f
    }
    "dpad" -> ControlData.DPad().apply {
        name = "${Strings.editor.dpadLabel} $number"
        x = 0.15f
        y = 0.65f
        width = 0.25f
        height = 0.25f
    }
    else -> null
}
