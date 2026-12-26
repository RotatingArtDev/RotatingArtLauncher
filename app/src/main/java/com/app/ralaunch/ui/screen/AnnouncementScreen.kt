package com.app.ralaunch.ui.screen

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.app.ralaunch.models.AnnouncementItem
import com.app.ralaunch.models.AnnouncementUiState
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.AnnouncementUtils
import dev.jeziellago.compose.markdowntext.MarkdownText

/*******************************************************************************
 * RotatingArtLauncher - AnnouncementScreen
 *
 * This file is part of the RotatingArtLauncher project.
 *
 * Copyright (C) 2026 RotatingArtLauncher Contributors
 *
 * Created by: eternalfuture-e38299 (2026/7/5)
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

@Composable
fun AnnouncementScreen() {
    val context = LocalContext.current
    var uiState by remember { mutableStateOf(AnnouncementUiState(isLoading = true)) }
    var revision by remember { mutableIntStateOf(0) }

    LaunchedEffect(uiState.isLoading) {
        if (!uiState.isLoading) return@LaunchedEffect
        AnnouncementUtils.fetchAnnouncements(context).fold(
            onSuccess = { announcements ->
                val selected = announcements.find { it.id == uiState.selectedId }
                    ?: announcements.firstOrNull()
                uiState = AnnouncementUiState(
                    announcements = announcements,
                    selectedId = selected?.id,
                    isLoadingContent = selected != null
                )
                revision++
            },
            onFailure = { error ->
                uiState = uiState.copy(
                    isLoading = false,
                    error = error.message ?: Strings.announcement.loadFailed
                )
            }
        )
    }

    // 切换公告或刷新成功时取消旧请求，避免迟到的响应覆盖当前正文。
    val selectedId = uiState.selectedId
    val currentRevision = revision
    LaunchedEffect(selectedId, currentRevision) {
        val id = selectedId ?: return@LaunchedEffect
        val result = AnnouncementUtils.fetchAnnouncementContent(id)
        if (uiState.selectedId != id || revision != currentRevision) return@LaunchedEffect
        result.fold(
            onSuccess = { content ->
                uiState = uiState.copy(
                    announcements = uiState.announcements.map {
                        if (it.id == id) it.copy(content = content) else it
                    },
                    isLoadingContent = false
                )
            },
            onFailure = { error ->
                uiState = uiState.copy(
                    isLoadingContent = false,
                    contentError = error.message ?: Strings.announcement.loadFailed
                )
            }
        )
    }

    AnnouncementScreenContent(
        uiState = uiState,
        onRefresh = { uiState = uiState.copy(isLoading = true, error = null) },
        onSelect = { id ->
            if (id != uiState.selectedId) {
                uiState = uiState.copy(selectedId = id, isLoadingContent = true, contentError = null)
            }
        }
    )
}

@Composable
fun AnnouncementScreenContent(
    uiState: AnnouncementUiState,
    onRefresh: () -> Unit,
    onSelect: (String) -> Unit
) {
    Surface(Modifier.fillMaxSize()) {
        Row {
            Surface(
                modifier = Modifier.weight(0.4f).fillMaxSize(),
                color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)
            ) {
                Column {
                    PaneTitle(Strings.nav.announcements)
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    AnnouncementList(uiState, onRefresh, onSelect)
                }
            }
            VerticalDivider()
            val selected = uiState.announcements.find { it.id == uiState.selectedId }
                ?: uiState.announcements.firstOrNull()
            Box(Modifier.weight(0.6f).fillMaxSize()) {
                if (selected != null) {
                    key(selected.id) {
                        AnnouncementDetail(selected, uiState.isLoadingContent, uiState.contentError)
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AnnouncementList(
    uiState: AnnouncementUiState,
    onRefresh: () -> Unit,
    onSelect: (String) -> Unit
) {
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = uiState.isLoading,
        onRefresh = onRefresh,
        state = pullState,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullState,
                isRefreshing = uiState.isLoading,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    ) {
        // 空列表和加载失败时也保留可下拉的滚动区域。
        LazyColumn(
            modifier = Modifier.fillMaxSize().selectableGroup(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            if (uiState.error != null) {
                item { StatusMessage(uiState.error, isError = true) }
            } else if (uiState.announcements.isEmpty() && !uiState.isLoading) {
                item { StatusMessage(Strings.announcement.empty) }
            }
            itemsIndexed(uiState.announcements, key = { _, item -> item.id }) { index, item ->
                val selected = item.id == uiState.selectedId
                val colors = MaterialTheme.colorScheme
                Surface(
                    selected = selected,
                    onClick = { onSelect(item.id) },
                    shape = ListItemDefaults.segmentedShapes(index, uiState.announcements.size).shape,
                    color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh
                ) {
                    AnnouncementCardContent(item, selected)
                }
            }
        }
    }
}

@Composable
private fun AnnouncementCardContent(item: AnnouncementItem, selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (item.tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item.tags.forEach { tag ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (selected) colors.onPrimaryContainer.copy(alpha = 0.09f)
                            else colors.secondaryContainer,
                        contentColor = if (selected) colors.onPrimaryContainer
                            else colors.onSecondaryContainer
                    ) {
                        Text(
                            text = tag,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = item.publishedAt,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StatusMessage(message: String, isError: Boolean = false) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = if (isError) Icons.Outlined.ErrorOutline else Icons.Outlined.Inbox,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(message, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@SuppressLint("UseKtx")
@Composable
private fun AnnouncementDetail(announcement: AnnouncementItem, loading: Boolean, error: String?) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        when {
            loading -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                LoadingIndicator()
            }
            error != null -> StatusMessage(error, isError = true)
            announcement.content.isBlank() -> StatusMessage(Strings.announcement.noContent)
            else -> {
                MarkdownText(
                    markdown = announcement.content,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = colorScheme.onSurface
                    ),
                    linkColor = colorScheme.primary,
                    syntaxHighlightTextColor = colorScheme.onSurface,
                    syntaxHighlightColor = colorScheme.surfaceVariant,
                    headingBreakColor = colorScheme.outlineVariant,
                    enableUnderlineForLink = true,
                    onLinkClicked = { url ->
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            // 处理无效链接
                        }
                    }
                )
            }
        }
    }
}
