package com.app.ralaunch.ui.screen

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.Switch
import com.app.ralaunch.ui.controls.editor.ControlEditorActivity
import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.ui.controls.layouts.ControlLayoutState
import com.app.ralaunch.ui.controls.layouts.CreateLayoutDialog
import com.app.ralaunch.ui.controls.layouts.LocalLayoutPreviewDialog
import com.app.ralaunch.ui.controls.layouts.RenameLayoutDialog
import com.app.ralaunch.ui.controls.layouts.exportPackToZip
import com.app.ralaunch.ui.controls.layouts.importPackFromUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

/**
 * 控制布局管理 Screen - 纯 Composable 版本
 * 
 * 从 ControlLayoutComposeFragment 提取，去除 Fragment 依赖
 */
@Composable
fun ControlsScreen(
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val state = remember { ControlLayoutState() }
    val uiState by state.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var exportingPackId by remember { mutableStateOf<String?>(null) }

    // Activity Result Launchers
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let { exportUri ->
            exportingPackId?.let { packId ->
                scope.launch {
                    exportPackToZip(context, exportUri, packId)
                    state.loadLayouts()
                }
            }
        }
        exportingPackId = null
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            scope.launch {
                importPackFromUri(context, it) { state.loadLayouts() }
            }
        }
    }

    // UI
    ControlLayoutScreen(
        layouts = uiState.layouts,
        selectedPackId = uiState.selectedPackId,
        quickSwitchIds = uiState.quickSwitchIds,
        selectedLayout = uiState.selectedLayout,
        showCreateDialog = uiState.showCreateDialog,
        showDeleteDialog = uiState.deleteDialogPack,
        showRenameDialog = uiState.renameDialogPack,
        showMoreMenu = uiState.moreMenuPack,
        onBack = onBack,
        onLayoutSelect = state::selectLayout,
        onCreateClick = state::showCreateDialog,
        onCreateConfirm = { name ->
            scope.launch {
                state.createNewLayout(name)
                    .onSuccess { newPack ->
                        ControlEditorActivity.start(context, newPack.id)
                    }
                    .onFailure { error ->
                        Toast.makeText(context, error.message ?: Strings.operationFailed, Toast.LENGTH_SHORT).show()
                    }
            }
        },
        onCreateDismiss = state::dismissCreateDialog,
        onLayoutClick = { pack -> ControlEditorActivity.start(context, pack.id) },
        onSetDefault = {
            scope.launch {
                state.setDefaultLayout(it)
                Toast.makeText(context, Strings.layouts.setAsDefault, Toast.LENGTH_SHORT).show()
            }
        },
        onToggleQuickSwitch = { packId, enabled ->
            scope.launch { state.toggleQuickSwitch(packId, enabled) }
        },
        onShowMoreMenu = state::showMoreMenu,
        onDismissMoreMenu = state::dismissMoreMenu,
        onRenameClick = state::showRenameDialog,
        onRenameConfirm = { pack, name ->
            scope.launch {
                state.renameLayout(pack, name)
                    .onFailure { error ->
                        Toast.makeText(context, error.message ?: Strings.operationFailed, Toast.LENGTH_SHORT).show()
                    }
            }
        },
        onRenameDismiss = state::dismissRenameDialog,
        onDeleteClick = state::showDeleteDialog,
        onDeleteConfirm = {
            scope.launch {
                if (state.deleteLayout(it)) {
                    Toast.makeText(context, Strings.layouts.deleted, Toast.LENGTH_SHORT).show()
                }
            }
        },
        onDeleteDismiss = state::dismissDeleteDialog,
        onExportClick = { pack ->
            exportingPackId = pack.id
            exportLauncher.launch("${pack.name}.zip")
            state.dismissMoreMenu()
        },
        onImportClick = { importLauncher.launch(arrayOf("application/zip")) },
        onPreviewClick = state::showPreview
    )
    
    // 本地布局预览对话框
    uiState.previewPack?.let { pack ->
        LocalLayoutPreviewDialog(
            pack = pack,
            previewImages = state.getPreviewImages(pack),
            onDismiss = state::dismissPreview,
            onEditClick = { 
                state.dismissPreview()
                ControlEditorActivity.start(context, pack.id)
            }
        )
    }
}

// ==================== UI 组件 ====================

@Composable
private fun ControlLayoutScreen(
    layouts: List<ControlPackInfo>,
    selectedPackId: String?,
    quickSwitchIds: List<String>,
    selectedLayout: ControlPackInfo?,
    showCreateDialog: Boolean,
    showDeleteDialog: ControlPackInfo?,
    showRenameDialog: ControlPackInfo?,
    showMoreMenu: ControlPackInfo?,
    onBack: () -> Unit,
    onLayoutSelect: (ControlPackInfo) -> Unit,
    onCreateClick: () -> Unit,
    onCreateConfirm: (String) -> Unit,
    onCreateDismiss: () -> Unit,
    onLayoutClick: (ControlPackInfo) -> Unit,
    onSetDefault: (ControlPackInfo) -> Unit,
    onToggleQuickSwitch: (String, Boolean) -> Unit,
    onShowMoreMenu: (ControlPackInfo) -> Unit,
    onDismissMoreMenu: () -> Unit,
    onRenameClick: (ControlPackInfo) -> Unit,
    onRenameConfirm: (ControlPackInfo, String) -> Unit,
    onRenameDismiss: () -> Unit,
    onDeleteClick: (ControlPackInfo) -> Unit,
    onDeleteConfirm: (ControlPackInfo) -> Unit,
    onDeleteDismiss: () -> Unit,
    onExportClick: (ControlPackInfo) -> Unit,
    onImportClick: () -> Unit,
    onPreviewClick: (ControlPackInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)
    ) {
        // 双栏布局
        Row(modifier = Modifier.fillMaxSize()) {
            // 左侧：布局列表
            LayoutListPanel(
                layouts = layouts,
                selectedPackId = selectedPackId,
                quickSwitchIds = quickSwitchIds,
                selectedLayout = selectedLayout,
                showMoreMenu = showMoreMenu,
                onLayoutSelect = onLayoutSelect,
                onLayoutClick = onLayoutClick,
                onSetDefault = onSetDefault,
                onShowMoreMenu = onShowMoreMenu,
                onDismissMoreMenu = onDismissMoreMenu,
                onRenameClick = onRenameClick,
                onDeleteClick = onDeleteClick,
                onExportClick = onExportClick,
                onCreateClick = onCreateClick,
                onImportClick = onImportClick,
                modifier = Modifier
                    .width(320.dp)
                    .fillMaxHeight()
            )

            // 分隔线
            VerticalDivider(
                modifier = Modifier.fillMaxHeight(),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // 右侧：布局详情/预览
            LayoutDetailPanel(
                layout = selectedLayout,
                selectedPackId = selectedPackId,
                quickSwitchIds = quickSwitchIds,
                onEditClick = { selectedLayout?.let { onLayoutClick(it) } },
                onSetDefault = { selectedLayout?.let { onSetDefault(it) } },
                onToggleQuickSwitch = { enabled ->
                    selectedLayout?.let { onToggleQuickSwitch(it.id, enabled) }
                },
                onPreviewClick = { selectedLayout?.let { onPreviewClick(it) } },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }

    // 对话框
    if (showCreateDialog) {
        CreateLayoutDialog(onConfirm = onCreateConfirm, onDismiss = onCreateDismiss)
    }

    showRenameDialog?.let { pack ->
        RenameLayoutDialog(
            currentName = pack.name,
            onConfirm = { onRenameConfirm(pack, it) },
            onDismiss = onRenameDismiss
        )
    }

    showDeleteDialog?.let { pack ->
        AlertDialog(
            onDismissRequest = onDeleteDismiss,
            title = { Text(Strings.layouts.deleteLayout) },
            text = { Text(Strings.layouts.deleteIrreversibleConfirm(pack.name)) },
            confirmButton = {
                TextButton(
                    onClick = { onDeleteConfirm(pack) },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) { Text(Strings.delete) }
            },
            dismissButton = {
                TextButton(onClick = onDeleteDismiss) { Text(Strings.cancel) }
            }
        )
    }
}

/**
 * 左侧布局列表面板
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LayoutListPanel(
    layouts: List<ControlPackInfo>,
    selectedPackId: String?,
    quickSwitchIds: List<String>,
    selectedLayout: ControlPackInfo?,
    showMoreMenu: ControlPackInfo?,
    onLayoutSelect: (ControlPackInfo) -> Unit,
    onLayoutClick: (ControlPackInfo) -> Unit,
    onSetDefault: (ControlPackInfo) -> Unit,
    onShowMoreMenu: (ControlPackInfo) -> Unit,
    onDismissMoreMenu: () -> Unit,
    onRenameClick: (ControlPackInfo) -> Unit,
    onDeleteClick: (ControlPackInfo) -> Unit,
    onExportClick: (ControlPackInfo) -> Unit,
    onCreateClick: () -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        if (layouts.isEmpty()) {
            // 空状态
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.TouchApp,
                    null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    Strings.layouts.emptyTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(24.dp))
                FilledTonalButton(onClick = onCreateClick) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(Strings.layouts.newLayoutButton)
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onImportClick) {
                    Icon(Icons.Default.FileOpen, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(Strings.layouts.importLayout)
                }
            }
        } else {
            // 为标准 FAB 和菜单自带的底部边距留出滚动空间。
            val fabClearance = 56.dp + 16.dp
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            LazyColumn(
                modifier = Modifier.selectableGroup(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = 12.dp,
                    end = 12.dp,
                    bottom = 12.dp + fabClearance + navBarBottom
                ),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                itemsIndexed(layouts, key = { _, pack -> pack.id }) { index, pack ->
                    LayoutListItem(
                        shape = ListItemDefaults.segmentedShapes(index, layouts.size).shape,
                        pack = pack,
                        isDefault = pack.id == selectedPackId,
                        isQuickSwitch = pack.id in quickSwitchIds,
                        isSelected = pack.id == selectedLayout?.id,
                        showMoreMenu = showMoreMenu?.id == pack.id,
                        onClick = { onLayoutSelect(pack) },
                        onEditClick = { onLayoutClick(pack) },
                        onSetDefault = { onSetDefault(pack) },
                        onShowMoreMenu = { onShowMoreMenu(pack) },
                        onDismissMoreMenu = onDismissMoreMenu,
                        onRenameClick = { onRenameClick(pack) },
                        onDeleteClick = { onDeleteClick(pack) },
                        onExportClick = { onExportClick(pack) }
                    )
                }
            }

            LayoutFabMenu(
                onCreateClick = onCreateClick,
                onImportClick = onImportClick,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

@Composable
private fun LayoutFabMenu(
    onCreateClick: () -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    BackHandler(enabled = expanded) { expanded = false }

    Box(modifier = modifier, contentAlignment = Alignment.BottomEnd) {
        if (expanded) {
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                detectTapGestures { expanded = false }
            })
        }
        FloatingActionButtonMenu(
            expanded = expanded,
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
            button = {
                ToggleFloatingActionButton(
                    checked = expanded,
                    onCheckedChange = { expanded = it }
                ) {
                    val icon by remember {
                        derivedStateOf { if (checkedProgress > 0.5f) Icons.Default.Close else Icons.Default.Add }
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = if (expanded) Strings.layouts.hideQuickActions else Strings.layouts.showQuickActions,
                        modifier = Modifier.animateIcon({ checkedProgress })
                    )
                }
            }
        ) {
            FloatingActionButtonMenuItem(
                onClick = {
                    expanded = false
                    onImportClick()
                },
                text = { Text(Strings.layouts.importLayout) },
                icon = { Icon(Icons.Default.FileOpen, contentDescription = null) }
            )
            FloatingActionButtonMenuItem(
                onClick = {
                    expanded = false
                    onCreateClick()
                },
                text = { Text(Strings.layouts.newLayoutButton) },
                icon = { Icon(Icons.Default.Add, contentDescription = null) }
            )
        }
    }
}

/**
 * 布局列表项
 */
@Composable
private fun LayoutListItem(
    shape: Shape,
    pack: ControlPackInfo,
    isDefault: Boolean,
    isQuickSwitch: Boolean,
    isSelected: Boolean,
    showMoreMenu: Boolean,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
    onSetDefault: () -> Unit,
    onShowMoreMenu: () -> Unit,
    onDismissMoreMenu: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onExportClick: () -> Unit
) {
    Surface(
        selected = isSelected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 图标
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                },
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.TouchApp,
                        null,
                        modifier = Modifier.size(20.dp),
                        tint = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = pack.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isDefault) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = Strings.layouts.defaultTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (isQuickSwitch) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.tertiary
                        ) {
                            Text(
                                text = Strings.layouts.quickSwitchTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = pack.author.ifBlank { Strings.controlPack.customLayout },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 更多菜单
            Box {
                IconButton(onClick = onShowMoreMenu, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.MoreVert, Strings.layouts.moreActions, modifier = Modifier.size(18.dp))
                }
                DropdownMenuPopup(
                    expanded = showMoreMenu,
                    onDismissRequest = onDismissMoreMenu
                ) {
                    DropdownMenuGroup(
                        shapes = MenuDefaults.groupShape(0, 1),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        DropdownMenuItem(
                            shape = MenuDefaults.leadingItemShape,
                            text = { Text(Strings.layouts.edit) },
                            onClick = {
                                onDismissMoreMenu()
                                onEditClick()
                            },
                            leadingIcon = { Icon(Icons.Default.Edit, null) }
                        )
                        if (!isDefault) {
                            DropdownMenuItem(
                                shape = MenuDefaults.middleItemShape,
                                text = { Text(Strings.layouts.setDefault) },
                                onClick = {
                                    onDismissMoreMenu()
                                    onSetDefault()
                                },
                                leadingIcon = { Icon(Icons.Default.StarOutline, null) }
                            )
                        }
                        DropdownMenuItem(
                            shape = MenuDefaults.middleItemShape,
                            text = { Text(Strings.layouts.renameLayout) },
                            onClick = onRenameClick,
                            leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null) }
                        )
                        DropdownMenuItem(
                            shape = MenuDefaults.middleItemShape,
                            text = { Text(Strings.export) },
                            onClick = onExportClick,
                            leadingIcon = { Icon(Icons.Default.FileUpload, null) }
                        )
                        DropdownMenuItem(
                            shape = MenuDefaults.trailingItemShape,
                            text = { Text(Strings.delete) },
                            onClick = onDeleteClick,
                            leadingIcon = { Icon(Icons.Default.Delete, null) },
                            colors = MenuDefaults.itemColors(
                                textColor = MaterialTheme.colorScheme.error,
                                leadingIconColor = MaterialTheme.colorScheme.error
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * 右侧布局详情面板
 */
@Composable
private fun LayoutDetailPanel(
    layout: ControlPackInfo?,
    selectedPackId: String?,
    quickSwitchIds: List<String>,
    onEditClick: () -> Unit,
    onSetDefault: () -> Unit,
    onToggleQuickSwitch: (Boolean) -> Unit,
    onPreviewClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = layout,
        modifier = modifier.padding(horizontal = 16.dp),
        contentKey = { it?.id },
        transitionSpec = {
            fadeIn(animationSpec = tween(durationMillis = 200))
                .togetherWith(fadeOut(animationSpec = tween(durationMillis = 160)))
        },
        label = "control_layout_detail_transition"
    ) { currentLayout ->
        if (currentLayout == null) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
            ) {
                LayoutEmblem()
                Text(
                    text = Strings.layouts.selectOne,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize().padding(bottom = 16.dp)) {
                val density = LocalDensity.current
                var halfActionHeight by remember { mutableStateOf(LayoutActionMinHeight / 2) }
                // 视口延伸到按钮中线，滚到底时最后一项仍能完全露出。
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = halfActionHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 16.dp, bottom = halfActionHeight + 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LayoutSummary(currentLayout)
                    LayoutOptions(
                        isDefault = currentLayout.id == selectedPackId,
                        isQuickSwitch = currentLayout.id in quickSwitchIds,
                        onSetDefault = onSetDefault,
                        onToggleQuickSwitch = onToggleQuickSwitch
                    )
                }
                LayoutActions(
                    onPreviewClick = onPreviewClick,
                    onEditClick = onEditClick,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .onSizeChanged { size ->
                            halfActionHeight = with(density) { size.height.toDp() / 2 }
                        }
                )
            }
        }
    }
}

@Composable
private fun LayoutEmblem() {
    Surface(
        modifier = Modifier.size(56.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primary
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun LayoutSummary(layout: ControlPackInfo) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LayoutEmblem()
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = layout.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = layout.author.ifBlank { Strings.controlPack.customLayout },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            if (layout.description.isNotBlank()) {
                Text(layout.description, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LayoutOptions(
    isDefault: Boolean,
    isQuickSwitch: Boolean,
    onSetDefault: () -> Unit,
    onToggleQuickSwitch: (Boolean) -> Unit
) {
    val colors = ListItemDefaults.segmentedColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        val firstShapes = ListItemDefaults.segmentedShapes(0, 2)
        if (isDefault) {
            SegmentedListItem(
                shapes = firstShapes,
                colors = colors,
                leadingContent = {
                    Icon(Icons.Default.Star, null, tint = MaterialTheme.colorScheme.primary)
                },
                trailingContent = { Icon(Icons.Default.Check, null) }
            ) { Text(Strings.layouts.defaultTag) }
        } else {
            SegmentedListItem(
                onClick = onSetDefault,
                shapes = firstShapes,
                colors = colors,
                leadingContent = { Icon(Icons.Default.StarOutline, null) }
            ) { Text(Strings.layouts.setDefault) }
        }
        SegmentedListItem(
            checked = isQuickSwitch,
            onCheckedChange = onToggleQuickSwitch,
            verticalAlignment = Alignment.CenterVertically,
            shapes = ListItemDefaults.segmentedShapes(1, 2),
            colors = colors,
            leadingContent = { Icon(Icons.Default.SwapHoriz, null) },
            supportingContent = { Text(Strings.layouts.quickSwitchSubtitle) },
            trailingContent = { Switch(checked = isQuickSwitch, onCheckedChange = null) }
        ) { Text(Strings.layouts.quickSwitchTitle) }
    }
}

private val LayoutActionMinHeight = 52.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LayoutActions(
    onPreviewClick: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val showIcons = maxWidth >= 264.dp * LocalDensity.current.fontScale
        val padding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            FilledTonalButton(
                onClick = onPreviewClick,
                modifier = Modifier.weight(1f).heightIn(min = LayoutActionMinHeight),
                shapes = ButtonDefaults.shapes(
                    shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                    pressedShape = ButtonGroupDefaults.connectedLeadingButtonPressShape
                ),
                contentPadding = padding
            ) {
                if (showIcons) {
                    Icon(Icons.Default.Visibility, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                }
                Text(Strings.layouts.preview, textAlign = TextAlign.Center)
            }
            Button(
                onClick = onEditClick,
                modifier = Modifier.weight(1f).heightIn(min = LayoutActionMinHeight),
                shapes = ButtonDefaults.shapes(
                    shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                    pressedShape = ButtonGroupDefaults.connectedTrailingButtonPressShape
                ),
                contentPadding = padding
            ) {
                if (showIcons) {
                    Icon(Icons.Default.Edit, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                }
                Text(Strings.layouts.edit, textAlign = TextAlign.Center)
            }
        }
    }
}
