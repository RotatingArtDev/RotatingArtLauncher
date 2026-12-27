package com.app.ralaunch.ui.screen

import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

sealed interface MainRoute {
    sealed interface TopLevel : MainRoute

    @Serializable data object Games : TopLevel
    @Serializable data object ImportGame : TopLevel
    @Serializable data object Controls : TopLevel
    @Serializable data object Plugins : TopLevel
    @Serializable data object Announcements : TopLevel
    @Serializable data object Settings : TopLevel

    @Serializable data class EditGame(val gameId: String) : MainRoute
}

internal fun NavDestination.isSelected(route: MainRoute.TopLevel): Boolean =
    hierarchy.any { it.hasRoute(route::class) } ||
        (route == MainRoute.Games && hasRoute<MainRoute.EditGame>())

internal fun NavController.navigateToTopLevel(route: MainRoute.TopLevel) {
    val editingGame = currentDestination?.hasRoute<MainRoute.EditGame>() == true
    navigate(route) {
        popUpTo(graph.startDestinationId) {
            // 切换栏目后不再恢复编辑页。
            saveState = !editingGame
        }
        launchSingleTop = true
        // 起始页仍在栈底，恢复它关联的快照会重新打开之前弹出的栏目。
        restoreState = graph.findNode(graph.startDestinationId)?.hasRoute(route::class) != true
    }
}

internal fun NavGraphBuilder.mainGraph(navController: NavController) {
    composable<MainRoute.Games> {
        GameListScreen(onEditGame = { id -> navController.navigate(MainRoute.EditGame(id)) })
    }
    composable<MainRoute.EditGame> { entry ->
        GameEditScreen(
            gameId = entry.toRoute<MainRoute.EditGame>().gameId,
            onBack = {
                if (navController.currentBackStackEntry == entry) navController.popBackStack()
            }
        )
    }
    composable<MainRoute.ImportGame> { GameInstallScreen() }
    composable<MainRoute.Controls> { ControlsScreen(onBack = { navController.popBackStack() }) }
    composable<MainRoute.Plugins> { PluginsScreen() }
    composable<MainRoute.Announcements> { AnnouncementScreen() }
    composable<MainRoute.Settings> { SettingsScreen() }
}
