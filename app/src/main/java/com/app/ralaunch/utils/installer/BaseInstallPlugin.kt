package com.app.ralaunch.utils.installer

import com.app.ralaunch.core.model.GameItem
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.extractor.ArchiveExtractor
import com.app.ralaunch.utils.extractor.GogShFileExtractor
import com.app.ralaunch.utils.extractor.IconExtractor
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.extension
import kotlin.io.path.fileSize
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.walk
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import timber.log.Timber

/** 各游戏插件共享的文件处理和 GameItem 构造方法。 */
abstract class BaseInstallPlugin : GameInstallPlugin {

    final override suspend fun install(
        plan: InstallPlan,
        gameStorageRoot: Path,
        callback: (InstallProgress) -> Unit
    ): GameItem {
        callback(InstallProgress(Strings.installer.starting, 0))
        val gameDir = extractGame(plan.gameFile, gameStorageRoot, callback)
        currentCoroutineContext().ensureActive()
        val launchDir = plan.modLoaderFile?.let {
            installModLoader(it, gameDir, gameStorageRoot, callback)
        } ?: gameDir
        currentCoroutineContext().ensureActive()
        callback(InstallProgress(Strings.installer.extractIcon, 95))
        val icon = extractIcon(launchDir, plan.definition)
        return createGameItem(plan.definition, gameStorageRoot, launchDir, icon)
    }

    /** 安装加载器并返回实际启动目录，调用时已确认与本体匹配。 */
    protected abstract suspend fun installModLoader(
        modLoaderFile: GameFile,
        gameDir: Path,
        storageRoot: Path,
        callback: (InstallProgress) -> Unit
    ): Path

    private fun extractGame(file: GameFile, root: Path, callback: (InstallProgress) -> Unit): Path {
        fun progress(message: String, fraction: Float) {
            callback(InstallProgress(message, (fraction * 45).toInt().coerceIn(0, 45)))
        }
        return when (file.container) {
            is GameFileInspector.Container.GogInstaller -> {
                val result = GogShFileExtractor.builder().from(file.source).to(root)
                    .callback { if (it is GogShFileExtractor.Event.Progress) progress(it.message, it.progress) }
                    .build().extract()
                when (result) {
                    is GogShFileExtractor.Result.Success -> result.gamePath
                    is GogShFileExtractor.Result.Failure -> throw Exception(result.message, result.cause)
                }
            }
            is GameFileInspector.Container.Zip -> {
                val result = ArchiveExtractor.builder().from(file.source).to(root)
                    .callback { if (it is ArchiveExtractor.Event.Progress) progress(it.message, it.progress) }
                    .build().extract()
                when (result) {
                    is ArchiveExtractor.Result.Success -> result.destinationPath
                    is ArchiveExtractor.Result.Failure -> throw Exception(result.message, result.cause)
                }
            }
            null -> error(Strings.installer.extractGameFailed)
        }
    }

    /**
     * 从游戏目录提取图标
     * @param outputDir 游戏目录
     * @param definition 游戏定义（用于搜索模式）
     * @return 图标文件路径，失败返回 null
     */
    private fun extractIcon(outputDir: Path, definition: GameDefinition): Path? {
        return try {
            // 1. 检查预设图标
            val presetIcon = findPresetIcon(outputDir, definition)
            if (presetIcon != null) return presetIcon

            // 2. 查找图标源文件
            val source = findIconSourceFile(outputDir, definition) ?: return null
            val icon = outputDir.resolve("icon.png")
            if (IconExtractor.extractIconToPng(source, icon) && icon.isRegularFile() && icon.fileSize() > 0) {
                icon
            } else null
        } catch (e: Exception) {
            Timber.e("提取图标失败: ${e.message}")
            null
        }
    }

    private fun findPresetIcon(outputDir: Path, definition: GameDefinition): Path? {
        // 检查常见预设图标名称
        val presetNames = definition.iconPatterns.flatMap { pattern ->
            listOf("$pattern.png", "$pattern.ico", "${pattern}_icon.png")
        } + listOf("icon.png", "game_icon.png")

        for (name in presetNames) {
            val iconFile = outputDir.resolve(name)
            if (iconFile.isRegularFile()) return iconFile
        }
        return null
    }

    private fun findIconSourceFile(outputDir: Path, definition: GameDefinition): Path? {
        // 1. 先尝试启动目标
        val launchTarget = definition.launchTarget
        val targetFile = outputDir.resolve(launchTarget)

        // 如果是 DLL，尝试找对应的 EXE，如果没有则使用 DLL 本身
        if (targetFile.extension.equals("dll", ignoreCase = true)) {
            val exeFile = targetFile.resolveSibling("${targetFile.nameWithoutExtension}.exe")
            if (exeFile.isRegularFile() && IconExtractor.hasIcon(exeFile)) {
                return exeFile
            }
            // DLL 文件本身也可能包含图标（PE 格式）
            if (targetFile.isRegularFile() && IconExtractor.hasIcon(targetFile)) {
                return targetFile
            }
        }

        if (targetFile.isRegularFile() && targetFile.extension.lowercase() == "exe") {
            return targetFile
        }

        // 2. 搜索匹配模式的 EXE/DLL 文件（PE 格式都可能包含图标）
        val peFiles = outputDir.walk()
            .filter { it.isRegularFile() && (it.extension.lowercase() == "exe" || it.extension.lowercase() == "dll") }
            .toList()

        if (peFiles.isEmpty()) return null

        // 优先选择名称包含游戏模式的 EXE 文件
        for (pattern in definition.iconPatterns) {
            // 先找 EXE
            val matchedExe = peFiles.find {
                it.extension.lowercase() == "exe" &&
                it.name.lowercase().contains(pattern.lowercase()) &&
                IconExtractor.hasIcon(it)
            }
            if (matchedExe != null) return matchedExe

            // 再找 DLL
            val matchedDll = peFiles.find {
                it.extension.lowercase() == "dll" &&
                it.name.lowercase().contains(pattern.lowercase()) &&
                IconExtractor.hasIcon(it)
            }
            if (matchedDll != null) return matchedDll
        }

        // 3. 返回第一个包含图标的 PE 文件（优先 EXE）
        val exeWithIcon = peFiles.filter { it.extension.lowercase() == "exe" }
            .find { IconExtractor.hasIcon(it) }
        if (exeWithIcon != null) return exeWithIcon

        val dllWithIcon = peFiles.filter { it.extension.lowercase() == "dll" }
            .find { IconExtractor.hasIcon(it) }
        if (dllWithIcon != null) return dllWithIcon

        // 4. 如果都没有图标，返回第一个 EXE（尝试提取）
        return peFiles.firstOrNull { it.extension.lowercase() == "exe" }
    }

    /**
     * 复制目录内容
     * @param source 源目录
     * @param target 目标目录
     */
    protected suspend fun copyDirectory(source: Path, target: Path) {
        target.createDirectories()
        source.listDirectoryEntries().forEach { file ->
            currentCoroutineContext().ensureActive()
            val destination = target.resolve(file.fileName)
            if (file.isDirectory(NOFOLLOW_LINKS)) {
                copyDirectory(file, destination)
            } else {
                file.copyTo(destination, NOFOLLOW_LINKS, REPLACE_EXISTING)
            }
        }
    }

    /**
     * 从 GameDefinition 创建 GameItem
     *
     * @param definition 游戏定义
     * @param storageRootDir 存储根目录（由 GameManager 创建的目录）
     * @param actualGameDir 实际游戏文件所在目录（可能是 storageRootDir 的子目录）
     * @param iconPath 图标文件路径
     */
    private fun createGameItem(
        definition: GameDefinition,
        storageRootDir: Path,
        actualGameDir: Path,
        iconPath: Path?
    ): GameItem {
        // 使用目录名作为存储 ID（与 GameManager 保持一致）
        val storageId = storageRootDir.name

        val gameExePathRelative = storageRootDir.relativize(actualGameDir.resolve(definition.launchTarget)).toString()
        val iconPathRelative = iconPath?.let { storageRootDir.relativize(it).toString() }

        Timber.i("Creating GameItem: id=$storageId, displayedName=${definition.displayName}, " + "gameExePathRelative=$gameExePathRelative, iconPathRelative=$iconPathRelative")

        return GameItem(
            id = storageId,  // 使用目录名作为存储 ID
            displayedName = definition.displayName,
            displayedDescription = "",
            gameId = definition.gameId,
            gameExePathRelative = gameExePathRelative,
            iconPathRelative = iconPathRelative,
            modLoaderEnabled = definition.isModLoader,
            gameEnvVars = definition.gameEnvVars
        )
    }
}
