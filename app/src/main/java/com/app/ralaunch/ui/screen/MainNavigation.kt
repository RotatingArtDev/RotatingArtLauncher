package com.app.ralaunch.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.app.ralaunch.ui.screen.settings.RuntimeOptionsScreen
import com.app.ralaunch.ui.screen.settings.RuntimeVersionsScreen
import com.app.ralaunch.utils.runtime.RuntimeType
import kotlinx.serialization.Serializable

internal enum class RuntimePage { Options, Versions }

internal sealed interface MainRoute {
    @Serializable data object Home : MainRoute
    @Serializable data class EditLayout(val packId: String) : MainRoute
    @Serializable data object ControlStore : MainRoute
    @Serializable data object Announcements : MainRoute
    @Serializable data class Settings(val page: SettingsPage) : MainRoute
    @Serializable data class Runtime(val type: RuntimeType, val page: RuntimePage) : MainRoute
    @Serializable data class UpdateModLoader(val gameId: String) : MainRoute
    @Serializable data object Plugins : MainRoute
    @Serializable data class LocalMods(val gameId: String) : MainRoute
    @Serializable data class RemoteModDetails(val loader: String, val module: String, val gameId: String? = null) : MainRoute
    @Serializable data object ModDownloads : MainRoute
    @Serializable data class EditGame(val gameId: String) : MainRoute
}

internal fun NavGraphBuilder.mainGraph(navController: NavController, startTab: MainTab = MainTab.Games) {
    fun openDetails(loader: String, module: String, gameId: String?) {
        navController.navigate(MainRoute.RemoteModDetails(loader, module, gameId)) { launchSingleTop = true }
    }
    fun openDownloads() {
        navController.navigate(MainRoute.ModDownloads) { launchSingleTop = true }
    }
    composable<MainRoute.Home> {
        MainPager(
            startTab = startTab,
            onModDetails = ::openDetails,
            onModDownloads = ::openDownloads,
            onUpdateModLoader = { id -> navController.navigate(MainRoute.UpdateModLoader(id)) },
            onLocalMods = { id -> navController.navigate(MainRoute.LocalMods(id)) { launchSingleTop = true } },
            onEditGame = { id -> navController.navigate(MainRoute.EditGame(id)) },
            onEditLayout = { id -> navController.navigate(MainRoute.EditLayout(id)) },
            onControlStore = { navController.navigate(MainRoute.ControlStore) { launchSingleTop = true } },
            onAnnouncements = { navController.navigate(MainRoute.Announcements) },
            onOpenSettings = { page -> navController.navigate(MainRoute.Settings(page)) { launchSingleTop = true } }
        )
    }
    composable<MainRoute.EditLayout> { entry ->
        LayoutInfoScreen(entry.toRoute<MainRoute.EditLayout>().packId) {
            if (navController.currentBackStackEntry == entry) navController.popBackStack()
        }
    }
    composable<MainRoute.ControlStore> { entry ->
        ControlStoreScreen {
            if (navController.currentBackStackEntry == entry) navController.popBackStack()
        }
    }
    composable<MainRoute.Settings> { entry ->
        SettingsDetailScreen(
            page = entry.toRoute<MainRoute.Settings>().page,
            onRuntime = { navController.navigate(it) { launchSingleTop = true } },
            onPlugins = { navController.navigate(MainRoute.Plugins) { launchSingleTop = true } }
        ) {
            if (navController.currentBackStackEntry == entry) navController.popBackStack()
        }
    }
    composable<MainRoute.Plugins> { entry ->
        PluginsScreen {
            if (navController.currentBackStackEntry == entry) navController.popBackStack()
        }
    }
    composable<MainRoute.Runtime> { entry ->
        val route = entry.toRoute<MainRoute.Runtime>()
        val back: () -> Unit = {
            if (navController.currentBackStackEntry == entry) navController.popBackStack()
        }
        when (route.page) {
            RuntimePage.Options -> RuntimeOptionsScreen(route.type, back)
            RuntimePage.Versions -> RuntimeVersionsScreen(route.type, back)
        }
    }
    composable<MainRoute.UpdateModLoader> { entry ->
        ModLoaderUpdateScreen(entry.toRoute<MainRoute.UpdateModLoader>().gameId) {
            if (navController.currentBackStackEntry == entry) navController.popBackStack()
        }
    }
    composable<MainRoute.LocalMods> { entry ->
        LocalModsScreen(entry.toRoute<MainRoute.LocalMods>().gameId, onDetails = ::openDetails) {
            if (navController.currentBackStackEntry == entry) navController.popBackStack()
        }
    }
    composable<MainRoute.RemoteModDetails> { entry ->
        val route = entry.toRoute<MainRoute.RemoteModDetails>()
        RemoteModDetailsScreen(route.loader, route.module, route.gameId, onDownloads = ::openDownloads) {
            if (navController.currentBackStackEntry == entry) navController.popBackStack()
        }
    }
    composable<MainRoute.ModDownloads> { entry ->
        ModDownloadsScreen {
            if (navController.currentBackStackEntry == entry) navController.popBackStack()
        }
    }
    composable<MainRoute.EditGame> { entry ->
        GameEditScreen(
            gameId = entry.toRoute<MainRoute.EditGame>().gameId,
            onBack = {
                if (navController.currentBackStackEntry == entry) navController.popBackStack()
            }
        )
    }
    composable<MainRoute.Announcements> { entry ->
        AnnouncementScreen(onBack = {
            if (navController.currentBackStackEntry == entry) navController.popBackStack()
        })
    }
}

internal const val PageSlideMillis = 300

@Composable
internal fun DetailTransition(selectedId: String?, content: @Composable (String?) -> Unit) {
    AnimatedContent(
        targetState = selectedId,
        transitionSpec = {
            val direction = if (targetState == null) SlideDirection.End else SlideDirection.Start
            slideIntoContainer(direction, tween(PageSlideMillis)) togetherWith
                slideOutOfContainer(direction, tween(PageSlideMillis))
        },
        label = "Detail navigation"
    ) { id -> content(id) }
}
