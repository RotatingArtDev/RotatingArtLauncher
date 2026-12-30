package com.app.ralaunch.ui.screen

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.PaneBottomPadding
import com.app.ralaunch.ui.component.Pane
import com.app.ralaunch.ui.controls.layouts.LayoutPreviewSheet
import com.app.ralaunch.utils.controls.ControlPackManager
import com.app.ralaunch.utils.controls.StorePack
import com.app.ralaunch.utils.controls.fetchStorePacks
import com.app.ralaunch.utils.controls.install
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import timber.log.Timber

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ControlStoreScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed by ControlPackManager.packs.collectAsStateWithLifecycle(ControlPackManager.currentPacks)
    val versions = remember(installed) { installed.associate { it.id to it.versionCode } }
    var packs by remember { mutableStateOf(emptyList<StorePack>()) }
    var game by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val games = remember(packs) { packs.map { it.gameId }.distinct().sorted() }
    val pullState = rememberPullToRefreshState()
    var loading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<StorePack?>(null) }
    var download by remember { mutableStateOf<Job?>(null) }
    var installFailed by remember { mutableStateOf(false) }

    LaunchedEffect(loading) {
        if (!loading) return@LaunchedEffect
        loadFailed = false
        try {
            packs = fetchStorePacks()
            if (packs.none { it.gameId == game }) game = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Cannot load control store")
            loadFailed = true
        } finally {
            loading = false
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Pane(
            modifier = Modifier.pullToRefresh(
                isRefreshing = loading,
                state = pullState,
                onRefresh = { loading = true }
            ),
            title = Strings.store.title,
            searchHint = Strings.store.search,
            query = query,
            onQueryChange = { query = it },
            onBack = onBack,
            belowSearch = {
                if (games.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (id in listOf(null) + games) {
                            val active = game == id
                            FilterChip(
                                selected = active,
                                onClick = { game = id },
                                label = { Text(if (id == null) Strings.store.allGames else gameTitle(id)) },
                                leadingIcon = if (active) {
                                    { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                                } else null
                            )
                        }
                    }
                }
            },
            actions = {
                IconButton(enabled = !loading, onClick = { loading = true }) {
                    Icon(Icons.Default.Refresh, Strings.store.refresh)
                }
            }
        ) {
            val term = query.trim()
            val results = packs.filter { pack ->
                (game == null || pack.gameId == game) &&
                    (term.isEmpty() || pack.matches(term) || gameTitle(pack.gameId).contains(term, ignoreCase = true))
            }
            Box(Modifier.fillMaxSize()) {
                key(game) {
                    StoreList(
                        packs = results,
                        versions = versions,
                        emptyMessage = when {
                            loading || results.isNotEmpty() -> null
                            packs.isEmpty() -> Strings.store.empty
                            else -> Strings.nav.noMatches
                        },
                        onRetry = if (loadFailed) ({ loading = true }) else null
                    ) {
                        installFailed = false
                        selected = it
                    }
                }
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullState,
                    isRefreshing = loading,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }

    selected?.let { pack ->
        val local = versions[pack.id]
        val update = local != null && local < pack.versionCode
        val dismiss = {
            download?.cancel()
            download = null
            selected = null
        }
        LayoutPreviewSheet(
            title = pack.name,
            subtitle = pack.subtitle(),
            tags = pack.tags,
            description = pack.description,
            onDismiss = dismiss,
            preview = { padding ->
                val url = pack.previewUrl
                if (url == null) {
                    Text(Strings.layouts.noPreview, Modifier.align(Alignment.CenterHorizontally),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    SubcomposeAsyncImage(
                        model = url,
                        contentDescription = Strings.layouts.previewImage,
                        modifier = Modifier.padding(horizontal = padding).fillMaxWidth().aspectRatio(2f)
                            .clip(MaterialTheme.shapes.large),
                        contentScale = ContentScale.Fit,
                        loading = { Box(contentAlignment = Alignment.Center) { LoadingIndicator() } },
                        error = { Box(contentAlignment = Alignment.Center) { Text(Strings.layouts.noPreview) } }
                    )
                }
            }
        ) {
            if (update) Text(Strings.store.replace, color = MaterialTheme.colorScheme.error)
            if (installFailed) Text(Strings.store.failed, color = MaterialTheme.colorScheme.error)
            val button = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            if (download != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                OutlinedButton(onClick = dismiss, modifier = button) { Text(Strings.cancel) }
            } else if (local != null && !update) {
                FilledTonalButton(onClick = dismiss, modifier = button) {
                    Icon(Icons.Default.CheckCircle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(Strings.store.installed)
                }
            } else {
                Button(modifier = button, onClick = {
                    installFailed = false
                    download = scope.launch {
                        try {
                            pack.install(context.cacheDir.toPath(), replace = update)
                            selected = null
                            Toast.makeText(context, Strings.layouts.importSuccess(pack.name), Toast.LENGTH_SHORT).show()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.w(e, "Cannot install %s", pack.id)
                            installFailed = true
                        } finally {
                            if (download == coroutineContext[Job]) download = null
                        }
                    }
                }) {
                    Icon(if (update) Icons.Default.SystemUpdateAlt else Icons.Default.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(if (update) Strings.store.update else Strings.store.install)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StoreList(
    packs: List<StorePack>,
    versions: Map<String, Int>,
    emptyMessage: String?,
    onRetry: (() -> Unit)?,
    onSelect: (StorePack) -> Unit
) {
    val colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaneBottomPadding,
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        if (onRetry != null || emptyMessage != null) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (onRetry != null) {
                        Text(Strings.store.loadFailed, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = onRetry) { Text(Strings.retry) }
                    } else if (emptyMessage != null) {
                        Text(emptyMessage, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        itemsIndexed(packs, key = { _, pack -> pack.id }) { index, pack ->
            val local = versions[pack.id]
            SegmentedListItem(
                selected = false,
                onClick = { onSelect(pack) },
                shapes = ListItemDefaults.segmentedShapes(index, packs.size),
                colors = colors,
                trailingContent = {
                    val (icon, label) = when {
                        local == null -> Icons.Default.Download to Strings.store.install
                        local < pack.versionCode -> Icons.Default.SystemUpdateAlt to Strings.store.update
                        else -> Icons.Default.CheckCircle to Strings.store.installed
                    }
                    Icon(icon, label, tint = MaterialTheme.colorScheme.primary)
                },
                supportingContent = { Text(pack.subtitle(), maxLines = 2, overflow = TextOverflow.Ellipsis) }
            ) {
                Text(pack.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun gameTitle(id: String): String = when (id) {
    "Terraria" -> Strings.installer.gameTitles.terraria
    "Celeste" -> Strings.installer.gameTitles.celeste
    "StardewValley" -> Strings.installer.gameTitles.stardewValley
    else -> id
}

@Composable
private fun StorePack.subtitle(): String = listOf(gameTitle(gameId), author, "v$version", Formatter.formatShortFileSize(LocalContext.current, fileSize))
    .filter { it.isNotBlank() }.joinToString(" · ")
