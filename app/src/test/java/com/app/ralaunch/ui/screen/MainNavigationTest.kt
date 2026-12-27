package com.app.ralaunch.ui.screen

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.createGraph
import androidx.navigation.toRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class MainNavigationTest {
    private val controller = NavHostController(RuntimeEnvironment.getApplication()).apply {
        setViewModelStore(ViewModelStore())
        navigatorProvider.addNavigator(ComposeNavigator())
        graph = createGraph(startDestination = MainRoute.Games) { mainGraph(this@apply) }
    }

    @Test
    fun editGamePreservesIdAndSelectsGamesUntilBack() {
        val route = MainRoute.EditGame("游戏/a b?x=1&y=2#%25")
        controller.navigate(route)
        val entry = requireNotNull(controller.currentBackStackEntry)
        assertEquals(route, entry.toRoute<MainRoute.EditGame>())
        assertTrue(entry.destination.isSelected(MainRoute.Games))
        assertFalse(entry.destination.isSelected(MainRoute.ImportGame))
        assertTrue(controller.popBackStack())
        assertEquals(MainRoute.Games, controller.currentBackStackEntry?.toRoute<MainRoute.Games>())
    }

    @Test
    fun switchingTabsDiscardsEditorAndDoesNotDuplicateGames() {
        controller.navigate(MainRoute.EditGame("game"))
        for (route in listOf(
            MainRoute.ImportGame, MainRoute.Controls, MainRoute.Plugins,
            MainRoute.Announcements, MainRoute.Settings, MainRoute.Games
        )) {
            controller.navigateToTopLevel(route)
            val destination = requireNotNull(controller.currentDestination)
            assertTrue("Expected $route, got $destination", destination.isSelected(route))
        }
        controller.navigateToTopLevel(MainRoute.Games)
        assertEquals(MainRoute.Games, controller.currentBackStackEntry?.toRoute<MainRoute.Games>())
        assertFalse(controller.popBackStack())
    }
}
