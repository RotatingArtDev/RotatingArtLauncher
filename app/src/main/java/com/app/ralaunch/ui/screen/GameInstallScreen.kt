package com.app.ralaunch.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.CircularWavyProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ralaunch.R
import com.app.ralaunch.utils.installer.InstallProgress
import com.app.ralaunch.strings.StringsResource.Strings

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
 * 左侧引导教程（导入中切换为进度面板）+ 右侧文件选择与导入按钮。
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

    val state by GameInstallController.state.collectAsStateWithLifecycle()

    // 页面背景与 GameListScreen 等一致：不透明 Surface，无毛玻璃/模糊
    Surface(
        modifier = modifier.fillMaxSize(),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 24.dp, top = 20.dp, end = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // ===== 左侧：引导 / 导入进度 =====
            val guideState = rememberSaveableStateHolder()
            AnimatedContent(
                targetState = state.installation,
                contentKey = { it != null },
                modifier = Modifier.weight(1f).fillMaxHeight(),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "Import panel"
            ) { installation ->
                if (installation == null) {
                    guideState.SaveableStateProvider("guide") {
                        ImportGuidePanel(Modifier.fillMaxSize())
                    }
                } else {
                    ImportProgressPanel(installation, Modifier.fillMaxSize().padding(bottom = 20.dp))
                }
            }

            // ===== 右侧：文件选择 + 导入按钮 =====
            Column(
                modifier = Modifier
                    .weight(1.1f)
                    .fillMaxHeight()
                    .padding(bottom = 20.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                ) {
                    PanelTitle(Strings.importScreen.title)
                    FilePickItem(
                        title = Strings.importScreen.gameFile,
                        hint = Strings.importScreen.gameFileHint,
                        icon = Icons.Outlined.SportsEsports,
                        file = state.gameFile,
                        loading = state.loadingSlot == ImportSlot.GAME,
                        enabled = !state.busy,
                        onClick = { gamePicker.launch(ImportSlot.GAME.mimeTypes) }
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
                        onClick = { modLoaderPicker.launch(ImportSlot.MOD_LOADER.mimeTypes) }
                    )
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
                        if (state.isImporting) GameInstallController.cancel()
                        else GameInstallController.startImport(context.applicationContext)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = height),
                    shapes = ButtonDefaults.shapesFor(height),
                    contentPadding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true),
                    enabled = if (state.isImporting) state.canCancel else state.canStart
                ) {
                    val iconModifier = Modifier.size(ButtonDefaults.iconSizeFor(height))
                    if (state.isImporting) {
                        LoadingIndicator(iconModifier, color = LocalContentColor.current)
                    } else {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = iconModifier)
                    }
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(height)))
                    Text(
                        text = when {
                            !state.isImporting -> Strings.importScreen.start
                            state.canCancel -> Strings.cancel
                            else -> Strings.installer.finishing
                        },
                        style = ButtonDefaults.textStyleFor(height)
                    )
                }
            }
        }
    }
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
                    .heightIn(max = 88.dp)
                    .verticalScroll(rememberScrollState())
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
private fun PanelTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(bottom = 16.dp),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun ImportGuidePanel(modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        PanelTitle(Strings.importScreen.guideTitle)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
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
        color = if (expanded) MaterialTheme.colorScheme.surfaceContainerHigh
            else MaterialTheme.colorScheme.surfaceContainerLow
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
    val container = if (file == null) colors.surfaceContainerHigh else colors.secondaryContainer
    val content = if (file == null) colors.onSurface else colors.onSecondaryContainer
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
                style = MaterialTheme.typography.bodySmall,
                maxLines = if (file == null) 2 else 1,
                overflow = TextOverflow.Ellipsis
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
private fun ImportProgressPanel(state: InstallProgress, modifier: Modifier = Modifier) {
    val progress = state.progress.coerceIn(0, 100)
    val colors = MaterialTheme.colorScheme
    val stroke = Stroke(width = with(LocalDensity.current) { 7.dp.toPx() }, cap = StrokeCap.Round)

    Column(modifier) {
        PanelTitle(Strings.importScreen.progressTitle)
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = ListItemDefaults.segmentedShapes(0, 2).shape,
            color = colors.surfaceContainerHigh
        ) {
            Box(Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                CircularWavyProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.sizeIn(maxWidth = 180.dp, maxHeight = 180.dp).aspectRatio(1f),
                    color = colors.primary,
                    trackColor = colors.outlineVariant,
                    stroke = stroke,
                    trackStroke = stroke,
                    amplitude = { if (it > 0f && it < 0.95f) 1f else 0f },
                    wavelength = 32.dp
                )
                Text(
                    text = "$progress%",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Surface(
            modifier = Modifier.fillMaxWidth().height(84.dp),
            shape = ListItemDefaults.segmentedShapes(1, 2).shape,
            color = colors.surfaceContainerHigh
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Terminal, contentDescription = null, tint = colors.primary)
                Text(
                    text = state.message.ifBlank { Strings.importScreen.preparing },
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface
                )
            }
        }
    }
}
