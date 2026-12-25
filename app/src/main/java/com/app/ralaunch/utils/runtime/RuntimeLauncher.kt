package com.app.ralaunch.utils.runtime

import com.app.ralaunch.core.config.AppConfig
import com.app.ralaunch.utils.env.AndroidProcess
import com.app.ralaunch.utils.env.EnvVars
import com.app.ralaunch.utils.env.runtimeEnvironment
import com.app.ralaunch.utils.env.withEnvironment
import timber.log.Timber
import java.nio.file.Path

data class LaunchResult(val exitCode: Int, val error: String? = null)

object RuntimeLauncher {
    @Synchronized
    fun launch(
        executable: Path,
        arguments: List<String> = emptyList(),
        runtime: RuntimeSelection = RuntimeSelection(),
        environment: EnvVars = emptyMap()
    ): LaunchResult = try {
        val path = executable.toAbsolutePath().normalize()
        val installation = RuntimeManager.requireInstalled(path, runtime)
        val backend = checkNotNull(RuntimeManager.backend(runtime.type))
        val settings = AppConfig.value
        val defaults = runtimeEnvironment(path.parent, installation, settings)
        AndroidProcess.withEnvironment(path.parent, defaults + environment) {
            backend.execute(installation, settings, path, arguments)
        }
    } catch (e: Exception) {
        Timber.e(e, "Runtime launch failed")
        LaunchResult(-1, e.message)
    } catch (e: LinkageError) {
        Timber.e(e, "Runtime library loading failed")
        LaunchResult(-1, e.message)
    }
}
