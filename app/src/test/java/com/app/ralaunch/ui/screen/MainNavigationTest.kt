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
        graph = createGraph(startDestination = MainRoute.Home) { mainGraph(this@apply) }
    }

    @Test
    fun tabAnimationFadesOnlyWithMoreThanOneInterveningPage() {
        for (distance in 0..2) {
            assertFalse(shouldFadeBetweenTabs(0, distance))
            assertFalse(shouldFadeBetweenTabs(distance, 0))
        }
        for (distance in 3..4) {
            assertTrue(shouldFadeBetweenTabs(0, distance))
            assertTrue(shouldFadeBetweenTabs(distance, 0))
        }
    }

    @Test
    fun editGamePreservesIdAndReturnsToPager() {
        val route = MainRoute.EditGame("游戏/a b?x=1&y=2#%25")
        controller.navigate(route)
        val entry = requireNotNull(controller.currentBackStackEntry)
        assertEquals(route, entry.toRoute<MainRoute.EditGame>())
        assertTrue(controller.popBackStack())
        assertEquals(MainRoute.Home, controller.currentBackStackEntry?.toRoute<MainRoute.Home>())
        assertFalse(controller.popBackStack())
    }

    @Test
    fun localModsPreservesInstallationIdAndReturnsToPager() {
        val route = MainRoute.LocalMods("Everest_蔚蓝 2")
        controller.navigate(route)
        assertEquals(route, controller.currentBackStackEntry?.toRoute<MainRoute.LocalMods>())
        assertTrue(controller.popBackStack())
        assertEquals(MainRoute.Home, controller.currentBackStackEntry?.toRoute<MainRoute.Home>())
    }

    @Test
    fun announcementsReturnToSinglePagerEntry() {
        controller.navigate(MainRoute.Announcements)
        assertEquals(MainRoute.Announcements, controller.currentBackStackEntry?.toRoute<MainRoute.Announcements>())
        assertTrue(controller.popBackStack())
        assertEquals(MainRoute.Home, controller.currentBackStackEntry?.toRoute<MainRoute.Home>())
        assertFalse(controller.popBackStack())
    }
}
