package com.app.ralaunch.ui.screen

import android.text.Html
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.PaneSidePadding
import com.app.ralaunch.ui.component.PreviewPager
import com.app.ralaunch.utils.mods.*
import java.text.NumberFormat

@Composable
internal fun ModCover(info: ModInfo?) {
    Box(Modifier.size(64.dp, 56.dp).clip(MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Extension, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        val cover = info?.screenshots?.firstOrNull()
        var url by remember(info?.thumbnail, cover) { mutableStateOf(info?.thumbnail ?: cover) }
        if (url != null) AsyncImage(model = url, contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            onError = { if (url != cover) url = cover })
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ModGallery(pictures: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PreviewPager(pictures.size, PaneSidePadding) { index, modifier ->
            SubcomposeAsyncImage(
                model = pictures[index],
                contentDescription = "${Strings.remote.screenshots} ${index + 1}",
                modifier = modifier,
                contentScale = ContentScale.Fit,
                loading = { Box(contentAlignment = Alignment.Center) { LoadingIndicator() } },
                error = { Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.BrokenImage, null, tint = Color.White) } }
            )
        }
    }
}

@Composable
internal fun ModByline(info: ModInfo) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val style = MaterialTheme.typography.labelMedium
        if (info.author.isNotBlank()) {
            Text(info.author, Modifier.weight(1f, fill = false), style = style, maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.primary)
        }
        info.downloads?.let { count ->
            Icon(Icons.Default.Download, Strings.remote.downloads, Modifier.size(14.dp))
            Text(NumberFormat.getIntegerInstance().format(count), style = style)
        }
    }
}

// Render text only: no WebView, remote inline resources, or untrusted link handlers.
@Composable
private fun plainText(html: String): String {
    val text by produceState("", html) {
        value = withContext(Dispatchers.Default) {
            Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString().replace("\uFFFC", "").trim()
        }
    }
    return text
}

@Composable
internal fun ModDescription(info: ModInfo) {
    val uriHandler = LocalUriHandler.current
    val text = plainText(info.descriptionHtml)
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (text.isNotBlank() || info.summary.isNotBlank()) Text(Strings.remote.description, style = MaterialTheme.typography.titleMedium)
        if (info.summary.isNotBlank() && !text.startsWith(info.summary, ignoreCase = true)) Text(info.summary, style = MaterialTheme.typography.titleSmall)
        if (text.isNotBlank()) SelectionContainer { Text(text, style = MaterialTheme.typography.bodyMedium) }
        info.pageUrl?.let { url ->
            TextButton(onClick = { runCatching { uriHandler.openUri(url) } }) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(Strings.remote.sourcePage)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DependencyRow(
    dep: ModDependency,
    shapes: ListItemShapes,
    colors: ListItemColors,
    onView: ((String) -> Unit)? = null,
    download: RemoteMod? = null,
    showStatus: Boolean = true
) {
    val issue = showStatus && dep.hasIssue && download == null
    val status = when {
        download != null -> if (dep.status == DependencyStatus.Missing) Strings.remote.download else Strings.remote.update
        !showStatus -> null
        dep.status == DependencyStatus.Available -> Strings.mods.available
        dep.status == DependencyStatus.BuiltIn -> Strings.mods.builtIn
        dep.status == DependencyStatus.Missing -> Strings.mods.missing
        dep.status == DependencyStatus.Disabled -> Strings.mods.disabled
        else -> Strings.mods.incompatible
    }
    val icon = when {
        download != null -> Icons.Default.Download
        issue -> Icons.Outlined.WarningAmber
        dep.status == DependencyStatus.Available -> Icons.Outlined.CheckCircle
        dep.status == DependencyStatus.BuiltIn -> Icons.Outlined.Extension
        else -> Icons.Outlined.Info
    }
    val tint = when {
        issue -> MaterialTheme.colorScheme.error
        download != null -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val type = if (dep.optional) Strings.mods.optional else Strings.mods.required
    SegmentedListItem(
        shapes = shapes,
        colors = colors,
        leadingContent = { Icon(icon, null, tint = tint) },
        trailingContent = {
            if (onView != null && (dep.status == DependencyStatus.Missing || dep.status == DependencyStatus.Incompatible)) {
                IconButton(onClick = { onView(dep.name) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "${Strings.remote.view} ${dep.name}")
                }
            } else if (download != null && download.size > 0) {
                Text(Formatter.formatShortFileSize(LocalContext.current, download.size))
            }
        },
        supportingContent = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(type)
                if (status != null) {
                    val version = download?.version?.takeUnless { it == dep.version }
                    Text(listOfNotNull(status, version).joinToString(" "), color = tint)
                }
            }
        }
    ) { Text(listOfNotNull(dep.name, dep.version).joinToString(" ")) }
}
