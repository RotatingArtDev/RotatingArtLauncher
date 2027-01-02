package com.app.ralaunch.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.app.ralaunch.strings.StringsResource.Strings
import kotlinx.coroutines.launch
import kotlin.math.abs

/*******************************************************************************
 * RotatingArtLauncher - MainScreen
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

enum class MainTab { Games, ImportGame, Controls, RemoteMods, Settings }

internal fun shouldFadeBetweenTabs(source: Int, target: Int): Boolean =
    abs(target - source) > 2

private data class TabDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun MainScreen(modifier: Modifier = Modifier, startTab: MainTab = MainTab.Games) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = MainRoute.Home,
        modifier = modifier.fillMaxSize(),
        enterTransition = { slideIntoContainer(SlideDirection.Start, tween(PageSlideMillis)) },
        exitTransition = { slideOutOfContainer(SlideDirection.Start, tween(PageSlideMillis)) },
        popEnterTransition = { slideIntoContainer(SlideDirection.End, tween(PageSlideMillis)) },
        popExitTransition = { slideOutOfContainer(SlideDirection.End, tween(PageSlideMillis)) }
    ) { mainGraph(navController, startTab) }
}

// Focusing a search field may scroll its contents, but should never select another tab.
private object KeepPageOnFocus : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MainPager(
    startTab: MainTab,
    onLocalMods: (String) -> Unit,
    onModDetails: (loader: String, module: String, gameId: String?) -> Unit,
    onModDownloads: () -> Unit,
    onEditGame: (String) -> Unit,
    onUpdateModLoader: (String) -> Unit,
    onControlStore: () -> Unit,
    onEditLayout: (String) -> Unit,
    onAnnouncements: () -> Unit,
    onOpenSettings: (SettingsPage) -> Unit
) {
    val tabs = MainTab.entries
    val pager = rememberPagerState(initialPage = startTab.ordinal) { tabs.size }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val motion = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    var pageAlpha by remember { mutableFloatStateOf(1f) }

    fun select(tab: MainTab) {
        scope.launch {
            val target = tab.ordinal
            pager.scroll(MutatePriority.PreventUserInput) {
                with(pager) { updateTargetPage(target) }
                if (shouldFadeBetweenTabs(pager.currentPage, target)) {
                    val fade = tween<Float>(PageSlideMillis / 2)
                    try {
                        animate(1f, 0f, animationSpec = fade) { value, _ -> pageAlpha = value }
                        with(pager) { updateCurrentPage(target) }
                        animate(0f, 1f, animationSpec = fade) { value, _ -> pageAlpha = value }
                    } finally {
                        pageAlpha = 1f
                    }
                } else {
                    val distance = pager.getOffsetDistanceInPages(target) * pager.layoutInfo.pageSize
                    var moved = 0f
                    animate(0f, distance, animationSpec = motion) { value, _ -> moved += scrollBy(value - moved) }
                    with(pager) { updateCurrentPage(target) }
                }
            }
        }
    }
    BackHandler(enabled = pager.currentPage != startTab.ordinal) { select(startTab) }
    LaunchedEffect(pager.currentPage) { focus.clearFocus() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                windowInsets = WindowInsets(0),
                tonalElevation = 0.dp
            ) {
                tabs.forEach { route ->
                    val tab = when (route) {
                        MainTab.Games -> TabDestination(Strings.nav.gamesTab, Icons.Filled.Gamepad, Icons.Outlined.Gamepad)
                        MainTab.ImportGame -> TabDestination(Strings.nav.importTab, Icons.Filled.Download, Icons.Outlined.Download)
                        MainTab.Controls -> TabDestination(Strings.nav.controlsTab, Icons.Filled.Tune, Icons.Outlined.Tune)
                        MainTab.RemoteMods -> TabDestination(Strings.remote.tab, Icons.Filled.Extension, Icons.Outlined.Extension)
                        MainTab.Settings -> TabDestination(Strings.nav.settings, Icons.Filled.Settings, Icons.Outlined.Settings)
                    }
                    val selected = pager.targetPage == route.ordinal
                    NavigationBarItem(
                        selected = selected,
                        onClick = { if (!selected) select(route) },
                        icon = {
                            Icon(if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = if (selected) null else tab.label)
                        },
                        label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        alwaysShowLabel = false,
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }
    ) { padding ->
        val pageScrollSpec = LocalBringIntoViewSpec.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides KeepPageOnFocus) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                    .graphicsLayer { alpha = pageAlpha }
            ) { page ->
                CompositionLocalProvider(LocalBringIntoViewSpec provides pageScrollSpec) {
                    when (tabs[page]) {
                        MainTab.Games -> GameListScreen(
                            onLocalMods, onEditGame, onUpdateModLoader, onAnnouncements, onImport = { select(MainTab.ImportGame) }
                        )
                        MainTab.ImportGame -> GameInstallScreen()
                        MainTab.Controls -> ControlsScreen(onControlStore, onEditLayout)
                        MainTab.RemoteMods -> RemoteModsScreen(onDetails = onModDetails, onDownloads = onModDownloads)
                        MainTab.Settings -> SettingsScreen(onOpen = onOpenSettings)
                    }
                }
            }
        }
    }
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
fun PreviewMainScreen() {
    MainScreen()
}
