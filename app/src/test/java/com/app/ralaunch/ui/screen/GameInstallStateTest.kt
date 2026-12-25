package com.app.ralaunch.ui.screen

import com.app.ralaunch.utils.installer.GameFile
import com.app.ralaunch.utils.installer.InstallProgress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Path

class GameInstallStateTest {
    private val game = PickedFile("game.zip", GameFile.of(Path.of("game.zip")), "Terraria")
    private val loader = PickedFile("loader.zip", GameFile.of(Path.of("loader.zip")), "tModLoader")

    @Test
    fun requiresGameAndWaitsForDetection() {
        val selected = GameInstallState(gameFile = game)
        assertFalse(GameInstallState(modLoaderFile = loader).canStart)
        assertTrue(selected.canStart)
        assertTrue(selected.copy(modLoaderFile = loader).canStart)
        assertFalse(selected.copy(loadingSlot = ImportSlot.MOD_LOADER).canStart)
        assertFalse(selected.copy(loadingSlot = ImportSlot.GAME).canStart)
    }

    @Test
    fun allowsCancellationOnlyBeforeCommit() {
        val selected = GameInstallState(gameFile = game)
        assertFalse(selected.canCancel)
        val installing = selected.copy(installation = InstallProgress("extract", 30))
        assertFalse(installing.canStart)
        assertTrue(installing.canCancel)
        val saving = selected.copy(installation = InstallProgress("save", 98, canCancel = false))
        assertFalse(saving.canStart)
        assertFalse(saving.canCancel)
    }
}
