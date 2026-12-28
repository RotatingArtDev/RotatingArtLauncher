package com.app.ralaunch.utils.installer

import com.app.ralaunch.models.GameItem
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.modules.PatchModuleHandler
import com.app.ralaunch.utils.modules.StaticPatchModuleHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/** 安装任务随调用协程取消；每次安装独立分配目录，保存成功才提交。 */
object GameInstaller {
    private val updateMutex = Mutex()

    sealed interface Result {
        data class Success(val gameItem: GameItem) : Result
        data class Failure(val message: String, val cause: Throwable) : Result
    }

    fun detectGame(file: GameFile): GameDetectResult? = file.gameMatch?.second

    fun detectModLoader(file: GameFile): ModLoaderDetectResult? = file.modLoaderMatch?.second

    suspend fun install(
        gameFile: GameFile,
        modLoaderFile: GameFile? = null,
        callback: (InstallProgress) -> Unit = {}
    ): Result = runInstall { install(InstallPlan.resolve(gameFile, modLoaderFile), callback) }

    fun canUpdateModLoader(game: GameItem): Boolean =
        game.modLoaderEnabled && InstallPluginRegistry.supportsLoader(game.gameId)

    suspend fun updateModLoader(
        id: String,
        file: GameFile,
        callback: (InstallProgress) -> Unit = {}
    ): Result = runInstall {
        val (plugin, match) = requireNotNull(file.modLoaderMatch) { Strings.main.invalidModLoader }
        require(file.gameMatch == null) { Strings.main.invalidModLoader }
        updateMutex.withLock {
            val game = requireNotNull(GameManager.get(id)) { Strings.main.gameNotFound(id) }
            require(game.modLoaderEnabled && match.definition.gameId == game.gameId) {
                Strings.importScreen.incompatibleModLoader
            }
            val root = GameManager.directory(id)
            val executable = root.resolve(game.gameExePathRelative).toRealPath()
            require(executable.startsWith(root) && executable.name == plugin.loader.launchTarget && executable.isRegularFile()) {
                Strings.importScreen.incompatibleModLoader
            }
            val context = currentCoroutineContext()
            plugin.updateModLoader(file, executable.parent) { event ->
                if (event.canCancel) context.ensureActive()
                callback(event)
            }
            Result.Success(game)
        }
    }

    private suspend fun runInstall(action: suspend () -> Result.Success): Result = withContext(Dispatchers.IO) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            Result.Failure(e.message ?: Strings.installer.failed, e)
        }
    }

    @OptIn(ExperimentalPathApi::class)
    private suspend fun install(plan: InstallPlan, callback: (InstallProgress) -> Unit): Result.Success {
        val context = currentCoroutineContext()
        context.ensureActive()
        val root = withContext(NonCancellable) { GameManager.createDirectory(plan.definition.gameId) }
        var committed = false
        try {
            context.ensureActive()
            val item = plan.plugin.install(plan, root) { progress ->
                context.ensureActive()
                callback(progress)
            }
            check(item.id == root.fileName.toString())
            context.ensureActive()
            callback(InstallProgress(Strings.installer.finishing, 98, canCancel = false))
            registerApplicableModules(item)
            context.ensureActive()
            // 保存后不能再因取消而删除已登记的目录。
            val saved = withContext(NonCancellable) {
                GameManager.save(item).also { committed = true }
            }
            applyStaticPatches(saved.gameId, root.resolve(saved.gameExePathRelative).parent)
            // 提交已经完成，观察者异常不应把成功的安装报告为失败。
            try {
                callback(InstallProgress(Strings.installer.complete, 100, canCancel = false))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "通知安装完成失败")
            }
            return Result.Success(saved)
        } finally {
            if (!committed) {
                try {
                    root.deleteRecursively()
                } catch (e: Exception) {
                    Timber.e(e, "清理未完成的安装目录失败: %s", root)
                }
            }
        }
    }

    /**
     * 把所有对该游戏适用的补丁模块（[PatchModuleHandler]，targetGames 含 "*" 或该 gameId）
     * 自动注册进 [GameItem.enabledModules]，新装游戏默认全量启用适用补丁。
     * 模块总开关（[com.app.ralaunch.models.ModuleItem.enabled]）不在此处改动：
     * 用户显式禁用的模块仍登记为该游戏启用，由启动链路按总开关二次过滤。
     */
    private fun registerApplicableModules(gameItem: GameItem) {
        try {
            val applicableIds = PatchModuleHandler.getApplicablePatches(gameItem.gameId).map { it.id }
            if (applicableIds.isEmpty()) return
            gameItem.enabledModules = (gameItem.enabledModules + applicableIds).distinct()
            Timber.i("已自动注册 %d 个适用补丁模块为启用: %s", applicableIds.size, applicableIds)
        } catch (e: Exception) {
            Timber.e(e, "注册适用补丁模块失败")
        }
    }

    /** 新装时处理游戏目录，更新时只处理暂存的加载器文件，启动阶段不再执行。 */
    internal fun applyStaticPatches(gameId: String, gameDirectory: Path, payload: Path = gameDirectory) {
        try {
            val patches = StaticPatchModuleHandler.getApplicableAndEnabledStaticPatches(gameId)
            if (patches.isEmpty()) return
            val replacedCount = StaticPatchModuleHandler.applyToGameDirectory(patches, gameDirectory, payload)
            Timber.i("已应用 ${patches.size} 个静态补丁，替换了 $replacedCount 个文件")
        } catch (e: Exception) {
            Timber.e(e, "应用静态补丁失败")
        }
    }
}
