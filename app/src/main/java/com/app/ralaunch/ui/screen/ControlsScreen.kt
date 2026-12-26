package com.app.ralaunch.ui.screen

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.controls.editor.ControlEditorActivity
import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.ui.component.AnchoredActionItem
import com.app.ralaunch.ui.component.AnchoredActionMenu
import com.app.ralaunch.ui.component.AnchoredActionMenuStyle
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
    // 页面背景与项目统一：不透明 Surface(tonalElevation = 2.dp)，遮住窗口背景渐变，
    // 且与 NavigationRail 的 surfaceColorAtElevation(2.dp) 及其他页面一致
    Surface(
        modifier = modifier.fillMaxSize(),
        tonalElevation = 2.dp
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
    var fabMenuExpanded by remember { mutableStateOf(false) }
    val mainFabSize = 56.dp
    val fabOuterMargin = 12.dp
    val safeGap = 8.dp
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomReserve = mainFabSize + fabOuterMargin + safeGap + navBarBottom
    val fabItems = listOf(
        AnchoredActionItem(
            key = "import",
            icon = Icons.Default.FileOpen,
            contentDescription = Strings.layouts.importLayout,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            onClick = onImportClick
        ),
        AnchoredActionItem(
            key = "create",
            icon = Icons.Default.Add,
            contentDescription = Strings.layouts.newLayoutButton,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            onClick = onCreateClick
        )
    )

    LaunchedEffect(showMoreMenu) {
        if (showMoreMenu != null) {
            fabMenuExpanded = false
        }
    }

    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))) {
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
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = 12.dp,
                    end = 12.dp,
                    bottom = 12.dp + bottomReserve
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(layouts, key = { it.id }) { pack ->
                    LayoutListItem(
                        pack = pack,
                        isDefault = pack.id == selectedPackId,
                        isQuickSwitch = pack.id in quickSwitchIds,
                        isSelected = pack.id == selectedLayout?.id,
                        showMoreMenu = showMoreMenu?.id == pack.id,
                        onClick = {
                            fabMenuExpanded = false
                            onLayoutSelect(pack)
                        },
                        onDoubleClick = {
                            fabMenuExpanded = false
                            onLayoutClick(pack)
                        },
                        onSetDefault = { onSetDefault(pack) },
                        onShowMoreMenu = {
                            fabMenuExpanded = false
                            onShowMoreMenu(pack)
                        },
                        onDismissMoreMenu = onDismissMoreMenu,
                        onRenameClick = { onRenameClick(pack) },
                        onDeleteClick = { onDeleteClick(pack) },
                        onExportClick = { onExportClick(pack) }
                    )
                }
            }
        }

        if (layouts.isNotEmpty()) {
            AnchoredActionMenu(
                expanded = fabMenuExpanded,
                onExpandedChange = { fabMenuExpanded = it },
                items = fabItems,
                modifier = Modifier
                    .matchParentSize(),
                style = AnchoredActionMenuStyle.Fab,
                anchorAlignment = Alignment.BottomEnd,
                anchorPadding = PaddingValues(fabOuterMargin),
                itemSpacing = 12.dp,
                mainButtonSize = mainFabSize,
                mainIconCollapsed = Icons.Default.Menu,
                mainIconExpanded = Icons.Default.Close,
                mainContentDescriptionCollapsed = Strings.layouts.showQuickActions,
                mainContentDescriptionExpanded = Strings.layouts.hideQuickActions,
                mainContainerColorCollapsed = MaterialTheme.colorScheme.primaryContainer,
                mainContainerColorExpanded = MaterialTheme.colorScheme.primary,
                mainContentColorCollapsed = MaterialTheme.colorScheme.onPrimaryContainer,
                mainContentColorExpanded = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

/**
 * 布局列表项
 */
@Composable
private fun LayoutListItem(
    pack: ControlPackInfo,
    isDefault: Boolean,
    isQuickSwitch: Boolean,
    isSelected: Boolean,
    showMoreMenu: Boolean,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onSetDefault: () -> Unit,
    onShowMoreMenu: () -> Unit,
    onDismissMoreMenu: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onExportClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer
            isDefault -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
            else -> MaterialTheme.colorScheme.surface
        }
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
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = onDismissMoreMenu
                ) {
                    DropdownMenuItem(
                        text = { Text(Strings.layouts.edit) },
                        onClick = { onDoubleClick(); onDismissMoreMenu() },
                        leadingIcon = { Icon(Icons.Default.Edit, null) }
                    )
                    if (!isDefault) {
                        DropdownMenuItem(
                            text = { Text(Strings.layouts.setDefault) },
                            onClick = { onSetDefault(); onDismissMoreMenu() },
                            leadingIcon = { Icon(Icons.Default.Check, null) }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(Strings.layouts.renameLayout) },
                        onClick = onRenameClick,
                        leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null) }
                    )
                    DropdownMenuItem(
                        text = { Text(Strings.export) },
                        onClick = onExportClick,
                        leadingIcon = { Icon(Icons.Default.FileUpload, null) }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(Strings.delete, color = MaterialTheme.colorScheme.error) },
                        onClick = onDeleteClick,
                        leadingIcon = {
                            Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error)
                        }
                    )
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
    Box(
        modifier = modifier
            .padding(24.dp)
    ) {
        AnimatedContent(
            targetState = layout,
            modifier = Modifier.fillMaxSize(),
            contentKey = { it?.id ?: "empty_state" },
            transitionSpec = {
                fadeIn(animationSpec = tween(durationMillis = 200))
                    .togetherWith(fadeOut(animationSpec = tween(durationMillis = 160)))
            },
            label = "control_layout_detail_transition"
        ) { currentLayout ->
            if (currentLayout != null) {
                val isDefault = currentLayout.id == selectedPackId
                val isQuickSwitch = currentLayout.id in quickSwitchIds
                val detailScrollState = rememberScrollState()

                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(detailScrollState),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // 布局信息
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.TouchApp,
                                        null,
                                        modifier = Modifier.size(32.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = currentLayout.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isDefault) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        AssistChip(
                                            onClick = {},
                                            label = { Text(Strings.layouts.defaultTag) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Default.Star,
                                                    null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = currentLayout.author.ifBlank { Strings.controlPack.customLayout },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (currentLayout.description.isNotBlank()) {
                            Text(
                                text = currentLayout.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                            )
                        }

                        // 快速切换开关
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = if (isQuickSwitch) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = Strings.layouts.quickSwitchTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = Strings.layouts.quickSwitchSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = isQuickSwitch,
                                    onCheckedChange = onToggleQuickSwitch
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 操作按钮：按实际文案宽度决定是一行还是纵向堆叠
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val actionSpacing = 8.dp
                        val buttonPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        val textMeasurer = rememberTextMeasurer()
                        val density = LocalDensity.current
                        val buttonTextStyle = MaterialTheme.typography.labelLarge
                        val actionSpecs = buildList {
                            add(
                                LayoutActionSpec(
                                    icon = Icons.Default.Visibility,
                                    label = Strings.layouts.preview,
                                    onClick = onPreviewClick,
                                    emphasized = false
                                )
                            )
                            if (!isDefault) {
                                add(
                                    LayoutActionSpec(
                                        icon = Icons.Default.Star,
                                        label = Strings.layouts.setDefault,
                                        onClick = onSetDefault,
                                        emphasized = false
                                    )
                                )
                            }
                            add(
                                LayoutActionSpec(
                                    icon = Icons.Default.Edit,
                                    label = Strings.layouts.edit,
                                    onClick = onEditClick,
                                    emphasized = true
                                )
                            )
                        }
                        val horizontalInsetPx = with(density) {
                            // button horizontal padding + icon + spacer + a small safety reserve
                            (12.dp * 2 + 18.dp + 6.dp + 8.dp).roundToPx()
                        }
                        val spacingPx = with(density) { actionSpacing.roundToPx() }
                        val availableWidthPx = with(density) { maxWidth.roundToPx() }
                        val widestActionWidthPx = actionSpecs.maxOfOrNull { action ->
                            textMeasurer.measure(
                                text = AnnotatedString(action.label),
                                style = buttonTextStyle,
                                maxLines = 1
                            ).size.width + horizontalInsetPx
                        } ?: 0
                        val useSingleRow = availableWidthPx >=
                            (widestActionWidthPx * actionSpecs.size) + (spacingPx * (actionSpecs.size - 1))

                        if (useSingleRow) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(actionSpacing)
                            ) {
                                actionSpecs.forEach { action ->
                                    LayoutDetailActionButton(
                                        action = action,
                                        modifier = Modifier.weight(1f),
                                        contentPadding = buttonPadding,
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(actionSpacing)
                            ) {
                                actionSpecs.forEach { action ->
                                    LayoutDetailActionButton(
                                        action = action,
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = buttonPadding,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // 空状态
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.TouchApp,
                            null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = Strings.layouts.selectOne,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

private data class LayoutActionSpec(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val emphasized: Boolean
)

@Composable
private fun LayoutDetailActionButton(
    action: LayoutActionSpec,
    modifier: Modifier,
    contentPadding: PaddingValues,
    maxLines: Int
) {
    if (action.emphasized) {
        Button(
            onClick = action.onClick,
            modifier = modifier,
            contentPadding = contentPadding
        ) {
            LayoutActionButtonContent(
                icon = action.icon,
                label = action.label,
                maxLines = maxLines
            )
        }
    } else {
        OutlinedButton(
            onClick = action.onClick,
            modifier = modifier,
            contentPadding = contentPadding
        ) {
            LayoutActionButtonContent(
                icon = action.icon,
                label = action.label,
                maxLines = maxLines
            )
        }
    }
}

@Composable
private fun LayoutActionButtonContent(
    icon: ImageVector,
    label: String,
    maxLines: Int = 1
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            maxLines = maxLines,
            softWrap = maxLines > 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
