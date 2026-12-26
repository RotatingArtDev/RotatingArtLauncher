package com.app.ralaunch.utils.installer.plugins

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
import com.app.ralaunch.utils.modules.PatchModuleHandler
import com.app.ralaunch.utils.runtime.RuntimeLauncher
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.writeText

/**
 * Celeste/Everest 安装插件
 */
class CelesteInstallPlugin : BaseInstallPlugin() {

    override val pluginId = "celeste"
    override val displayName: String
        get() = Strings.installer.celeste.name
    override val supportedGames get() = listOf(GameDefinition.CELESTE, GameDefinition.EVEREST)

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
            ModLoaderDetectResult(GameDefinition.EVEREST)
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
        callback(
            InstallProgress(
                Strings.installer.celeste.everest.installing,
                55
            )
        )
        installEverest(modLoaderFile, gameDir, callback)
        return gameDir
    }

    private suspend fun installEverest(modLoaderFile: GameFile, outputDir: Path, callback: (InstallProgress) -> Unit) {
        when (
            val extractResult = ArchiveExtractor.builder()
                .from(modLoaderFile.source)
                .prefix(Path("main"))
                .to(outputDir)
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

        // 执行 Everest MiniInstaller
        callback(
            InstallProgress(
                Strings.installer.celeste.everest.miniInstaller,
                90
            )
        )

        val patches = PatchModuleHandler.getPatchesByIds(
            listOf("ral.everest.miniinstaller.fix")
        )

        if (patches.size != 1) {
            throw Exception(
                Strings.installer.celeste.everest.miniInstallerPatchMissing
            )
        }

        val patchResult = RuntimeLauncher.launch(
            executable = outputDir.resolve("MiniInstaller.dll"),
            environment = patchEnvironment(patches)
        )
        if (patchResult.exitCode != 0) {
            throw Exception(
                Strings.installer.celeste.everest.miniInstallerFailed(patchResult.exitCode),
                patchResult.error?.let { IllegalStateException(it) }
            )
        }

        outputDir.resolve("everest-launch.txt")
            .writeText("# Splash screen disabled by Rotating Art Launcher\n--disable-splash\n")
        outputDir.resolve("EverestXDGFlag")
            .writeText("") // 创建一个空文件作为标记，告诉 Everest 使用 XDG 数据目录（Linux/MacOS）
    }
}
