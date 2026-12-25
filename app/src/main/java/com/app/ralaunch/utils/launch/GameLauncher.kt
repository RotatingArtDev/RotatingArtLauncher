package com.app.ralaunch.utils.launch

import com.app.ralaunch.core.config.AppConfig
import com.app.ralaunch.utils.ThreadAffinityManager
import com.app.ralaunch.utils.env.baseEnvironment
import com.app.ralaunch.utils.env.gameEnvironment
import com.app.ralaunch.utils.env.interpolate
import com.app.ralaunch.utils.env.patchEnvironment
import com.app.ralaunch.utils.env.rendererEnvironment
import com.app.ralaunch.utils.modules.PatchModuleHandler
import com.app.ralaunch.utils.runtime.LaunchResult
import com.app.ralaunch.utils.runtime.RuntimeLauncher
import timber.log.Timber
import kotlin.io.path.Path

object GameLauncher {
    fun launch(request: GameLaunchRequest): LaunchResult = try {
        val executable = Path(request.executable).toAbsolutePath().normalize()
        val settings = AppConfig.value
        val patches = PatchModuleHandler.getApplicableAndEnabledPatches(request.gameId, executable)
        val environment =
            gameEnvironment(settings) +
            patchEnvironment(patches) +
            rendererEnvironment(settings, request.renderer) +
            request.environment.interpolate(baseEnvironment(executable.parent)) // override
        loadGameLibraries()
        if (settings.setThreadAffinityToBigCore)
            ThreadAffinityManager.setThreadAffinityToBigCores()
        RuntimeLauncher.launch(executable, request.arguments, request.runtime, environment)
    } catch (e: Exception) {
        Timber.e(e, "Game preparation failed")
        LaunchResult(-1, e.message)
    }

    private fun loadGameLibraries() {
        // 部分库仅特定游戏需要；单个可选库缺失不应跳过其余库。
        // TODO: 解耦游戏特定依赖lib
        for (name in listOf(
            "fmodL", "fmod", "fmodstudioL", "fmodstudio", "FAudio", "theorafile",
            "SDL2", "main", "openal32", "lwjgl_lz4", "SkiaSharp"
        )) {
            try {
                System.loadLibrary(name)
            } catch (e: UnsatisfiedLinkError) {
                Timber.w(e, "Cannot preload game library: $name")
            }
        }
    }
}
