package com.app.ralaunch.utils.installer

import com.app.ralaunch.strings.StringsResource.Strings
import kotlinx.serialization.Serializable

/**
 * 游戏定义
 * 定义游戏的基本信息和启动配置
 */
@Serializable
data class GameDefinition(
    /** 显示名称 */
    val displayName: String,

    /** 启动目标（相对路径，如 "Celeste.exe"） */
    val launchTarget: String,

    /** 图标搜索模式（用于自动查找图标） */
    val iconPatterns: List<String>,

    /** 是否为模组加载器 */
    val isModLoader: Boolean = false,

    /** 游戏类型ID（用于唯一标识游戏类型） */
    val gameId: String,

    /** 安装时写入游戏配置的默认环境变量 */
    val gameEnvVars: Map<String, String?> = emptyMap()
) {
    /** 导入页已单独展示游戏名，加载器只显示自身名称。 */
    val detectedName: String get() = if (isModLoader) gameId else displayName

    companion object {
        // Celeste 游戏定义
        val CELESTE get() = GameDefinition(
            displayName = Strings.installer.gameTitles.celeste,
            launchTarget = "Celeste.exe",
            iconPatterns = listOf("Celeste"),
            isModLoader = false,
            gameId = "Celeste"
        )

        // Everest Mod Loader 定义
        val EVEREST get() = GameDefinition(
            displayName = Strings.installer.gameTitles.everest,
            launchTarget = "Celeste.dll",
            iconPatterns = listOf("Celeste"),
            isModLoader = true,
            gameId = "Everest"
        )

        // Terraria 游戏定义
        val TERRARIA get() = GameDefinition(
            displayName = Strings.installer.gameTitles.terraria,
            launchTarget = "Terraria.exe",
            iconPatterns = listOf("Terraria"),
            isModLoader = false,
            gameId = "Terraria"
        )

        // tModLoader 定义
        val TMODLOADER get() = GameDefinition(
            displayName = Strings.installer.gameTitles.tModLoader,
            launchTarget = "tModLoader.dll",
            iconPatterns = listOf("tModLoader", "Terraria"),
            isModLoader = true,
            gameId = "tModLoader"
        )

        // Stardew Valley 游戏定义
        val STARDEW_VALLEY get() = GameDefinition(
            displayName = Strings.installer.gameTitles.stardewValley,
            launchTarget = "Stardew Valley.exe",
            iconPatterns = listOf("Stardew Valley", "StardewValley"),
            isModLoader = false,
            gameId = "StardewValley"
        )

        // SMAPI Mod Loader 定义
        val SMAPI get() = GameDefinition(
            displayName = Strings.installer.gameTitles.smapi,
            launchTarget = "StardewModdingAPI.dll",
            iconPatterns = listOf("Stardew Valley", "StardewValley", "SMAPI"),
            isModLoader = true,
            gameId = "SMAPI",
            gameEnvVars = mapOf("SMAPI_MODS_PATH" to "{XDG_DATA_HOME}/Stardew Valley/Mods")
        )
    }
}
