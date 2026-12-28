package com.app.ralaunch.utils.installer.plugins

import android.os.Environment
import com.app.ralaunch.config.AppConstants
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
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.walk
import kotlin.io.path.writeText
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import timber.log.Timber

/**
 * Stardew Valley / SMAPI 安装插件
 */
class SmapiInstallPlugin : BaseInstallPlugin() {

    companion object {
        private val SMAPI_VERSION_PATTERN = Regex("""(?i)^smapi[ _-]?v?(\d+(?:\.\d+)+)""")

        fun getSmapiModsDirectory(): Path = Environment.getExternalStorageDirectory().toPath()
            .resolve(AppConstants.Dirs.EXT_DIR).resolve("Stardew Valley/Mods")
    }

    override val pluginId = "smapi"
    override val displayName: String
        get() = Strings.installer.smapi.name
    override val loader get() = GameDefinition.SMAPI
    override val supportedGames get() = listOf(GameDefinition.STARDEW_VALLEY, loader)

    override fun detectGame(gameFile: GameFile): GameDetectResult? {
        // GOG 安装器：game_data.zip 内 gameinfo 首行为游戏名
        val gogInstaller = gameFile.container as? GameFileInspector.Container.GogInstaller
        if (gogInstaller != null) {
            return if (gogInstaller.gameInfo.id.equals("Stardew Valley", ignoreCase = true)) {
                GameDetectResult(
                    GameDefinition.STARDEW_VALLEY,
                    gogInstaller.gameInfo.version.orEmpty()
                )
            } else {
                null
            }
        }

        // ZIP：包含 Stardew Valley 主程序
        val zip = gameFile.container as? GameFileInspector.Container.Zip ?: return null
        return if (zip.hasEntryNamed("Stardew Valley.exe")) {
            GameDetectResult(GameDefinition.STARDEW_VALLEY)
        } else {
            null
        }
    }

    override fun detectModLoader(modLoaderFile: GameFile): ModLoaderDetectResult? {
        val zip = modLoaderFile.container as? GameFileInspector.Container.Zip ?: return null

        // 安装器格式：internal/<平台>/install.dat 或 SMAPI.Installer.dll
        val isInstallerFormat = isSmapiInstaller(zip) ||
            zip.hasEntryNamed("SMAPI.Installer.dll")
        // 已安装格式：StardewModdingAPI 主程序
        if (isInstallerFormat || zip.hasEntryNamed("StardewModdingAPI.dll")) {
            return ModLoaderDetectResult(loader, detectSmapiVersion(zip))
        }

        return null
    }

    /**
     * 检测 SMAPI 是否为安装器格式（包含 internal/{平台}/install.dat）
     */
    private fun isSmapiInstaller(container: GameFileInspector.Container?): Boolean =
        container is GameFileInspector.Container.Zip && container.entryPaths.any { path ->
            path.name.equals("install.dat", ignoreCase = true) &&
                path.parent?.parent?.name.equals("internal", ignoreCase = true)
        }

    /** 安装包根目录形如 "SMAPI 4.5.2 installer/"，从中提取版本号 */
    private fun detectSmapiVersion(zip: GameFileInspector.Container.Zip): String {
        return zip.entryPaths.firstNotNullOfOrNull { path ->
            SMAPI_VERSION_PATTERN.find(path.getName(0).name)?.groupValues?.get(1)
        }.orEmpty()
    }

    override suspend fun installModLoader(
        modLoaderFile: GameFile,
        gameDir: Path,
        storageRoot: Path,
        callback: (InstallProgress) -> Unit
    ): Path {
        installSmapiPackage(modLoaderFile, gameDir, callback)
        val externalModsDir = getSmapiModsDirectory()
        runCatching { externalModsDir.createDirectories() }.onFailure {
            Timber.w(it, "无法创建外部模组目录 %s，回退到游戏目录", externalModsDir)
            gameDir.resolve("Mods").createDirectories()
        }
        return gameDir
    }

    override suspend fun updateModLoader(file: GameFile, gameDir: Path, callback: (InstallProgress) -> Unit) {
        ModLoaderUpdater.merge(loader, gameDir, callback) { stage ->
            installSmapiPackage(file, stage, callback)
        }
    }

    private suspend fun installSmapiPackage(
        file: GameFile,
        stage: Path,
        callback: (InstallProgress) -> Unit
    ): Path {
        callback(InstallProgress(Strings.installer.smapi.installing, 55))
        if (isSmapiInstaller(file.container)) {
            installSmapiFromInstaller(file, stage, callback)
        } else {
            installSmapi(file, stage, callback)
        }
        return stage
    }

    private suspend fun installSmapi(modLoaderFile: GameFile, outputDir: Path, callback: (InstallProgress) -> Unit) {
        when (
            val result = ArchiveExtractor.builder()
                .from(modLoaderFile.source)
                .to(outputDir)
                .callback { event ->
                    if (event is ArchiveExtractor.Event.Progress) {
                        val progressInt = 55 + (event.progress * 30).toInt().coerceIn(0, 30)
                        callback(
                            InstallProgress(
                                Strings.installer.smapi.withDetail(event.message),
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
                callback(
                    InstallProgress(
                        Strings.installer.smapi.patchArm64,
                        88
                    )
                )
                patchDllsToArm64(outputDir)

                callback(
                    InstallProgress(
                        Strings.installer.smapi.patchConfig,
                        90
                    )
                )
                patchJsonConfigs(outputDir)
            }
        }
    }

    @OptIn(ExperimentalPathApi::class)
    private suspend fun installSmapiFromInstaller(modLoaderFile: GameFile, outputDir: Path, callback: (InstallProgress) -> Unit) {
        val tempDir = createTempDirectory(outputDir, "_smapi_temp_")

        try {
            when (
                val result = ArchiveExtractor.builder()
                    .from(modLoaderFile.source)
                    .to(tempDir)
                    .callback { event ->
                        if (event is ArchiveExtractor.Event.Progress) {
                            val progressInt = 55 + (event.progress * 20).toInt().coerceIn(0, 20)
                            callback(
                                InstallProgress(
                                    Strings.installer.smapi.extractWithDetail(event.message),
                                    progressInt
                                )
                            )
                        }
                    }
                    .build()
                    .extract()
            ) {
                is ArchiveExtractor.Result.Failure -> throw Exception(result.message)
                is ArchiveExtractor.Result.Success -> { /* 继续 */ }
            }

            callback(
                InstallProgress(
                    Strings.installer.smapi.processFiles,
                    75
                )
            )
            processInstallerFiles(tempDir, outputDir, callback)

        } finally {
            tempDir.deleteRecursively()
        }
    }

    private suspend fun processInstallerFiles(tempDir: Path, outputDir: Path, callback: (InstallProgress) -> Unit) {
        val installDat = findInstallDat(tempDir)

        if (installDat != null) {
            callback(
                InstallProgress(
                    Strings.installer.smapi.extractCoreFiles,
                    80
                )
            )

            when (
                val datResult = ArchiveExtractor.builder()
                    .from(installDat)
                    .to(outputDir)
                    .callback { event ->
                        if (event is ArchiveExtractor.Event.Progress) {
                            val progressInt = 80 + (event.progress * 10).toInt().coerceIn(0, 10)
                            callback(
                                InstallProgress(
                                    Strings.installer.smapi.withDetail(event.message),
                                    progressInt
                                )
                            )
                        }
                    }
                    .build()
                    .extract()
            ) {
                is ArchiveExtractor.Result.Failure ->
                    throw Exception(
                        Strings.installer.smapi.installDatFailed(datResult.message)
                    )
                is ArchiveExtractor.Result.Success -> { /* 继续 */ }
            }
        } else {
            callback(
                InstallProgress(
                    Strings.installer.smapi.copyFiles,
                    80
                )
            )
            copyInstallerFiles(tempDir, outputDir)
        }

        // 复制 deps.json
        val gameDepsJson = outputDir.resolve("Stardew Valley.deps.json")
        val smapiDepsJson = outputDir.resolve("StardewModdingAPI.deps.json")
        if (gameDepsJson.exists() && !smapiDepsJson.exists()) {
            callback(
                InstallProgress(
                    Strings.installer.smapi.configure,
                    88
                )
            )
            gameDepsJson.copyTo(smapiDepsJson, overwrite = true)
        }

        callback(
            InstallProgress(
                Strings.installer.smapi.patchArm64,
                90
            )
        )
        patchDllsToArm64(outputDir)

        callback(
            InstallProgress(
                Strings.installer.smapi.patchConfig,
                93
            )
        )
        patchJsonConfigs(outputDir)
    }

    private suspend fun copyInstallerFiles(tempDir: Path, outputDir: Path) {
        tempDir.walk().forEach { file ->
            currentCoroutineContext().ensureActive()

            val relativePath = tempDir.relativize(file)
            val otherPlatform = relativePath.zipWithNext().any { (dir, platform) ->
                dir.name == "internal" && (platform.name == "windows" || platform.name == "macOS")
            }
            if (otherPlatform ||
                file.name.lowercase() in listOf("smapi.installer.dll", "smapi.installer.exe")) {
                return@forEach
            }

            val destination = outputDir.resolve(file.fileName)
            when (file.extension.lowercase()) {
                "dat" -> {
                    val result = ArchiveExtractor.builder().from(file).to(outputDir).build().extract()
                    if (result is ArchiveExtractor.Result.Failure) file.copyTo(destination, overwrite = true)
                }
                "dll", "config", "json" -> if (!file.name.contains("smapi.installer", ignoreCase = true)) {
                    file.copyTo(destination, overwrite = true)
                }
            }
        }
    }

    private fun findInstallDat(tempDir: Path): Path? {
        val candidates = tempDir.walk().filter { it.name.equals("install.dat", ignoreCase = true) }.toList()
        return candidates.firstOrNull { it.endsWith("internal/linux/install.dat") } ?: candidates.firstOrNull()
    }

    // ==================== ARM64 修补逻辑 ====================

    private fun patchDllsToArm64(gameDir: Path) {
        val coreDlls = listOf(
            "Stardew Valley.dll", "MonoGame.Framework.dll", "xTile.dll",
            "StardewValley.GameData.dll", "BmFont.dll", "Lidgren.Network.dll",
            "Steamworks.NET.dll", "StardewModdingAPI.dll"
        )

        coreDlls.forEach { dllName ->
            val dllFile = gameDir.resolve(dllName)
            if (dllFile.isRegularFile()) patchPeArchitecture(dllFile)
        }

        listOf("Mods", "smapi-internal").forEach { subDir ->
            gameDir.resolve(subDir).takeIf { it.isDirectory() }
                ?.walk()
                ?.filter { it.isRegularFile() && it.extension.lowercase() == "dll" }
                ?.forEach { patchPeArchitecture(it) }
        }
    }

    private fun patchPeArchitecture(file: Path) {
        try {
            FileChannel.open(file, READ, WRITE).use { channel ->
                val machine = ByteBuffer.allocate(1)
                if (channel.read(machine, 0x85L) == 1 && machine.get(0) == 0x86.toByte()) {
                    channel.write(ByteBuffer.wrap(byteArrayOf(0xAA.toByte())), 0x85L)
                }
            }
        } catch (e: Exception) { /* 忽略 */ }
    }

    // ==================== JSON 配置修补 ====================

    private fun patchJsonConfigs(gameDir: Path) {
        gameDir.walk().forEach { file ->
            when {
                file.name.endsWith(".deps.json") -> patchDepsJson(file)
                file.name.endsWith(".runtimeconfig.json") -> patchRuntimeConfigJson(file)
            }
        }
    }

    private fun patchDepsJson(file: Path) {
        try {
            var content = file.readText()
            content = content.replace(Regex("/linux-x64"), "")
            content = content.replace(Regex("/win-x64"), "")
            content = content.replace(Regex("/osx-x64"), "")
            content = content.replace(
                Regex("runtimepack\\.Microsoft\\.NETCore\\.App\\.Runtime\\.(linux|win|osx)-x64"),
                "runtimepack.Microsoft.NETCore.App.Runtime"
            )
            file.writeText(content)
        } catch (e: Exception) { /* 忽略 */ }
    }

    private fun patchRuntimeConfigJson(file: Path) {
        try {
            val content = file.readText()

            if (content.contains("includedFrameworks")) {
                val nameMatch = Regex("\"name\"\\s*:\\s*\"([^\"]+)\"").find(content)
                val versionMatch = Regex("\"includedFrameworks\"[^\\]]*\"version\"\\s*:\\s*\"([^\"]+)\"").find(content)

                if (nameMatch != null && versionMatch != null) {
                    val newContent = """
{
  "runtimeOptions": {
    "tfm": "net6.0",
    "framework": {
      "name": "${nameMatch.groupValues[1]}",
      "version": "${versionMatch.groupValues[1]}"
    },
    "rollForward": "latestMajor",
    "configProperties": {
      "System.Reflection.Metadata.MetadataUpdater.IsSupported": false,
      "System.Runtime.TieredCompilation": false
    }
  }
}
""".trimIndent()
                    file.writeText(newContent)
                }
            } else if (!content.contains("rollForward")) {
                val newContent = content.replace(
                    Regex("(\"framework\"\\s*:\\s*\\{[^}]+\\})"),
                    "$1,\n    \"rollForward\": \"latestMajor\""
                )
                if (newContent != content) file.writeText(newContent)
            }
        } catch (e: Exception) { /* 忽略 */ }
    }
}
