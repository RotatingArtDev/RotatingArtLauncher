package com.app.ralaunch.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ralaunch.R
import com.app.ralaunch.utils.installer.InstallProgress
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.Pane
import com.app.ralaunch.ui.component.PaneBottomPadding
import kotlinx.coroutines.delay

/*******************************************************************************
 * RotatingArtLauncher - GameInstallScreen
 *
 * This file is part of the RotatingArtLauncher project.
 *
 * Copyright (C) 2026 RotatingArtLauncher Contributors
 *
 * Created by: eternalfuture-e38299 (2026/9/19)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *******************************************************************************/

/**
 * 游戏导入页面 - 纯 Material Design 3，无 ViewModel
 *
 * 文件选择走 SAF（OpenDocument），检测与安装直接基于 content URI 的文件内容，
 * 不复制缓存、不依赖文件名。
 * 状态与导入任务挂在 [GameInstallController] 单例上，页面切换/旋转不中断导入。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GameInstallScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current

    val gamePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { GameInstallController.pick(context, it, ImportSlot.GAME) }
    }
    val modLoaderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { GameInstallController.pick(context, it, ImportSlot.MOD_LOADER) }
    }

    val screenState by GameInstallController.state.collectAsStateWithLifecycle()
    val guideState = rememberSaveableStateHolder()
    val pickGame = { gamePicker.launch(ImportSlot.GAME.mimeTypes) }
    val pickModLoader = { modLoaderPicker.launch(ImportSlot.MOD_LOADER.mimeTypes) }
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Pane(Strings.importScreen.title) {
            AnimatedContent(
                targetState = screenState,
                contentKey = { it.showsProgress },
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val direction = if (targetState.showsProgress) 1 else -1
                    (fadeIn() + slideInVertically { direction * it / 10 }) togetherWith
                        (fadeOut() + slideOutVertically { -direction * it / 10 })
                },
                label = "Import stage"
            ) { state ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PaneBottomPadding)) {
                    val installation = state.installation
                    if (installation == null) {
                        FilePickers(state, pickGame, pickModLoader)
                    } else {
                        ImportProgressPanel(installation, state.failed)
                    }
                    val terminal = state.failedTerminal ?: installation?.terminal
                    AnimatedVisibility(visible = terminal != null) {
                        ImportTerminal(terminal.orEmpty(), followOutput = !installation?.terminal.isNullOrBlank())
                    }

                    AnimatedContent(
                        targetState = state.errorMessage,
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                        transitionSpec = {
                            (fadeIn() + slideInVertically { it / 2 }) togetherWith
                                (fadeOut() + slideOutVertically { it / 2 })
                        },
                        label = "Import message"
                    ) { message ->
                        if (message != null) {
                            ImportMessage(message)
                        }
                    }
                    Spacer(Modifier.height(8.dp))

                    val height = ButtonDefaults.MediumContainerHeight
                    Button(
                        onClick = {
                            when {
                                state.failed -> GameInstallController.dismissError()
                                state.showsProgress -> GameInstallController.cancel()
                                else -> GameInstallController.startImport(context.applicationContext)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = height),
                        shapes = ButtonDefaults.shapesFor(height),
                        contentPadding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true),
                        enabled = screenState.failed || screenState.canCancel || screenState.canStart
                    ) {
                        val iconModifier = Modifier.size(ButtonDefaults.iconSizeFor(height))
                        if (state.failed) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = iconModifier)
                        } else if (state.showsProgress) {
                            LoadingIndicator(iconModifier, color = LocalContentColor.current)
                        } else {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = iconModifier)
                        }
                        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(height)))
                        Text(
                            text = when {
                                state.failed -> Strings.close
                                !state.showsProgress -> Strings.importScreen.start
                                state.canCancel -> Strings.cancel
                                else -> Strings.installer.finishing
                            },
                            style = ButtonDefaults.textStyleFor(height)
                        )
                    }

                    if (installation == null) {
                        Spacer(Modifier.height(24.dp))
                        guideState.SaveableStateProvider("guide") {
                            ImportGuidePanel()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportTerminal(output: String, followOutput: Boolean) {
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue, followOutput) {
        if (followOutput) scroll.scrollTo(scroll.maxValue)
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(200.dp),
        shape = MaterialTheme.shapes.medium,
        color = Color.Black
    ) {
        Text(
            text = output,
            modifier = Modifier.padding(12.dp).verticalScroll(scroll),
            color = Color.White,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun FilePickers(
    state: GameInstallState,
    onGame: () -> Unit,
    onModLoader: () -> Unit
) {
    FilePickItem(
        title = Strings.importScreen.gameFile,
        hint = Strings.importScreen.gameFileHint,
        icon = Icons.Outlined.SportsEsports,
        file = state.gameFile,
        loading = state.loadingSlot == ImportSlot.GAME,
        enabled = !state.busy,
        onClick = onGame
    )
    Spacer(Modifier.height(4.dp))
    FilePickItem(
        title = Strings.importScreen.modLoaderFile,
        hint = Strings.importScreen.modLoaderHint,
        icon = Icons.Outlined.Build,
        file = state.modLoaderFile,
        loading = state.loadingSlot == ImportSlot.MOD_LOADER,
        enabled = !state.busy,
        onClear = GameInstallController::clearModLoader,
        onClick = onModLoader
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ImportMessage(message: String) {
    Surface(
        modifier = Modifier.padding(top = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Error, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 6.dp)
            )
            IconButton(
                onClick = GameInstallController::dismissError,
                shapes = IconButtonDefaults.shapes()
            ) {
                Icon(Icons.Filled.Close, contentDescription = Strings.importScreen.close)
            }
        }
    }
}

@Composable
private fun ImportGuidePanel() {
    Text(
        text = Strings.importScreen.guideTitle,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 12.dp)
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GuideSection(
            index = 0,
            title = Strings.importScreen.guide.step1.title,
            icon = Icons.Outlined.ShoppingCart,
            initiallyExpanded = true,
            entries = listOf(
                GuideEntry.Step(Strings.importScreen.guide.step1.item1),
                GuideEntry.Step(Strings.importScreen.guide.step1.item2),
                GuideEntry.Step(Strings.importScreen.guide.step1.item3)
            )
        )
        GuideSection(
            index = 1,
            title = Strings.importScreen.guide.step2.title,
            icon = Icons.Outlined.CloudDownload,
            entries = listOf(
                GuideEntry.Step(Strings.importScreen.guide.step2.item1),
                GuideEntry.Step(Strings.importScreen.guide.step2.item2),
                GuideEntry.Step(Strings.importScreen.guide.step2.item3),
                GuideEntry.Step(Strings.importScreen.guide.step2.item4)
            ),
            imageResId = R.drawable.guide_gog_download
        )
        GuideSection(
            index = 2,
            title = Strings.importScreen.guide.step3.title,
            icon = Icons.Outlined.Build,
            entries = listOf(
                GuideEntry.Heading(Strings.importScreen.guide.step3.tmodloader),
                GuideEntry.Sub(Strings.importScreen.guide.step3.tmodloaderReleases),
                GuideEntry.Sub(Strings.importScreen.guide.step3.tmodloaderStable),
                GuideEntry.Heading(Strings.importScreen.guide.step3.smapi),
                GuideEntry.Sub(Strings.importScreen.guide.step3.smapiDownload),
                GuideEntry.Sub(Strings.importScreen.guide.step3.smapiLinux)
            ),
            imageResId = R.drawable.guide_tmodloader_download
        )
        GuideSection(
            index = 3,
            title = Strings.importScreen.guide.step4.title,
            icon = Icons.Outlined.InstallMobile,
            entries = listOf(
                GuideEntry.Step(Strings.importScreen.guide.step4.item1),
                GuideEntry.Step(Strings.importScreen.guide.step4.item2),
                GuideEntry.Step(Strings.importScreen.guide.step4.item3),
                GuideEntry.Step(Strings.importScreen.guide.step4.item4),
                GuideEntry.Step(Strings.importScreen.guide.step4.item5)
            )
        )
    }
}

/**
 * 引导条目：编号步骤 / 分组标题 / 缩进子项
 */
private sealed interface GuideEntry {
    data class Step(val text: String) : GuideEntry
    data class Heading(val text: String) : GuideEntry
    data class Sub(val text: String) : GuideEntry
}

/**
 * 引导步骤区块（支持可选参考截图）
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GuideSection(
    index: Int,
    title: String,
    icon: ImageVector,
    entries: List<GuideEntry>,
    initiallyExpanded: Boolean = false,
    imageResId: Int? = null
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    Surface(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth(),
        shape = ListItemDefaults.segmentedShapes(index, count = 4).shape,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = title,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null
                )
            }
            AnimatedVisibility(expanded) {
                GuideDetails(entries, imageResId)
            }
        }
    }
}

@Composable
private fun GuideDetails(entries: List<GuideEntry>, imageResId: Int?) {
    Column(Modifier.padding(top = 12.dp)) {
        var stepNumber = 1
        entries.forEach { entry ->
            when (entry) {
                is GuideEntry.Heading -> Text(
                    text = entry.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 2.dp)
                )

                is GuideEntry.Sub -> Text(
                    text = entry.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 28.dp, bottom = 2.dp)
                )

                is GuideEntry.Step -> {
                    Row(modifier = Modifier.padding(bottom = 2.dp)) {
                        Text(
                            text = "$stepNumber.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(20.dp)
                        )
                        Text(
                            text = entry.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    stepNumber++
                }
            }
        }

        if (imageResId != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Image(
                painter = painterResource(id = imageResId),
                contentDescription = Strings.importScreen.referenceScreenshot,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small),
                contentScale = ContentScale.FillWidth
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FilePickItem(
    title: String,
    hint: String,
    icon: ImageVector,
    file: PickedFile?,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onClear: (() -> Unit)? = null
) {
    val optional = onClear != null
    val colors = MaterialTheme.colorScheme
    val container = if (file == null) colors.surface else colors.primaryContainer
    val content = if (file == null) colors.onSurface else colors.onPrimaryContainer
    SegmentedListItem(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = 92.dp),
        verticalAlignment = Alignment.CenterVertically,
        shapes = ListItemDefaults.segmentedShapes(if (optional) 1 else 0, 2),
        colors = ListItemDefaults.segmentedColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = container,
            disabledContentColor = content,
            disabledSupportingContentColor = content
        ),
        leadingContent = {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = if (file == null) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.primary
            ) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    if (loading) {
                        LoadingIndicator(Modifier.size(28.dp), color = LocalContentColor.current)
                    } else {
                        Icon(if (file != null) Icons.Filled.CheckCircle else icon, contentDescription = null)
                    }
                }
            }
        },
        trailingContent = if (!enabled) null else ({
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (file != null && onClear != null) {
                    IconButton(onClick = onClear, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Filled.Close, contentDescription = Strings.importScreen.removeModLoader)
                    }
                } else {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null)
                }
            }
        }),
        supportingContent = {
            Text(
                text = file?.displayName ?: hint,
                style = MaterialTheme.typography.bodySmall
            )
        }
    ) {
        Column {
            if (file != null) {
                Text(title, style = MaterialTheme.typography.labelMedium)
            }
            Text(
                text = file?.detectedName ?: title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ImportProgressPanel(state: InstallProgress, failed: Boolean) {
    val progress = state.progress.coerceIn(0, 100)
    val fraction by animateFloatAsState(progress / 100f, label = "Import progress")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ListItemDefaults.segmentedShapes(0, 2).shape,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (failed) Strings.installer.failed else Strings.importScreen.progressTitle,
                color = if (failed) MaterialTheme.colorScheme.error else LocalContentColor.current,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "$progress%",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(8.dp)
            )
        }
    }

    Spacer(Modifier.height(4.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ListItemDefaults.segmentedShapes(1, 2).shape,
        color = MaterialTheme.colorScheme.surface
    ) {
        val style = MaterialTheme.typography.bodyMedium
        // 预留三行，超长消息在卡片内滚动，不挤动取消按钮。
        val detailsHeight = with(LocalDensity.current) { style.lineHeight.toDp() * 3 }
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            // 解压时每个文件都可能上报消息。给动画留出停留时间，期间只保留最新一条。
            val latest by rememberUpdatedState(state.message.ifBlank { Strings.importScreen.preparing })
            val details by produceState(initialValue = latest) {
                snapshotFlow { latest }.collect { message ->
                    value = message
                    delay(500)
                }
            }
            AnimatedContent(
                targetState = details,
                modifier = Modifier.weight(1f).height(detailsHeight).wrapContentHeight(Alignment.CenterVertically),
                contentAlignment = Alignment.CenterStart,
                transitionSpec = {
                    (fadeIn(tween(150)) + slideInVertically(tween(150)) { it / 4 }) togetherWith
                        (fadeOut(tween(100)) + slideOutVertically(tween(100)) { -it / 4 })
                },
                label = "Import details"
            ) { message ->
                Text(
                    text = message,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
