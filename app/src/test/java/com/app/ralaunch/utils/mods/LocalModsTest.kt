package com.app.ralaunch.utils.mods

import com.app.ralaunch.models.GameItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.io.path.createFile

class LocalModsTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun onlyEnabledEverestInstallationsAreSupported() {
        val game = GameItem(gameId = "Everest")
        assertTrue(ModManager.supports(game))
        assertFalse(ModManager.supports(game.copy(modLoaderEnabled = false)))
        for (id in listOf("Celeste", "SMAPI", "tModLoader")) {
            assertFalse(ModManager.supports(game.copy(gameId = id)))
        }
    }

    @Test fun storageIsResolvedPerInstallationUsingEverestPrecedence() {
        val game = temp.newFolder("game").toPath()
        val other = temp.newFolder("other").toPath()
        val home = temp.newFolder("home").toPath()
        val env = mapOf("XDG_DATA_HOME" to home.toString())
        game.resolve("EverestXDGFlag").createFile()
        assertEquals(home.resolve("Everest/Mods"), everestDirectory(game, env))
        assertEquals(other.resolve("Mods"), everestDirectory(other, env))
        val data = env + ("EVEREST_DATA_DIR" to "profile")
        assertEquals(game.resolve("profile/Mods"), everestDirectory(game, data))
        assertEquals(other, everestDirectory(game, data + ("EVEREST_MODDIR" to other.toString())))
        assertEquals(home.resolve(".local/share/Everest/Mods"), everestDirectory(game, mapOf("HOME" to home.toString())))
    }
}
