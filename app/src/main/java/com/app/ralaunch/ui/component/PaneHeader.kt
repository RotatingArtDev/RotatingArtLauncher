package com.app.ralaunch.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.ralaunch.strings.StringsResource.Strings
import kotlin.math.roundToInt

internal val PaneSidePadding = 16.dp
internal val PaneBottomPadding = PaddingValues(bottom = 12.dp)

private val SearchFieldHeight = 45.dp
private val SearchPadding = 16.dp

// Outside the app bar connection: hide search first on the way up, reveal it last on the way down.
private class SearchScroll(expanded: MutableFloatState, private val height: Float) : NestedScrollConnection {
    var fraction by expanded
        private set
    private var expanding = false

    private fun move(dy: Float): Offset {
        val old = fraction
        fraction = (old + dy / height).coerceIn(0f, 1f)
        if (old != fraction) expanding = dy > 0f
        return Offset(0f, (fraction - old) * height)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource) = move(available.y.coerceAtMost(0f))

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        move(available.y.coerceAtLeast(0f))

    suspend fun settle(target: Float, velocity: Float = 0f) {
        animate(fraction, target, initialVelocity = velocity / height) { value, _ ->
            fraction = value.coerceIn(0f, 1f)
        }
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (available.y >= 0f || fraction == 0f) return Velocity.Zero
        settle(0f, available.y)
        return Velocity(0f, available.y)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        if (fraction == 1f || (fraction == 0f && available.y <= 0f)) return Velocity.Zero
        settle(if (expanding || available.y > 0f) 1f else 0f, available.y)
        return Velocity(0f, available.y)
    }
}

@Composable
internal fun <T> SearchablePane(
    title: String,
    hint: String,
    items: List<T>,
    matches: (T, String) -> Boolean,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable (List<T>) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val term = query.trim()
    val results = if (term.isEmpty()) items else items.filter { matches(it, term) }
    Pane(title, modifier, onBack = onBack, actions = actions, searchHint = hint,
        query = query, onQueryChange = { query = it }) {
        if (term.isNotEmpty() && results.isEmpty() && items.isNotEmpty()) {
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), Alignment.TopCenter) {
                Text(Strings.nav.noMatches, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else content(results)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Pane(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backEnabled: Boolean = true,
    actions: (@Composable RowScope.() -> Unit)? = null,
    searchHint: String? = null,
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    belowSearch: (@Composable () -> Unit)? = null,
    onSearch: (() -> Unit)? = null,
    sidePadding: Dp = PaneSidePadding,
    content: @Composable ColumnScope.() -> Unit
) {
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val fraction = rememberSaveable { mutableFloatStateOf(1f) }
    val bottomPadding = if (belowSearch == null) SearchPadding else 0.dp
    val height = with(LocalDensity.current) { (SearchFieldHeight + SearchPadding + bottomPadding).toPx() }
    val search = remember(height, searchHint) { searchHint?.let { SearchScroll(fraction, height) } }
    // A page can leave composition while its fling is settling. Restore a complete stop.
    LaunchedEffect(behavior.state) {
        val bar = behavior.state
        if (bar.collapsedFraction > 0f && bar.collapsedFraction < 1f) {
            bar.heightOffset = if (bar.collapsedFraction >= 0.5f) bar.heightOffsetLimit else 0f
        }
        fraction.floatValue = fraction.floatValue.roundToInt().toFloat()
    }
    val requester = remember { FocusRequester() }
    var opening by remember { mutableStateOf(false) }
    val collapsed by remember(search) { derivedStateOf { search != null && search.fraction <= 0.01f } }
    Column(
        modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.ime.only(WindowInsetsSides.Bottom))
            .then(if (search != null) Modifier.nestedScroll(search) else Modifier)
            .nestedScroll(behavior.nestedScrollConnection)
    ) {
        val background = MaterialTheme.colorScheme.surfaceContainer
        LargeFlexibleTopAppBar(
            title = {
                Text(
                    title,
                    Modifier.semantics { heading() },
                    autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = LocalTextStyle.current.fontSize),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                if (onBack != null) IconButton(onClick = onBack, enabled = backEnabled) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, Strings.back)
                }
            },
            actions = {
                if (searchHint != null) {
                    AnimatedVisibility(visible = collapsed, enter = fadeIn(), exit = fadeOut()) {
                        IconButton(onClick = { opening = true }) {
                            Icon(Icons.Outlined.Search, searchHint,
                                tint = if (query.isEmpty()) LocalContentColor.current else MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                actions?.invoke(this)
            },
            windowInsets = WindowInsets(left = 12.dp),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = background, scrolledContainerColor = background),
            scrollBehavior = behavior
        )
        if (search != null && searchHint != null) {
            LaunchedEffect(opening) {
                if (opening) {
                    search.settle(1f)
                    requester.requestFocus()
                    opening = false
                }
            }
            if (!collapsed) {
                Box(Modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
                    val field = measurable.measure(constraints.copy(minHeight = 0))
                    val visible = (field.height * search.fraction).roundToInt()
                    layout(field.width, visible) { field.placeRelative(0, visible - field.height) }
                }.graphicsLayer { alpha = search.fraction }
                    .padding(start = SearchPadding, top = SearchPadding, end = SearchPadding, bottom = bottomPadding)) {
                    PaneSearchField(searchHint, query, onQueryChange, requester, onSearch)
                }
            }
            BackHandler(enabled = query.isNotEmpty()) { onQueryChange("") }
        }
        belowSearch?.invoke()
        Column(Modifier.fillMaxWidth().padding(horizontal = sidePadding), content = content)
    }
}

@Composable
private fun PaneSearchField(hint: String, query: String, onChange: (String) -> Unit, requester: FocusRequester, submit: (() -> Unit)?) {
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().height(SearchFieldHeight).background(colors.surfaceContainerHighest, SearchBarDefaults.inputFieldShape)
            .focusRequester(requester),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); submit?.invoke() }),
        decorationBox = { input ->
            Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (submit == null) Icon(Icons.Outlined.Search, null)
                else IconButton(onClick = { focus.clearFocus(); submit() }) { Icon(Icons.Outlined.Search, hint) }
                Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    if (query.isEmpty()) Text(hint, color = colors.onSurfaceVariant, maxLines = 1)
                    input()
                }
                if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Outlined.Close, Strings.nav.clearSearch)
                }
            }
        }
    )
}
