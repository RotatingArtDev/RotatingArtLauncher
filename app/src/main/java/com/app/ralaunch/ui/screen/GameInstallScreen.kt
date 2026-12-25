package com.app.ralaunch.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
 * 游戏导入页面 - 纯 Material Design 3，无 ViewModel / Koin
 *
 * 布局沿用旧导入页：左侧引导教程（导入中切换为进度面板）+ 右侧文件选择与导入按钮。
 * 文件选择走 SAF（OpenDocument），检测与安装直接基于 content URI 的文件内容，
 * 不复制缓存、不依赖文件名。
 * 状态与导入任务挂在 [GameInstallController] 单例上，页面切换/旋转不中断导入。
 */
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
                .padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp)
        ) {
            // ===== 左侧：引导 / 导入进度 =====
            val installation = state.installation
            if (installation != null) {
                ImportProgressPanel(
                    installation,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            } else {
                ImportGuidePanel(
                    state,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            // ===== 右侧：文件选择 + 导入按钮 =====
            Column(
                modifier = Modifier
                    .weight(1.1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center
            ) {
                FilePickCard(
                    title = Strings.importScreen.gameFile,
                    subtitle = state.gameFile?.displayName
                        ?: Strings.importScreen.gameFileHint,
                    icon = Icons.Outlined.SportsEsports,
                    selected = state.gameFile != null,
                    loading = state.loadingSlot == ImportSlot.GAME,
                    enabled = !state.busy,
                    onClick = { gamePicker.launch(ImportSlot.GAME.mimeTypes) }
                )

                Spacer(modifier = Modifier.height(16.dp))

                FilePickCard(
                    title = Strings.importScreen.modLoaderFile,
                    subtitle = state.modLoaderFile?.displayName
                        ?: Strings.importScreen.modLoaderHint,
                    icon = Icons.Outlined.Build,
                    selected = state.modLoaderFile != null,
                    loading = state.loadingSlot == ImportSlot.MOD_LOADER,
                    enabled = !state.busy,
                    badge = Strings.importScreen.optional,
                    onClear = GameInstallController::clearModLoader,
                    onClick = { modLoaderPicker.launch(ImportSlot.MOD_LOADER.mimeTypes) }
                )

                state.errorMessage?.let { message ->
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 16.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Error,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { GameInstallController.dismissError() }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = Strings.importScreen.close,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        if (state.isImporting) GameInstallController.cancel()
                        else GameInstallController.startImport(context.applicationContext)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    enabled = if (state.isImporting) state.canCancel else state.canStart
                ) {
                    if (state.isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = if (state.canCancel) Strings.cancel else Strings.installer.finishing,
                            style = MaterialTheme.typography.titleMedium
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Strings.importScreen.start,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
    }
}

/**
 * 左侧引导面板：标题 + 检测结果 + 四步教程（可滚动）
 */
@Composable
private fun ImportGuidePanel(state: GameInstallState, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = Strings.importScreen.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(12.dp))

        val detectedName = state.modLoaderFile?.detectedName
            ?: state.gameFile?.detectedName
        val detectedLabel = if (state.modLoaderFile?.detectedName != null) {
            Strings.importScreen.detectedModLoader
        } else {
            Strings.importScreen.detectedGame
        }
        if (detectedName != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = detectedLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = detectedName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GuideSection(
                title = Strings.importScreen.guide.step1.title,
                icon = Icons.Outlined.ShoppingCart,
                entries = listOf(
                    GuideEntry.Step(Strings.importScreen.guide.step1.item1),
                    GuideEntry.Step(Strings.importScreen.guide.step1.item2),
                    GuideEntry.Step(Strings.importScreen.guide.step1.item3)
                )
            )
            GuideSection(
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
@Composable
private fun GuideSection(
    title: String,
    icon: ImageVector,
    entries: List<GuideEntry>,
    modifier: Modifier = Modifier,
    imageResId: Int? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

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
}

/**
 * 文件选择卡片：MD3 Card，选中态用 secondaryContainer 区分（与 GameCard 一致）
 */
@Composable
private fun FilePickCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    onClear: (() -> Unit)? = null
) {
    Card(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            }
        )
    ) {
        Column {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (selected) Icons.Filled.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        badge?.let {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (selected && onClear != null) {
                    IconButton(onClick = onClear, enabled = enabled) {
                        Icon(Icons.Filled.Close, contentDescription = Strings.importScreen.removeModLoader)
                    }
                }
            }
            if (loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * 导入进度面板：圆形进度 + 状态日志
 */
@Composable
private fun ImportProgressPanel(state: InstallProgress, modifier: Modifier = Modifier) {
    val progress = state.progress.coerceIn(0, 100)
    val statusText = state.message.ifBlank { Strings.importScreen.preparing }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            Text(
                text = Strings.importScreen.progressTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier.size(120.dp),
                            strokeWidth = 8.dp
                        )
                        Text(
                            text = "$progress%",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = statusText,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
