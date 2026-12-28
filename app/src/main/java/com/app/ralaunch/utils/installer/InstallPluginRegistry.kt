package com.app.ralaunch.utils.installer

import com.app.ralaunch.utils.installer.plugins.CelesteInstallPlugin
import com.app.ralaunch.utils.installer.plugins.SmapiInstallPlugin
import com.app.ralaunch.utils.installer.plugins.TerrariaInstallPlugin

internal object InstallPluginRegistry {
    private val plugins = listOf(
        TerrariaInstallPlugin(),
        SmapiInstallPlugin(),
        CelesteInstallPlugin()
    )

    fun supportsLoader(gameId: String): Boolean = plugins.any { it.loader.gameId == gameId }

    fun detectGame(file: GameFile): Pair<GameInstallPlugin, GameDetectResult>? =
        plugins.firstNotNullOfOrNull { plugin -> plugin.detectGame(file)?.let { plugin to it } }

    fun detectModLoader(file: GameFile): Pair<GameInstallPlugin, ModLoaderDetectResult>? =
        plugins.firstNotNullOfOrNull { plugin -> plugin.detectModLoader(file)?.let { plugin to it } }
}
