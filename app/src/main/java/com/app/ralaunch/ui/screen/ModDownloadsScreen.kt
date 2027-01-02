@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.app.ralaunch.ui.screen

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.Pane
import com.app.ralaunch.ui.component.SettingsSegment
import com.app.ralaunch.utils.mods.DownloadStatus
import com.app.ralaunch.utils.mods.ModDownload
import com.app.ralaunch.utils.mods.ModDownloads

@Composable
internal fun ModDownloadsScreen(onBack: () -> Unit) {
    val tasks by ModDownloads.downloads.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Pane(title = Strings.remote.downloads, onBack = onBack) {
            if (tasks.isEmpty()) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text(Strings.remote.empty, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                return@Pane
            }
            if (tasks.size > 1 && tasks.any { it.status != DownloadStatus.Complete }) {
                val completed = tasks.sumOf { it.index }
                val count = tasks.sumOf { it.files.size }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.remote.overall, style = MaterialTheme.typography.labelLarge)
                    LinearProgressIndicator(progress = { completed.toFloat() / count }, modifier = Modifier.weight(1f))
                    Text("$completed / $count", style = MaterialTheme.typography.labelMedium)
                }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(tasks, key = { it.id }) { task -> DownloadGroup(task) }
            }
        }
    }
}

@Composable
private fun DownloadGroup(task: ModDownload) {
    // A dependency-only repair may contain just one file other than the root.
    val hasChildren = task.files.singleOrNull()?.id != task.root
    var expanded by rememberSaveable { mutableStateOf(hasChildren) }
    val count = task.files.size + 1
    val gap = ListItemDefaults.SegmentedGap
    Column {
        SettingsSegment(0, if (expanded) count else 1) {
            val toggle = if (hasChildren) Modifier.clickable { expanded = !expanded } else Modifier
            Column(Modifier.fillMaxWidth().then(toggle).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DownloadHeader(task)
                val bytes = task.files.indices.sumOf(task::received)
                val known = task.files.indices.all { task.size(it) > 0 }
                val total = if (known) task.files.indices.sumOf(task::size) else 0L
                DownloadProgress(task.status, bytes, total) {
                    if (hasChildren) {
                        Text("${task.index}/${task.files.size}", style = MaterialTheme.typography.labelMedium)
                        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            Strings.remote.included, Modifier.size(20.dp))
                    }
                }
                task.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(top = gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                task.files.forEachIndexed { index, file ->
                    SettingsSegment(index + 1, count) {
                        DownloadFile(file.id, file.version, task.fileStatus(index), task.received(index), task.size(index))
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadHeader(task: ModDownload) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            val file = task.files.singleOrNull()
            val title = if (file?.id == task.root) "${task.root} ${file.version}" else task.root
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(task.gameName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when (task.status) {
            DownloadStatus.Running, DownloadStatus.Waiting -> IconButton(onClick = { ModDownloads.pause(task.id) }) {
                Icon(Icons.Default.Pause, Strings.keys.pause)
            }
            DownloadStatus.Installing -> LoadingIndicator(Modifier.size(32.dp))
            else -> {
                var confirmingDelete by rememberSaveable(task.id) { mutableStateOf(false) }
                if (confirmingDelete) {
                    AlertDialog(
                        onDismissRequest = { confirmingDelete = false },
                        title = { Text(Strings.delete) },
                        text = { Text(Strings.remote.confirmDelete(task.root)) },
                        confirmButton = {
                            TextButton(onClick = {
                                confirmingDelete = false
                                ModDownloads.remove(task.id)
                            }) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmingDelete = false }) { Text(Strings.cancel) }
                        }
                    )
                }
                IconButton(onClick = { confirmingDelete = true }) {
                    Icon(Icons.Outlined.Delete, Strings.delete, tint = MaterialTheme.colorScheme.error)
                }
                if (task.status != DownloadStatus.Complete) {
                    IconButton(onClick = { ModDownloads.resume(task.id) }) {
                        if (task.status == DownloadStatus.Failed) Icon(Icons.Default.Refresh, Strings.retry)
                        else Icon(Icons.Default.PlayArrow, Strings.remote.resume)
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadFile(name: String, version: String, status: DownloadStatus, bytes: Long, total: Long) {
    val icon = when (status) {
        DownloadStatus.Waiting -> Icons.Default.Schedule
        DownloadStatus.Running -> Icons.Default.Download
        DownloadStatus.Paused -> Icons.Default.Pause
        DownloadStatus.Installing -> Icons.Default.InstallMobile
        DownloadStatus.Failed -> Icons.Default.ErrorOutline
        DownloadStatus.Complete -> Icons.Default.CheckCircleOutline
    }
    val tint = when (status) {
        DownloadStatus.Failed -> MaterialTheme.colorScheme.error
        DownloadStatus.Waiting -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("$name $version", style = MaterialTheme.typography.titleSmall)
            DownloadProgress(status, bytes, total)
        }
    }
}

@Composable
private fun DownloadProgress(
    status: DownloadStatus,
    bytes: Long,
    total: Long,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val label = when (status) {
        DownloadStatus.Waiting -> Strings.remote.waiting
        DownloadStatus.Running -> Strings.remote.running
        DownloadStatus.Paused -> Strings.remote.paused
        DownloadStatus.Installing -> Strings.remote.installing
        DownloadStatus.Failed -> Strings.update.statusFailed
        DownloadStatus.Complete -> Strings.update.statusCompleted
    }
    val context = LocalContext.current
    val received = Formatter.formatShortFileSize(context, bytes)
    val size = if (total > bytes) "$received / ${Formatter.formatShortFileSize(context, total)}" else received
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
            color = if (status == DownloadStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        Text(size, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        trailing()
    }
    if (total <= 0 && status == DownloadStatus.Running) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        val fraction = when {
            status == DownloadStatus.Complete -> 1f
            total > 0 -> (bytes.toFloat() / total).coerceIn(0f, 1f)
            else -> 0f
        }
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
    }
}
