package com.app.ralaunch.utils.installer

import com.app.ralaunch.config.AppConstants
import com.app.ralaunch.strings.StringsResource.Strings
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import kotlin.io.path.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import timber.log.Timber

/** 适用于直接分发加载器文件的插件，不接管 MiniInstaller 等独立安装器。 */
internal object ModLoaderUpdater {
    @OptIn(ExperimentalPathApi::class)
    suspend fun merge(
        loader: GameDefinition,
        gameDir: Path,
        callback: (InstallProgress) -> Unit,
        prepare: suspend (Path) -> Path
    ) {
        val temp = createTempDirectory(gameDir.parent, "loader_update_")
        val backup = temp.resolve("backup")
        var committed = false
        try {
            val source = prepare(temp.resolve("stage").createDirectory())
            require(source.resolve(loader.launchTarget).isRegularFile(NOFOLLOW_LINKS)) { Strings.main.invalidModLoader }
            GameInstaller.applyStaticPatches(loader.gameId, source)
            // 更新包不能覆盖启动器管理的安装信息。
            require(!source.resolve(AppConstants.Files.GAME_INFO).exists(NOFOLLOW_LINKS)) { Strings.main.invalidModLoader }
            callback(InstallProgress(Strings.installer.finishing, 98, canCancel = false))
            currentCoroutineContext().ensureActive()
            // 提交期间不再挂起，发生异常时先恢复已替换的文件。
            replaceFiles(source, gameDir, backup)
            committed = true
        } finally {
            runCatching {
                if (committed || !backup.exists() || backup.walk().none()) temp.deleteRecursively()
                else Timber.e("回滚未完成，保留备份: %s", backup)
            }.onFailure { Timber.w(it, "清理加载器更新目录失败") }
        }
    }

    private fun replaceFiles(source: Path, target: Path, backup: Path) {
        val changed = mutableListOf<Path>()
        val created = mutableListOf<Path>()
        try {
            for (file in source.walk().toList()) {
                val relative = source.relativize(file)
                require(file.isRegularFile(NOFOLLOW_LINKS)) { Strings.main.invalidModLoader }
                var parent = target
                for (part in relative.parent ?: emptyList<Path>()) {
                    parent = parent.resolve(part)
                    if (!parent.exists(NOFOLLOW_LINKS)) created.add(parent.createDirectory())
                    require(parent.isDirectory(NOFOLLOW_LINKS)) { Strings.main.invalidModLoader }
                }
                val destination = target.resolve(relative)
                if (destination.exists(NOFOLLOW_LINKS)) {
                    require(destination.isRegularFile(NOFOLLOW_LINKS)) { Strings.main.invalidModLoader }
                    val old = backup.resolve(relative)
                    old.parent.createDirectories()
                    destination.moveTo(old)
                }
                changed.add(relative)
                file.moveTo(destination)
            }
        } catch (e: Exception) {
            for (relative in changed.asReversed()) {
                val destination = target.resolve(relative)
                val old = backup.resolve(relative)
                runCatching {
                    if (old.exists()) old.moveTo(destination, overwrite = true) else destination.deleteIfExists()
                }.onFailure { e.addSuppressed(it) }
            }
            created.asReversed().forEach { dir -> runCatching { dir.deleteIfExists() }.onFailure { e.addSuppressed(it) } }
            throw e
        }
    }
}
