package com.app.ralaunch.utils.runtime

import com.app.ralaunch.models.AppSettings
import com.app.ralaunch.utils.env.EnvVars
import com.app.ralaunch.utils.runtime.RuntimeManager.InstalledRuntime
import java.nio.file.Path

/** 每个后端负责自己的安装布局和执行入口，不直接修改进程环境。 */
internal interface RuntimeBackend {
    fun criticalFiles(root: Path, version: String): Map<Path, Long>
    fun isValid(root: Path, version: String): Boolean
    fun canImport(root: Path, version: String): Boolean
    fun environment(installation: InstalledRuntime, settings: AppSettings): EnvVars
    fun execute(
        installation: InstalledRuntime,
        settings: AppSettings,
        executable: Path,
        arguments: List<String>
    ): LaunchResult
}
