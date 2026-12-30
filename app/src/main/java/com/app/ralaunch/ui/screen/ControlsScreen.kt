package com.app.ralaunch.ui.screen

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.SearchablePane
import com.app.ralaunch.ui.component.Switch
import com.app.ralaunch.ui.controls.editor.ControlEditorActivity
import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.ui.controls.layouts.ControlLayoutState
import com.app.ralaunch.ui.controls.layouts.LayoutNameDialog
import com.app.ralaunch.utils.controls.ControlPackManager
import com.app.ralaunch.ui.controls.layouts.LocalLayoutPreviewDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
fun ControlsScreen(onControlStore: () -> Unit, onEditLayout: (String) -> Unit) {
    val context = LocalContext.current
    val state = remember { ControlLayoutState() }
    val uiState by state.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var exportingPackId by remember { mutableStateOf<String?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { state.loadLayouts() }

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
        showCreateDialog = uiState.showCreateDialog,
        showDeleteDialog = uiState.deleteDialogPack,
        showMoreMenu = uiState.moreMenuPack,
        onLayoutSelect = state::showPreview,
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
        onSetDefault = { pack -> scope.launch { state.setDefaultLayout(pack) } },
        onShowMoreMenu = state::showMoreMenu,
        onDismissMoreMenu = state::dismissMoreMenu,
        onRename = state::showRenameDialog,
        onEditInfo = { pack -> onEditLayout(pack.id) },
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
            exportLauncher.launch("${pack.id}.zip")
            state.dismissMoreMenu()
        },
        onControlStore = onControlStore,
        onImportClick = { importLauncher.launch(arrayOf("application/zip")) }
    )
    
    uiState.renameDialogPack?.let { pack ->
        LayoutNameDialog(
            title = Strings.layouts.renameLayout,
            initialName = pack.name,
            onConfirm = { name ->
                scope.launch {
                    try {
                        ControlPackManager.rename(pack.id, name)
                        state.dismissRenameDialog()
                        state.loadLayouts()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Toast.makeText(context, e.message ?: Strings.operationFailed, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = state::dismissRenameDialog
        )
    }

    // 本地布局预览对话框
    uiState.previewPack?.let { pack ->
        LocalLayoutPreviewDialog(
            pack = pack,
            previewImages = remember(pack) { state.getPreviewImages(pack) },
            options = {
                LayoutOptions(
                    isDefault = pack.id == uiState.selectedPackId,
                    isQuickSwitch = pack.id in uiState.quickSwitchIds,
                    onSetDefault = { scope.launch { state.setDefaultLayout(pack) } },
                    onToggleQuickSwitch = { enabled -> scope.launch { state.toggleQuickSwitch(pack.id, enabled) } }
                )
            },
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
    showCreateDialog: Boolean,
    showDeleteDialog: ControlPackInfo?,
    showMoreMenu: ControlPackInfo?,
    onLayoutSelect: (ControlPackInfo) -> Unit,
    onCreateClick: () -> Unit,
    onCreateConfirm: (String) -> Unit,
    onCreateDismiss: () -> Unit,
    onLayoutClick: (ControlPackInfo) -> Unit,
    onSetDefault: (ControlPackInfo) -> Unit,
    onShowMoreMenu: (ControlPackInfo) -> Unit,
    onDismissMoreMenu: () -> Unit,
    onRename: (ControlPackInfo) -> Unit,
    onEditInfo: (ControlPackInfo) -> Unit,
    onDeleteClick: (ControlPackInfo) -> Unit,
    onDeleteConfirm: (ControlPackInfo) -> Unit,
    onDeleteDismiss: () -> Unit,
    onExportClick: (ControlPackInfo) -> Unit,
    onControlStore: () -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        SearchablePane(
            title = Strings.nav.controls,
            hint = Strings.nav.searchLayouts,
            items = layouts,
            matches = { pack, term -> pack.name.contains(term, ignoreCase = true) }
        ) { results ->
            LayoutListPanel(
                layouts = results,
                selectedPackId = selectedPackId,
                quickSwitchIds = quickSwitchIds,
                showMoreMenu = showMoreMenu,
                onLayoutSelect = onLayoutSelect,
                onLayoutClick = onLayoutClick,
                onSetDefault = onSetDefault,
                onShowMoreMenu = onShowMoreMenu,
                onDismissMoreMenu = onDismissMoreMenu,
                onRename = onRename,
                onEditInfo = onEditInfo,
                onDeleteClick = onDeleteClick,
                onExportClick = onExportClick,
                onCreateClick = onCreateClick,
                onControlStore = onControlStore,
                onImportClick = onImportClick,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    // 对话框
    if (showCreateDialog) {
        LayoutNameDialog(
            title = Strings.layouts.createLayout,
            initialName = Strings.layouts.newLayoutButton,
            onConfirm = onCreateConfirm,
            onDismiss = onCreateDismiss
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
 * 布局列表
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LayoutListPanel(
    layouts: List<ControlPackInfo>,
    selectedPackId: String?,
    quickSwitchIds: List<String>,
    showMoreMenu: ControlPackInfo?,
    onLayoutSelect: (ControlPackInfo) -> Unit,
    onLayoutClick: (ControlPackInfo) -> Unit,
    onSetDefault: (ControlPackInfo) -> Unit,
    onShowMoreMenu: (ControlPackInfo) -> Unit,
    onDismissMoreMenu: () -> Unit,
    onRename: (ControlPackInfo) -> Unit,
    onEditInfo: (ControlPackInfo) -> Unit,
    onDeleteClick: (ControlPackInfo) -> Unit,
    onExportClick: (ControlPackInfo) -> Unit,
    onCreateClick: () -> Unit,
    onControlStore: () -> Unit,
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
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = fabClearance + 12.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                itemsIndexed(layouts, key = { _, pack -> pack.id }) { index, pack ->
                    LayoutListItem(
                        shapes = ListItemDefaults.segmentedShapes(index, layouts.size),
                        pack = pack,
                        isDefault = pack.id == selectedPackId,
                        isQuickSwitch = pack.id in quickSwitchIds,
                        isSelected = pack.id == selectedPackId,
                        showMoreMenu = showMoreMenu?.id == pack.id,
                        onClick = { onLayoutSelect(pack) },
                        onEditClick = { onLayoutClick(pack) },
                        onSetDefault = { onSetDefault(pack) },
                        onShowMoreMenu = { onShowMoreMenu(pack) },
                        onDismissMoreMenu = onDismissMoreMenu,
                        onRename = { onRename(pack) },
                        onEditInfo = { onEditInfo(pack) },
                        onDeleteClick = { onDeleteClick(pack) },
                        onExportClick = { onExportClick(pack) }
                    )
                }
            }
        }
        LayoutFabMenu(
            onCreateClick = onCreateClick,
            onControlStore = onControlStore,
            onImportClick = onImportClick,
            modifier = Modifier.matchParentSize()
        )
    }
}

@Composable
private fun LayoutFabMenu(
    onCreateClick: () -> Unit,
    onControlStore: () -> Unit,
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
                    onControlStore()
                },
                text = { Text(Strings.store.title) },
                icon = { Icon(Icons.Default.Storefront, contentDescription = null) }
            )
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
    shapes: ListItemShapes,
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
    onRename: () -> Unit,
    onEditInfo: () -> Unit,
    onDeleteClick: () -> Unit,
    onExportClick: () -> Unit
) {
    SegmentedListItem(
        selected = isSelected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shapes = shapes,
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceBright,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LayoutEmblem(size = 40.dp, highlighted = isSelected)

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    pack.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isDefault) Icon(Icons.Default.Star, Strings.layouts.defaultTag, Modifier.size(16.dp))
                    if (isQuickSwitch) Icon(Icons.Default.SwapHoriz, Strings.layouts.quickSwitchTag, Modifier.size(16.dp))
                    Text(
                        pack.author.ifBlank { Strings.controlPack.customLayout },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 更多菜单
            Box {
                IconButton(onClick = onShowMoreMenu) {
                    Icon(Icons.Default.MoreVert, Strings.layouts.moreActions)
                }
                // Popup 是独立窗口，不能让它的退场动画跟随旧页面滑入编辑信息页。
                var openingInfo by remember { mutableStateOf(false) }
                if (openingInfo && !showMoreMenu) {
                    LaunchedEffect(Unit) {
                        withFrameNanos { }
                        openingInfo = false
                        onEditInfo()
                    }
                    return@Box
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
                            text = { Text(Strings.layouts.rename) },
                            onClick = onRename,
                            leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null) }
                        )
                        DropdownMenuItem(
                            shape = MenuDefaults.middleItemShape,
                            text = { Text(Strings.layouts.editInfo) },
                            onClick = {
                                openingInfo = true
                                onDismissMoreMenu()
                            },
                            leadingIcon = { Icon(Icons.Default.EditNote, null) }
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

@Composable
private fun LayoutEmblem(size: Dp = 56.dp, highlighted: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.size(size),
        shape = MaterialTheme.shapes.medium,
        color = if (highlighted) colors.primary else colors.onSurface.copy(alpha = 0.1f),
        contentColor = if (highlighted) colors.onPrimary else colors.onSurfaceVariant
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(size / 2))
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
        containerColor = MaterialTheme.colorScheme.surfaceContainer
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
