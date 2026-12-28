package com.app.ralaunch.utils.installer.plugins

import com.app.ralaunch.config.AppConstants
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.env.patchEnvironment
import com.app.ralaunch.utils.extractor.ArchiveExtractor
import com.app.ralaunch.utils.installer.BaseInstallPlugin
import com.app.ralaunch.utils.installer.GameDefinition
import com.app.ralaunch.utils.installer.GameDetectResult
import com.app.ralaunch.utils.installer.GameFile
import com.app.ralaunch.utils.installer.GameFileInspector
import com.app.ralaunch.utils.installer.InstallProgress
import com.app.ralaunch.utils.installer.ModLoaderDetectResult
import com.app.ralaunch.utils.installer.GameInstaller
import com.app.ralaunch.utils.modules.PatchModuleHandler
import com.app.ralaunch.utils.launch.runInstaller
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.Path
import kotlin.io.path.createDirectory
import kotlin.io.path.exists
import kotlin.io.path.deleteRecursively
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.writeText
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Celeste/Everest 安装插件
 */
class CelesteInstallPlugin : BaseInstallPlugin() {

    override val pluginId = "celeste"
    override val displayName: String
        get() = Strings.installer.celeste.name
    override val loader get() = GameDefinition.EVEREST
    override val supportedGames get() = listOf(GameDefinition.CELESTE, loader)

    override fun detectGame(gameFile: GameFile): GameDetectResult? {
        // ZIP：包含 Celeste 主程序
        val zip = gameFile.container as? GameFileInspector.Container.Zip ?: return null
        return if (zip.hasEntryNamed("Celeste.exe")) {
            GameDetectResult(GameDefinition.CELESTE)
        } else {
            null
        }
    }

    override fun detectModLoader(modLoaderFile: GameFile): ModLoaderDetectResult? {
        // ZIP：Everest 发行包特征（main/everest-lib 目录）
        val zip = modLoaderFile.container as? GameFileInspector.Container.Zip ?: return null
        return if (zip.hasPath(Path("main", "everest-lib"))) {
            ModLoaderDetectResult(loader)
        } else {
            null
        }
    }

    override suspend fun installModLoader(
        modLoaderFile: GameFile,
        gameDir: Path,
        storageRoot: Path,
        callback: (InstallProgress) -> Unit
    ): Path {
        extractEverest(modLoaderFile, gameDir, callback)
        runMiniInstaller(gameDir, canCancel = true, callback)
        verifyInstallation(gameDir)
        gameDir.resolve("everest-launch.txt")
            .writeText("# Splash screen disabled by Rotating Art Launcher\n--disable-splash\n")
        gameDir.resolve("EverestXDGFlag").writeText("")
        return gameDir
    }

    @OptIn(ExperimentalPathApi::class)
    override suspend fun updateModLoader(file: GameFile, gameDir: Path, callback: (InstallProgress) -> Unit) {
        val original = gameDir.resolve("orig")
        require(original.isDirectory(NOFOLLOW_LINKS) && original.resolve("Celeste.exe").isRegularFile(NOFOLLOW_LINKS)) {
            Strings.installer.celeste.everest.missingBackup
        }

        // MiniInstaller 通过所在目录名识别更新模式，直接在父目录备份、安装并重新生成程序集。
        val updateDir = gameDir.resolve("everest-update").createDirectory()
        try {
            extractEverest(file, updateDir, callback)
            require(!updateDir.resolve(AppConstants.Files.GAME_INFO).exists(NOFOLLOW_LINKS)) { Strings.main.invalidModLoader }
            currentCoroutineContext().ensureActive()
            // 从这里开始 MiniInstaller 会修改实际安装，不能再中途杀掉子进程。
            withContext(NonCancellable) {
                try {
                    runMiniInstaller(updateDir, canCancel = false, callback)
                    verifyInstallation(gameDir)
                } finally {
                    // 即使后续重建失败，已复制的 MonoMod 依赖也需要恢复 Android 版本。
                    GameInstaller.applyStaticPatches(loader.gameId, gameDir, updateDir)
                }
            }
        } finally {
            updateDir.deleteRecursively()
        }
    }

    private fun extractEverest(file: GameFile, output: Path, callback: (InstallProgress) -> Unit) {
        callback(InstallProgress(Strings.installer.celeste.everest.installing, 55))
        when (
            val extractResult = ArchiveExtractor.builder()
                .from(file.source)
                .prefix(Path("main"))
                .to(output)
                .callback { event ->
                    if (event is ArchiveExtractor.Event.Progress) {
                        val progressInt = 55 + (event.progress * 25).toInt().coerceIn(0, 25)
                        callback(
                            InstallProgress(
                                Strings.installer.celeste.everest.withDetail(event.message),
                                progressInt
                            )
                        )
                    }
                }
                .build()
                .extract()
        ) {
            is ArchiveExtractor.Result.Failure -> throw Exception(extractResult.message)
            is ArchiveExtractor.Result.Success -> { /* 继续 */ }
        }

        require(output.resolve("MiniInstaller.dll").isRegularFile(NOFOLLOW_LINKS) &&
            output.resolve("Celeste.Mod.mm.dll").isRegularFile(NOFOLLOW_LINKS)) { Strings.main.invalidModLoader }
    }

    private suspend fun runMiniInstaller(directory: Path, canCancel: Boolean, callback: (InstallProgress) -> Unit) {
        val step = InstallProgress(Strings.installer.celeste.everest.miniInstaller, 90, canCancel, terminal = "")
        callback(step)

        val patches = PatchModuleHandler.getPatchesByIds(
            listOf("ral.everest.miniinstaller.fix")
        )

        if (patches.size != 1) {
            throw Exception(
                Strings.installer.celeste.everest.miniInstallerPatchMissing
            )
        }

        var terminal = ""
        val exitCode = runInstaller(directory.resolve("MiniInstaller.dll"), patchEnvironment(patches)) { chunk ->
            terminal = (terminal + chunk).takeLast(16 * 1024)
            callback(step.copy(terminal = terminal))
        }
        if (exitCode != 0) {
            throw Exception(Strings.installer.celeste.everest.miniInstallerFailed(exitCode))
        }
    }

    private fun verifyInstallation(gameDir: Path) {
        require(gameDir.resolve(loader.launchTarget).isRegularFile() && gameDir.resolve("MMHOOK_Celeste.dll").isRegularFile()) {
            Strings.main.invalidModLoader
        }
    }
}
