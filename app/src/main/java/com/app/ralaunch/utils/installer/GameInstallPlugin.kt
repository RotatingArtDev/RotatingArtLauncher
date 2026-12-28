package com.app.ralaunch.utils.installer

import com.app.ralaunch.models.GameItem
import java.nio.file.Path

/**
 * 游戏安装插件接口
 * 每个游戏/模组加载器都可以实现自己的安装逻辑
 */
interface GameInstallPlugin {

    /**
     * 插件唯一标识
     */
    val pluginId: String

    /**
     * 插件显示名称
     */
    val displayName: String

    /**
     * 支持的游戏定义列表
     */
    val supportedGames: List<GameDefinition>

    /**
     * 检测游戏文件（基于文件内部特征，不依赖文件名）
     * @param gameFile 游戏文件（本地路径或 SAF URI）
     * @return 游戏检测结果，如果不支持返回 null
     */
    fun detectGame(gameFile: GameFile): GameDetectResult?

    /**
     * 检测模组加载器文件（基于文件内部特征，不依赖文件名）
     * @param modLoaderFile 模组加载器文件（本地路径或 SAF URI）
     * @return 模组加载器检测结果，如果不支持返回 null
     */
    fun detectModLoader(modLoaderFile: GameFile): ModLoaderDetectResult?

    /** 在本次安装的独立目录中准备文件；由 GameInstaller 负责提交或回滚。 */
    suspend fun install(
        plan: InstallPlan,
        gameStorageRoot: Path,
        callback: (InstallProgress) -> Unit
    ): GameItem

    /** 此插件对应的加载器。 */
    val loader: GameDefinition

    /** 更新已有安装；[gameDir] 是现有加载器启动文件所在目录。 */
    suspend fun updateModLoader(
        file: GameFile,
        gameDir: Path,
        callback: (InstallProgress) -> Unit
    )
}

data class InstallProgress(
    val message: String,
    val progress: Int,
    val canCancel: Boolean = true,
    val terminal: String? = null
)

/**
 * 游戏检测结果
 */
data class GameDetectResult(
    /** 游戏定义 */
    val definition: GameDefinition,
    /** 检测到的版本（可选） */
    val version: String = ""
)

/**
 * 模组加载器检测结果
 */
data class ModLoaderDetectResult(
    /** 模组加载器定义 */
    val definition: GameDefinition,
    /** 检测到的版本（可选） */
    val version: String = ""
)
