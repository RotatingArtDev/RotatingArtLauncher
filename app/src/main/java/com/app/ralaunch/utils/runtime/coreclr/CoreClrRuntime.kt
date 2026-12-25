package com.app.ralaunch.utils.runtime.coreclr

import com.app.ralaunch.RaLaunchApp
import com.app.ralaunch.core.model.AppSettings
import com.app.ralaunch.utils.env.EnvVars
import com.app.ralaunch.utils.env.coreClrEnvironment
import com.app.ralaunch.utils.runtime.LaunchResult
import com.app.ralaunch.utils.runtime.RuntimeBackend
import com.app.ralaunch.utils.runtime.RuntimeManager.InstalledRuntime
import com.app.ralaunch.utils.runtime.compareVersions
import timber.log.Timber
import java.nio.file.Path
import kotlin.io.path.isRegularFile

internal object CoreClrRuntime : RuntimeBackend {
    private const val SHARED = "shared/Microsoft.NETCore.App"

    override fun detectVersion(root: Path): String? {
        fun versions(directory: String) = root.resolve(directory).toFile().listFiles().orEmpty()
            .filter { it.isDirectory }.map { it.name }.toSet()

        val host = versions("host/fxr")
        val shared = versions(SHARED)
        return host.intersect(shared).maxWithOrNull(::compareVersions)
            ?: shared.maxWithOrNull(::compareVersions)
            ?: host.maxWithOrNull(::compareVersions)
    }

    override fun isValid(root: Path): Boolean {
        val version = detectVersion(root) ?: return false
        val shared = root.resolve("$SHARED/$version")
        return root.resolve("host/fxr/$version/libhostfxr.so").isRegularFile() &&
            listOf("libcoreclr.so", "libclrjit.so", "libhostpolicy.so").all { shared.resolve(it).isRegularFile() }
    }

    override fun environment(installation: InstalledRuntime, settings: AppSettings): EnvVars {
        val trace = if (settings.verboseLogging) {
            RaLaunchApp.getAppContext().getExternalFilesDir(null)?.resolve("corehost_trace.txt")?.absolutePath
        } else null
        return coreClrEnvironment(settings, installation.rootPath.toString(), trace)
    }

    override fun execute(
        installation: InstalledRuntime,
        settings: AppSettings,
        executable: Path,
        arguments: List<String>
    ): LaunchResult {
        System.loadLibrary("dotnethost")
        System.loadLibrary("main")
        if (settings.verboseLogging) nativeInitCoreHostTraceHooks()
        if (settings.coreClrXiaomiCompatEnabled) nativeInitCoreHostCompatHooks()
        loadLibraries(installation.rootPath.resolve("$SHARED/${installation.version}"))
        val code = nativeDotNetLauncherHostfxrLaunch(
            executable.toString(), arguments.toTypedArray(), installation.rootPath.toString()
        )
        return LaunchResult(code, if (code == 0) null else getNativeDotNetLauncherHostfxrLastErrorMsg())
    }

    private fun loadLibraries(directory: Path) {
        System.load(directory.resolve("libSystem.Native.so").toString())
        for (name in listOf("libSystem.Globalization.Native.so", "libSystem.IO.Compression.Native.so")) {
            try {
                System.load(directory.resolve(name).toString())
            } catch (e: UnsatisfiedLinkError) {
                Timber.w(e, "Optional library unavailable: $name")
            }
        }
        System.load(directory.resolve("libSystem.Security.Cryptography.Native.Android.so").toString())
    }

    private external fun nativeInitCoreHostTraceHooks()
    private external fun nativeInitCoreHostCompatHooks()
    private external fun getNativeDotNetLauncherHostfxrLastErrorMsg(): String
    private external fun nativeDotNetLauncherHostfxrLaunch(assemblyPath: String, args: Array<String>, dotnetRoot: String): Int
}
