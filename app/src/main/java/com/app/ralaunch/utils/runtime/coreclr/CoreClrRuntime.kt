package com.app.ralaunch.utils.runtime.coreclr

import com.app.ralaunch.RALApp
import com.app.ralaunch.models.AppSettings
import com.app.ralaunch.utils.env.EnvVars
import com.app.ralaunch.utils.env.coreClrEnvironment
import com.app.ralaunch.utils.runtime.LaunchResult
import com.app.ralaunch.utils.runtime.RuntimeBackend
import com.app.ralaunch.utils.runtime.RuntimeManager.InstalledRuntime
import timber.log.Timber
import java.nio.file.Path
import kotlin.io.path.isRegularFile

internal object CoreClrRuntime : RuntimeBackend {
    private const val SYSTEM_NATIVE = "libSystem.Native.so"
    private const val CRYPTO_ANDROID = "libSystem.Security.Cryptography.Native.Android.so"
    private const val SHARED = "shared/Microsoft.NETCore.App"

    private fun coreLibraries(root: Path, version: String): Map<Path, Long> {
        val shared = root.resolve("$SHARED/$version")
        return mapOf(
            root.resolve("host/fxr/$version/libhostfxr.so") to 100_000L,
            shared.resolve("libcoreclr.so") to 1_000_000L,
            shared.resolve("libclrjit.so") to 1_000_000L,
            shared.resolve("libhostpolicy.so") to 100_000L
        )
    }

    override fun criticalFiles(root: Path, version: String): Map<Path, Long> {
        val shared = root.resolve("$SHARED/$version")
        return coreLibraries(root, version) + mapOf(
            shared.resolve(SYSTEM_NATIVE) to 1L,
            shared.resolve(CRYPTO_ANDROID) to 1L
        )
    }

    override fun isValid(root: Path, version: String) = coreLibraries(root, version).keys.all { it.isRegularFile() }

    // 导入时还需检查启动时无条件加载的 Android 库，避免误装桌面版。
    override fun canImport(root: Path, version: String): Boolean {
        // 一个包只允许一个版本，避免 hostfxr 实际选择其他版本。
        for (path in listOf("host/fxr", SHARED)) {
            val directories = root.resolve(path).toFile().listFiles { file -> file.isDirectory }
            if (directories?.singleOrNull()?.name != version) return false
        }
        return criticalFiles(root, version).keys.all { it.isRegularFile() }
    }

    override fun environment(installation: InstalledRuntime, settings: AppSettings): EnvVars {
        val trace = if (settings.verboseLogging) {
            RALApp.context().getExternalFilesDir(null)?.resolve("corehost_trace.txt")?.absolutePath
        } else null
        return coreClrEnvironment(settings, installation.rootPath.toString(), trace)
    }

    override fun execute(
        installation: InstalledRuntime,
        settings: AppSettings,
        executable: Path,
        arguments: List<String>
    ): LaunchResult {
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
        System.load(directory.resolve(SYSTEM_NATIVE).toString())
        for (name in listOf("libSystem.Globalization.Native.so", "libSystem.IO.Compression.Native.so")) {
            try {
                System.load(directory.resolve(name).toString())
            } catch (e: UnsatisfiedLinkError) {
                Timber.w(e, "Optional library unavailable: $name")
            }
        }
        System.load(directory.resolve(CRYPTO_ANDROID).toString())
    }

    private external fun nativeInitCoreHostTraceHooks()
    private external fun nativeInitCoreHostCompatHooks()
    private external fun getNativeDotNetLauncherHostfxrLastErrorMsg(): String
    private external fun nativeDotNetLauncherHostfxrLaunch(
        assemblyPath: String, args: Array<String>, dotnetRoot: String
    ): Int
}
