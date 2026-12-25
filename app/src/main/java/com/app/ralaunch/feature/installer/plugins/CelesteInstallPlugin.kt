package com.app.ralaunch.feature.installer.plugins

import com.app.ralaunch.utils.extractor.ArchiveExtractor
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.feature.installer.*
import com.app.ralaunch.feature.installer.GameInstallPlugin.Event
import com.app.ralaunch.feature.installer.GameInstallPlugin.Result
import com.app.ralaunch.utils.modules.PatchModuleHandler
import com.app.ralaunch.utils.env.patchEnvironment
import com.app.ralaunch.utils.runtime.RuntimeLauncher
import java.io.File
import kotlin.io.path.Path

/**
 * Celeste/Everest 安装插件
 */
class CelesteInstallPlugin : BaseInstallPlugin() {

    override val pluginId = "celeste"
    override val displayName: String
        get() = Strings.installer.celeste.name
    override val supportedGames = listOf(GameDefinition.CELESTE, GameDefinition.EVEREST)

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
        return if (zip.hasPath("main/everest-lib")) {
            ModLoaderDetectResult(GameDefinition.EVEREST)
        } else {
            null
        }
    }

    override suspend fun performInstall(
        gameFile: GameFile?,
        modLoaderFile: GameFile?,
        callback: ((Event) -> Unit)?
    ): Result {
        callback?.invoke(
            Event.Progress(
                Strings.installer.starting,
                0
            )
        )

        val gameFile = gameFile ?: throw Exception(Strings.installer.extractGameFailed)

        // 创建存储根目录
        val gameStorageRoot = createStorageRoot(gameFile, modLoaderFile)

        // 解压游戏本体
        when (
            val extractResult = ArchiveExtractor.builder()
                .from(gameFile.source)
                .to(gameStorageRoot.toPath())
                .callback { event ->
                    if (event is ArchiveExtractor.Event.Progress && !isCancelled) {
                        val progressInt = (event.progress * 45).toInt().coerceIn(0, 45)
                        callback?.invoke(Event.Progress(event.message, progressInt))
                    }
                }
                .build()
                .extract()
        ) {
            is ArchiveExtractor.Result.Failure -> throw Exception(extractResult.message)
            is ArchiveExtractor.Result.Success -> { /* 继续 */ }
        }

        if (isCancelled) return cancelledInstall(callback)

        var definition = GameDefinition.CELESTE

        // 安装 Everest
        if (modLoaderFile != null) {
            callback?.invoke(
                Event.Progress(
                    Strings.installer.celeste.everest.installing,
                    55
                )
            )
            installEverest(modLoaderFile, gameStorageRoot, callback)
            definition = GameDefinition.EVEREST
        }

        // 提取图标
        callback?.invoke(
            Event.Progress(
                Strings.installer.extractIcon,
                92
            )
        )
        val iconPath = extractIcon(gameStorageRoot, definition)

        // 创建 GameItem，由基类保存并发出完成事件
        val gameItem = createGameItem(
            definition = definition,
            gameDir = gameStorageRoot,
            iconPath = iconPath
        )

        return finishInstall(gameItem, callback)
    }

    private suspend fun installEverest(modLoaderFile: GameFile, outputDir: File, callback: ((Event) -> Unit)?) {
        when (
            val extractResult = ArchiveExtractor.builder()
                .from(modLoaderFile.source)
                .prefix(Path("main"))
                .to(outputDir.toPath())
                .callback { event ->
                    if (event is ArchiveExtractor.Event.Progress && !isCancelled) {
                        val progressInt = 55 + (event.progress * 25).toInt().coerceIn(0, 25)
                        callback?.invoke(
                            Event.Progress(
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
        callback?.invoke(
            Event.Progress(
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
            executable = outputDir.resolve("MiniInstaller.dll").toPath(),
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
