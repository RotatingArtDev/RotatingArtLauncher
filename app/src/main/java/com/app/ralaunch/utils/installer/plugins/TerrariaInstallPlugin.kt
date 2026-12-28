package com.app.ralaunch.utils.installer.plugins

import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.extractor.ArchiveExtractor
import com.app.ralaunch.utils.installer.BaseInstallPlugin
import com.app.ralaunch.utils.installer.GameDefinition
import com.app.ralaunch.utils.installer.GameDetectResult
import com.app.ralaunch.utils.installer.GameFile
import com.app.ralaunch.utils.installer.GameFileInspector
import com.app.ralaunch.utils.installer.InstallProgress
import com.app.ralaunch.utils.installer.ModLoaderDetectResult
import com.app.ralaunch.utils.installer.ModLoaderUpdater
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries

/**
 * Terraria/tModLoader 安装插件
 */
class TerrariaInstallPlugin : BaseInstallPlugin() {

    override val pluginId = "terraria"
    override val displayName: String
        get() = Strings.installer.terraria.name
    override val loader get() = GameDefinition.TMODLOADER
    override val supportedGames get() = listOf(GameDefinition.TERRARIA, loader)

    override fun detectGame(gameFile: GameFile): GameDetectResult? {
        // GOG 安装器：game_data.zip 内 gameinfo 首行为游戏名
        val gogInstaller = gameFile.container as? GameFileInspector.Container.GogInstaller
        if (gogInstaller != null) {
            return if (gogInstaller.gameInfo.id.equals("Terraria", ignoreCase = true)) {
                GameDetectResult(GameDefinition.TERRARIA, gogInstaller.gameInfo.version.orEmpty())
            } else {
                null
            }
        }

        // ZIP：包含 Terraria 主程序
        val zip = gameFile.container as? GameFileInspector.Container.Zip ?: return null
        return if (zip.hasEntryNamed("Terraria.exe")) {
            GameDetectResult(GameDefinition.TERRARIA)
        } else {
            null
        }
    }

    override fun detectModLoader(modLoaderFile: GameFile): ModLoaderDetectResult? {
        // ZIP：tModLoader 发行包特征（主程序 + deps 清单）
        val zip = modLoaderFile.container as? GameFileInspector.Container.Zip ?: return null
        return if (zip.hasEntryNamed("tModLoader.dll") && zip.hasEntryNamed("tModLoader.deps.json")) {
            ModLoaderDetectResult(loader)
        } else {
            null
        }
    }

    @OptIn(ExperimentalPathApi::class)
    override suspend fun installModLoader(
        modLoaderFile: GameFile,
        gameDir: Path,
        storageRoot: Path,
        callback: (InstallProgress) -> Unit
    ): Path {
        callback(
            InstallProgress(
                Strings.installer.terraria.tModLoader.prepareDir,
                48
            )
        )

        val loaderParent = if (gameDir == storageRoot) storageRoot else gameDir.parent
        val tModLoaderExeParent = loaderParent.resolve("tModLoader")
        tModLoaderExeParent.createDirectories()

        val stage = createTempDirectory(loaderParent, "temp_tmodloader_")
        try {
            val source = extractTModLoader(modLoaderFile, stage, callback)
            callback(InstallProgress(Strings.installer.terraria.tModLoader.copyFiles, 88))
            copyDirectory(source, tModLoaderExeParent)
        } finally {
            stage.deleteRecursively()
        }
        return tModLoaderExeParent
    }

    override suspend fun updateModLoader(file: GameFile, gameDir: Path, callback: (InstallProgress) -> Unit) {
        ModLoaderUpdater.merge(loader, gameDir, callback) { stage ->
            extractTModLoader(file, stage, callback)
        }
    }

    private suspend fun extractTModLoader(
        file: GameFile,
        stage: Path,
        callback: (InstallProgress) -> Unit
    ): Path {
        callback(InstallProgress(Strings.installer.terraria.tModLoader.installing, 55))
        when (
            val result = ArchiveExtractor.builder()
                .from(file.source)
                .to(stage)
                .callback { event ->
                    if (event is ArchiveExtractor.Event.Progress) {
                        val progressInt = 55 + (event.progress * 30).toInt().coerceIn(0, 30)
                        callback(
                            InstallProgress(
                                Strings.installer.terraria.tModLoader.withDetail(event.message),
                                progressInt
                            )
                        )
                    }
                }
                .build()
                .extract()
        ) {
            is ArchiveExtractor.Result.Failure -> throw Exception(result.message)
            is ArchiveExtractor.Result.Success -> {
                val root = findTModLoaderRoot(stage)
                require(root.resolve(loader.launchTarget).isRegularFile() && root.resolve("tModLoader.deps.json").isRegularFile()) {
                    Strings.main.invalidModLoader
                }
                return root
            }
        }
    }

    private fun findTModLoaderRoot(extractedDir: Path): Path {
        if (extractedDir.resolve("tModLoader.dll").isRegularFile()) return extractedDir

        val subdirs = extractedDir.listDirectoryEntries().filter { it.isDirectory() }

        for (subdir in subdirs) {
            if (subdir.resolve("tModLoader.dll").isRegularFile()) return subdir
        }

        return if (subdirs.size == 1) subdirs[0] else extractedDir
    }
}
