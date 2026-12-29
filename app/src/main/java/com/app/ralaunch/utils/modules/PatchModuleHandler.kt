package com.app.ralaunch.utils.modules

import android.content.Context
import com.app.ralaunch.RALApp
import com.app.ralaunch.utils.extractor.AssetExtractor
import com.app.ralaunch.config.AppConstants
import com.app.ralaunch.models.ModuleItem
import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.ModuleManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.createDirectories

/**
 * 补丁模块处理器：无状态的补丁查询/安装门面（单例，直接调用）。
 *
 * 安装、登记、启停（总开关）与删除统一走 [ModuleManager]；本 handler 只从
 * [ModuleItem.typeConfigs] 解析补丁专属字段并提供查询。补丁按游戏的启用状态存于各游戏
 * [com.app.ralaunch.models.GameItem.enabledModules]（显式开启模型，默认空 = 未启用），
 * handler 不持有任何自有配置文件。
 *
 * 补丁生效条件 = targetGames 匹配 ∧ id ∈ 游戏 enabledModules ∧ [ModuleItem.enabled]。
 */
object PatchModuleHandler : ModuleHandler<Patch>("patch", { module, config ->
    PatchManifest.fromMeta(config)?.let { Patch(module, it) }
}) {
    private const val BUILT_IN_PATCH_ASSET_DIR = "patches"

    /** 对指定游戏适用的补丁（targetGames 含 "*" 或该 gameId），按 priority 降序。 */
    fun getApplicablePatches(gameId: String): List<Patch> =
        all()
            .filter { it.manifest.targetGames.any { g -> g == "*" || g == gameId } }
            .sortedByDescending { it.manifest.priority }

    /**
     * 启动链路查询（签名与旧 PatchManager 一致，调用方零改动）。
     * 按 (gameId, gameAsmPath 绝对路径归一化) 匹配 GameItem，取其 enabledModules；
     * 匹配不到游戏（未登记的直接启动）或列表为空 → 无补丁生效。
     */
    fun getApplicableAndEnabledPatches(gameId: String, gameAsmPath: Path): List<Patch> {
        val asmKey = gameAsmPath.toAbsolutePath().normalize()
        val enabledIds = GameManager.currentGames.firstOrNull { game ->
            game.gameId == gameId && game.gameExePathFull?.let {
                Paths.get(it).toAbsolutePath().normalize() == asmKey
            } == true
        }?.enabledModules?.toSet() ?: emptySet()
        return getApplicablePatches(gameId).filter { it.module.enabled && it.id in enabledIds }
    }

    /** 返回 id 命中的补丁，顺序跟随 [patchIds]。 */
    fun getPatchesByIds(patchIds: List<String>): List<Patch> =
        all().filter { patchIds.contains(it.id) }.sortedBy { patchIds.indexOf(it.id) }

    /** 逐个读取内置 ZIP，不将补丁包复制到临时目录。 */
    suspend fun installBuiltInPatches(context: Context, forceReinstall: Boolean = false) =
        withContext(Dispatchers.IO) {
            val assets = context.assets
            assets.list(BUILT_IN_PATCH_ASSET_DIR).orEmpty()
                .filter { it.endsWith(".zip", ignoreCase = true) }
                .sorted()
                .forEach { name ->
                    try {
                        val bytes = assets.open("$BUILT_IN_PATCH_ASSET_DIR/$name").use { it.readBytes() }
                        val module = ModuleManager.installBuiltInZip(bytes, forceReinstall)
                        Timber.i(
                            "Built-in patch processed: %s (id: %s, version: %s)",
                            name, module.id, module.version
                        )
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to install built-in patch: %s", name)
                    }
                }
        }

    private const val BOOTSTRAP_ASSEMBLY_NAME = "RAL.Bootstrap.CoreCLR.dll"
    private const val BOOTSTRAP_ASSET_PATH = "bootstrap/RAL.Bootstrap.CoreCLR.dll"

    /**
     * Bootstrap 程序集落盘路径（filesDir/bootstrap/RAL.Bootstrap.CoreCLR.dll，
     * 由 [deployBootstrapAssembly] 在应用初始化时写入）。
     */
    fun bootstrapAssemblyFile(): Path =
        Paths.get(
            RALApp.instance().filesDir.absolutePath,
            AppConstants.Dirs.BOOTSTRAP,
            BOOTSTRAP_ASSEMBLY_NAME
        )

    /**
     * 从 APK assets/bootstrap 部署 RAL.Bootstrap.CoreCLR 程序集到 filesDir
     * （应用初始化时调用，不在游戏启动链路）。
     * 每次覆盖写入以跟随 APK 更新；失败打日志返回 false（游戏届时无补丁启动）。
     */
    fun deployBootstrapAssembly(): Boolean = try {
        val target = bootstrapAssemblyFile()
        target.parent?.createDirectories()
        AssetExtractor.copyAssetToFile(RALApp.instance(), BOOTSTRAP_ASSET_PATH, target)
        Timber.i("Bootstrap assembly deployed: $target")
        true
    } catch (e: Exception) {
        Timber.e(e, "Failed to deploy RAL.Bootstrap.CoreCLR.dll")
        false
    }
}
