@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.app.ralaunch.ui.screen

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.app.ralaunch.models.GameItem
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.DetailSheet
import com.app.ralaunch.ui.component.Pane
import com.app.ralaunch.ui.component.PaneSidePadding
import com.app.ralaunch.ui.component.SettingsSegment
import com.app.ralaunch.utils.mods.*
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

private data class BrowserRow(val mods: List<RemoteMod>, val info: ModInfo? = null)

@Composable
private fun <T> BrowserMenu(value: T, options: List<T>, label: (T) -> String, select: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AssistChip(onClick = { expanded = true }, label = {
            Text(label(value), Modifier.widthIn(max = 160.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }, trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) })
        DropdownMenu(expanded, { expanded = false }) {
            for (option in options) DropdownMenuItem(text = { Text(label(option)) }, onClick = {
                expanded = false
                if (option != value) select(option)
            })
        }
    }
}

@Composable
internal fun RemoteModsScreen(onDetails: (String, String, String?) -> Unit, onDownloads: () -> Unit) {
    val loaders = ModManager.sources.keys
    var loader by rememberSaveable { mutableStateOf(loaders.first()) }
    val model = viewModel(key = "catalog:$loader") { RemoteModsViewModel(loader, null) }
    val state by model.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var updates by rememberSaveable(loader) { mutableStateOf(false) }
    val local = remember(state.local) { state.local.orEmpty().flatMap { it.modules }.associateBy { it.name } }
    var number by rememberSaveable(loader) { mutableIntStateOf(0) }
    var sort by rememberSaveable(loader) { mutableStateOf(ModSort.Latest) }
    var categoryId by rememberSaveable(loader) { mutableStateOf<String?>(null) }
    var subId by rememberSaveable(loader) { mutableStateOf<String?>(null) }
    val category = state.categories.find { it.id == categoryId && it.subId == subId }
    var submitted by rememberSaveable { mutableStateOf("") }
    val online = !updates && model.source.metadata != null
    LaunchedEffect(query, online) {
        if (online && query.trim() != submitted) {
            kotlinx.coroutines.delay(500)
            submitted = query.trim()
        }
    }
    val term = if (online) submitted else query.trim()
    val page = when {
        !online -> null
        term.isNotEmpty() -> ModPage(query = term)
        else -> ModPage(number, sort, category)
    }
    LaunchedEffect(model, page) { model.browse(page) }
    val byFile = remember(state.catalog) { state.catalog.values.groupBy { model.source.metadata?.fileId(it) } }
    val results = remember(state.catalog, state.listings, state.page, local, page, updates, term) {
        if (page != null) state.listings.takeIf { state.page == page }.orEmpty().map { listing ->
            BrowserRow(listing.fileIds.flatMap { byFile[it].orEmpty() }.distinctBy { it.id }, listing.info)
        } else state.catalog.values.filter { mod ->
            mod.id.contains(term, true) && (!updates || local[mod.id]?.let {
                model.source.newer(mod.version, it.version)
            } == true)
        }.map { BrowserRow(listOf(it)) }
    }
    val paging = page != null && (page != state.page || state.paging)
    val refreshing = state.loading || paging || (updates && state.scanning)
    val pullState = rememberPullToRefreshState()
    var selected by remember(page, results) { mutableStateOf<BrowserRow?>(null) }
    fun open(mod: RemoteMod) { onDetails(loader, mod.id, state.game?.id) }
    selected?.let { row ->
        DetailSheet(row.info?.title.orEmpty(), row.info?.author, onDismiss = { selected = null }) { padding ->
            if (row.mods.isEmpty()) {
                Text(Strings.remote.notFound, Modifier.padding(horizontal = padding))
                row.info?.let { ModDescription(it) }
            } else {
                Column(Modifier.padding(horizontal = padding), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    row.mods.forEachIndexed { index, mod ->
                        SegmentedListItem(
                            onClick = { selected = null; open(mod) },
                            shapes = ListItemDefaults.segmentedShapes(index, row.mods.size),
                            colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            supportingContent = {
                                val installed = local[mod.id]
                                val status = when {
                                    installed == null -> null
                                    model.source.newer(mod.version, installed.version) -> Strings.remote.updates
                                    else -> Strings.remote.installed
                                }
                                Text(listOfNotNull(mod.subtitle(), status).joinToString(" · "))
                            },
                            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
                        ) { Text(mod.id) }
                    }
                }
            }
        }
    }
    Pane(
        title = Strings.remote.title,
        modifier = Modifier.pullToRefresh(refreshing, pullState, onRefresh = { model.refresh(page) }),
        actions = { DownloadsButton(onDownloads) },
        query = query, searchHint = Strings.remote.search,
        onQueryChange = { query = it; if (it.isBlank()) submitted = "" },
        onSearch = if (online) ({ submitted = query.trim() }) else null,
        belowSearch = {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (loaders.size > 1) BrowserMenu(loader, loaders.toList(), { it }) { loader = it }
                if (state.games.size > 1 || state.game == null && state.games.isNotEmpty()) GamePicker(state, model::select)
                if (page != null && term.isEmpty()) {
                    BrowserMenu(sort.takeIf { number > 0 }, listOf(null) + ModSort.entries, { option ->
                        when (option) {
                            null -> Strings.remote.featured
                            ModSort.Latest -> Strings.remote.latest
                            ModSort.Updated -> Strings.remote.updated
                            ModSort.Downloads -> Strings.remote.mostDownloaded
                            ModSort.Views -> Strings.remote.mostViewed
                            ModSort.Likes -> Strings.remote.mostLiked
                        }
                    }) {
                        sort = it ?: ModSort.Latest
                        number = if (it == null) 0 else 1
                        if (it == null) { categoryId = null; subId = null }
                    }
                    BrowserMenu(category, listOf(null) + state.categories, { it?.label ?: Strings.remote.allCategories }) {
                        categoryId = it?.id
                        subId = it?.subId
                        number = 1
                    }
                }
                if (updates || local.isNotEmpty()) FilterChip(
                    selected = updates, onClick = { updates = !updates; submitted = query.trim() },
                    label = { Text(Strings.remote.updates) },
                    leadingIcon = if (updates) ({ Icon(Icons.Default.Check, null, Modifier.size(18.dp)) }) else null
                )
            }
        }
    ) {
        Box(Modifier.fillMaxSize()) {
            key(loader, page, term, updates) {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                    contentPadding = PaddingValues(bottom = 12.dp)) {
                    if (state.failed || page != null && state.pageFailed || state.localFailed) {
                        item {
                            val error = when {
                                state.failed -> Strings.remote.failed
                                state.localFailed -> Strings.mods.failed
                                else -> Strings.remote.pageFailed
                            }
                            RetryRow(error) { model.refresh(page) }
                        }
                    } else if (results.isEmpty() && !refreshing) {
                        item {
                            Box(Modifier.fillParentMaxHeight(0.6f).fillMaxWidth(), Alignment.Center) {
                                Text(Strings.nav.noMatches, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    itemsIndexed(results) { index, row ->
                        SettingsSegment(index, results.size) {
                            BrowserItem(row, local, model.source, enabled = !state.loading || row.mods.isNotEmpty()) {
                                if (row.mods.size == 1) open(row.mods.single()) else selected = row
                            }
                        }
                    }
                    if (page != null && term.isEmpty() && (page.hasPrevious || results.isNotEmpty())) item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { number-- }, enabled = !paging && page.hasPrevious) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, Strings.remote.previousPage)
                            }
                            Text(if (number == 0) Strings.remote.featured else "${Strings.remote.page} $number")
                            IconButton(onClick = { number++ }, enabled = !paging && page.hasNext && results.isNotEmpty()) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, Strings.remote.nextPage)
                            }
                        }
                    }
                }
            }
            PullToRefreshDefaults.LoadingIndicator(state = pullState, isRefreshing = refreshing, modifier = Modifier.align(Alignment.TopCenter))
        }
    }
}

@Composable
private fun BrowserItem(
    row: BrowserRow,
    local: Map<String, ModModule>,
    source: RemoteSource,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val single = row.mods.singleOrNull()
    val installed = row.mods.filter { it.id in local }
    val update = installed.any { source.newer(it.version, local.getValue(it.id).version) }
    val subtitle = when {
        update && single != null -> "${local.getValue(single.id).version} → ${single.subtitle()}"
        update -> Strings.remote.updates
        installed.isNotEmpty() -> listOfNotNull(single?.subtitle(), Strings.remote.installed).joinToString(" · ")
        else -> single?.subtitle()
    }
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ModCover(row.info)
        Column(Modifier.weight(1f)) {
            Text(row.info?.title?.ifBlank { null } ?: row.mods.firstOrNull()?.id.orEmpty(),
                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (row.info != null) ModByline(row.info)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = if (installed.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
    }
}

@Composable
private fun DownloadsButton(onClick: () -> Unit) {
    val downloads by ModDownloads.downloads.collectAsStateWithLifecycle()
    val pending = downloads.count { it.status != DownloadStatus.Complete }
    IconButton(onClick = onClick) {
        BadgedBox(badge = { if (pending > 0) Badge { Text(pending.toString()) } }) {
            Icon(Icons.Default.Downloading, Strings.remote.downloads)
        }
    }
}

@Composable
private fun RetryRow(message: String, retry: () -> Unit) {
    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
        TextButton(onClick = retry) { Text(Strings.retry) }
    }
}

@Composable
private fun GamePicker(state: RemoteModsState, select: (GameItem) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AssistChip(onClick = { expanded = true }, label = {
            Text(state.game?.displayedName ?: Strings.remote.target, Modifier.widthIn(max = 210.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }, leadingIcon = { Icon(Icons.Default.Gamepad, null) }, trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) })
        DropdownMenu(expanded, { expanded = false }) {
            state.games.forEach { game ->
                DropdownMenuItem(text = {
                    Column {
                        Text(game.displayedName)
                        if (state.games.count { it.displayedName == game.displayedName } > 1) {
                            Text(game.id, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }, onClick = { select(game); expanded = false })
            }
        }
    }
}

@Composable
private fun RemoteMod.subtitle(): String = if (size > 0) "$version  ·  ${Formatter.formatShortFileSize(LocalContext.current, size)}" else version

@Composable
internal fun RemoteModDetailsScreen(loader: String, module: String, gameId: String?, onDownloads: () -> Unit, onBack: () -> Unit) {
    val model = viewModel { RemoteModsViewModel(loader, gameId) }
    val state by model.state.collectAsStateWithLifecycle()
    val mod = state.catalog[module]
    val game = state.game
    val info by produceState<ModInfo?>(null, mod?.url) {
        if (mod != null) model.detailInfo(mod).collect { value = it }
    }
    val title = info?.title?.ifBlank { null } ?: module
    val local = state.local.takeUnless { state.scanning }
    val plan = remember(mod, state.catalog, local) {
        if (mod != null && local != null) model.source.plan(mod, state.catalog, local) else null
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
        // Let the pager draw to both edges; only the cards are inset.
        Pane(title = title, onBack = onBack, sidePadding = 0.dp, actions = { DownloadsButton(onDownloads) }) {
            val cardModifier = Modifier.padding(horizontal = PaneSidePadding)
            if (state.failed) RetryRow(Strings.remote.failed) { model.load() }
            if (state.loading && mod == null) Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }
            if (mod == null) {
                if (!state.loading && !state.failed) Text(Strings.remote.notFound, Modifier.padding(16.dp))
                return@Pane
            }
            val current = local?.firstNotNullOfOrNull { pkg -> pkg.modules.find { it.name == module } }
            val dependencies = remember(mod, plan, local) { model.source.dependencyRows(mod, plan, local) }
            LazyColumn(contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Keep the first item stable when the preview arrives asynchronously.
                item(key = "install") {
                    info?.screenshots?.takeIf { it.isNotEmpty() }?.let { pictures ->
                        ModGallery(pictures)
                        Spacer(Modifier.height(12.dp))
                    }
                    SettingsSegment(0, 1, cardModifier) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ModIdentity(mod, info, current)
                            when {
                                state.games.isEmpty() -> Text(Strings.remote.noGame)
                                state.games.size > 1 || game == null -> GamePicker(state, model::select)
                                else -> ModDetail(Icons.Default.Gamepad, game.displayedName, Strings.remote.target, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (state.localFailed) RetryRow(Strings.mods.failed) { model.refresh(null) }
                            if (game != null && plan == null && !state.localFailed) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if (game != null && plan != null) {
                                if (plan.disabled.isNotEmpty()) Text("${Strings.mods.disabled}: ${plan.disabled.joinToString()}")
                                if (plan.unavailable.isNotEmpty()) {
                                    Text("${Strings.remote.unavailable}: ${plan.unavailable.joinToString()}", color = MaterialTheme.colorScheme.error)
                                } else if (plan.files.isEmpty()) {
                                    Text(Strings.remote.current, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                if (game != null && plan != null && plan.unavailable.isEmpty() && plan.files.isNotEmpty()) {
                    item(key = "download") {
                        InstallButton(mod, game, plan, current != null, onDownloads, cardModifier) { model.download(mod, game, plan) }
                    }
                }
                if (dependencies.isNotEmpty()) {
                    item(key = "dependencies") {
                        var expanded by rememberSaveable(mod.id, game?.id) { mutableStateOf(false) }
                        DependencyList(dependencies, modifier = cardModifier, showStatus = local != null, expanded = expanded,
                            onToggle = { expanded = !expanded })
                    }
                }
                info?.takeIf { it.descriptionHtml.isNotBlank() || it.summary.isNotBlank() || it.pageUrl != null }?.let { data ->
                    item(key = "description") {
                        SettingsSegment(0, 1, cardModifier) { ModDescription(data) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModIdentity(mod: RemoteMod, info: ModInfo?, current: ModModule?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(mod.id, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (mod.version.isNotBlank()) {
                val version = if (mod.version.first().isDigit()) "v${mod.version}" else mod.version
                ModDetail(Icons.Default.Sell, version, modifier = Modifier.widthIn(max = 140.dp),
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        if (info != null) {
            if (info.author.isNotBlank()) {
                ModDetail(Icons.Default.Person, info.author, style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
            }
            val updated = info.updatedSeconds?.takeIf { it > 0 }
            if (info.downloads != null || updated != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    info.downloads?.let { count ->
                        ModDetail(Icons.Default.Download, NumberFormat.getIntegerInstance().format(count), Strings.remote.downloads)
                    }
                    updated?.let { time ->
                        ModDetail(Icons.Default.Update, DateFormat.getDateInstance().format(Date(time * 1000)), Strings.remote.updated)
                    }
                }
            }
        }
        if (current?.version != null && current.version != mod.version) {
            ModDetail(Icons.Default.CheckCircle, "${Strings.remote.installed} ${current.version}")
        }
    }
}

@Composable
private fun ModDetail(
    icon: ImageVector,
    label: String,
    description: String? = null,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, description, Modifier.size(16.dp), tint = color)
        Text(label, style = style, color = color)
    }
}

@Composable
private fun DependencyList(
    dependencies: List<DependencyEntry>,
    modifier: Modifier,
    showStatus: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright)
    val count = dependencies.size + 1
    Column(modifier) {
        SegmentedListItem(
            onClick = onToggle,
            shapes = ListItemDefaults.segmentedShapes(0, if (expanded) count else 1),
            colors = colors,
            leadingContent = { Icon(Icons.Default.AccountTree, null, tint = MaterialTheme.colorScheme.primary) },
            trailingContent = {
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    if (expanded) Strings.crash.collapse else Strings.crash.expand)
            }
        ) { Text(Strings.mods.dependencies, style = MaterialTheme.typography.titleMedium) }
        AnimatedVisibility(expanded) {
            val gap = ListItemDefaults.SegmentedGap
            Column(Modifier.padding(top = gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                dependencies.forEachIndexed { index, row ->
                    DependencyRow(row.dependency, ListItemDefaults.segmentedShapes(index + 1, count), colors,
                        download = row.download, showStatus = showStatus || row.dependency.status == DependencyStatus.BuiltIn)
                }
            }
        }
    }
}

@Composable
private fun InstallButton(
    mod: RemoteMod,
    game: GameItem,
    plan: ModPlan,
    installed: Boolean,
    onDownloads: () -> Unit,
    modifier: Modifier,
    download: () -> Unit
) {
    val downloads by ModDownloads.downloads.collectAsStateWithLifecycle()
    val queued = downloads.any { it.gameId == game.id && it.root == mod.id && it.status != DownloadStatus.Complete }
    val dependenciesOnly = plan.files.none { it.url == mod.url }
    val action = when {
        queued -> Strings.remote.downloads
        dependenciesOnly -> Strings.remote.downloadDependencies
        installed -> Strings.remote.update
        else -> Strings.remote.download
    }
    val label = if (!queued && plan.files.all { it.size > 0 }) {
        val size = Formatter.formatShortFileSize(LocalContext.current, plan.files.sumOf { it.size })
        "$action · $size"
    } else action
    Button(
        onClick = { if (!queued) download(); onDownloads() },
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shapes = ButtonDefaults.shapes(),
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
    ) {
        Icon(if (queued) Icons.Default.Downloading else Icons.Default.Download, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(label)
    }
}

internal data class DependencyEntry(val dependency: ModDependency, val download: RemoteMod?)

// Keep declared optional/built-in dependencies and include indirect packages from the actual install plan.
internal fun RemoteSource.dependencyRows(root: RemoteMod, plan: ModPlan?, local: List<LocalMod>?): List<DependencyEntry> {
    val files = plan?.files.orEmpty().filterNot { it.url == root.url }.associateBy { it.id }
    val declared = root.dependencies.associateBy { it.name }
    val names = files.keys + declared.keys + plan?.unavailable.orEmpty() + plan?.disabled.orEmpty() - root.id
    val installed = local.orEmpty().flatMap { it.modules }.mapTo(mutableSetOf()) { it.name }
    val enabled = local.orEmpty().filter { it.enabled }.flatMap { it.modules }.groupBy { it.name }
    return names.map { name ->
        val file = files[name]
        val dep = declared[name] ?: ModDependency(name, null)
        val status = when {
            builtIn(name) -> DependencyStatus.BuiltIn
            name !in installed -> DependencyStatus.Missing
            name !in enabled -> DependencyStatus.Disabled
            enabled.getValue(name).any { satisfies(dep, it.version) } -> DependencyStatus.Available
            else -> DependencyStatus.Incompatible
        }
        DependencyEntry(dep.copy(status = status), file?.takeIf { plan?.unavailable.isNullOrEmpty() })
    }
}
