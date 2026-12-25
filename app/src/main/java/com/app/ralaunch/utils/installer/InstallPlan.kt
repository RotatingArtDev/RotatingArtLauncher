package com.app.ralaunch.utils.installer

import com.app.ralaunch.strings.StringsResource.Strings

/** 每个插件负责一种游戏及其加载器。先验证组合，再分配安装目录。 */
class InstallPlan private constructor(
    internal val plugin: GameInstallPlugin,
    val gameFile: GameFile,
    val modLoaderFile: GameFile?,
    val definition: GameDefinition
) {
    companion object {
        internal fun resolve(gameFile: GameFile, modLoaderFile: GameFile?): InstallPlan {
            val (plugin, game) = requireNotNull(gameFile.gameMatch) { Strings.importScreen.unsupportedGameFile }
            val loader = modLoaderFile?.let { file ->
                val (owner, result) = requireNotNull(file.modLoaderMatch) {
                    Strings.importScreen.unsupportedModLoaderFile
                }
                require(owner === plugin) { Strings.importScreen.incompatibleModLoader }
                result
            }
            return InstallPlan(plugin, gameFile, modLoaderFile, loader?.definition ?: game.definition)
        }
    }
}
