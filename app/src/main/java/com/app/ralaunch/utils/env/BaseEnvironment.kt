package com.app.ralaunch.utils.env

import android.os.Environment
import com.app.ralaunch.RaLaunchApp
import com.app.ralaunch.core.model.AppSettings
import com.app.ralaunch.utils.runtime.RuntimeManager
import timber.log.Timber
import java.nio.file.Path

internal fun baseEnvironment(fallback: Path): EnvVars = buildMap {
    val context = RaLaunchApp.getAppContext()
    val external = Environment.getExternalStorageDirectory()
    val home = try {
        val dir = external.resolve("RALauncher")
        if (!dir.isDirectory) check(dir.mkdirs() || dir.isDirectory)
        dir.resolve(".nomedia").createNewFile()
        dir.absolutePath
    } catch (e: Exception) {
        Timber.w(e, "Using executable directory as HOME")
        fallback.toString()
    }
    put("PACKAGE_NAME", context.packageName)
    put("EXTERNAL_STORAGE_DIRECTORY", external.path)
    put("HOME", home)
    put("XDG_DATA_HOME", home)
    put("XDG_CONFIG_HOME", home)
    put("XDG_CACHE_HOME", context.cacheDir.absolutePath)
    put("TMPDIR", context.cacheDir.absolutePath)
    val nativeDir = context.applicationInfo.nativeLibraryDir
    put("RALCORE_NATIVEDIR", nativeDir)
    val libs = context.filesDir.resolve("runtime_libs")
    if (libs.isDirectory) {
        put("RALCORE_RUNTIMEDIR", libs.absolutePath)
        val inherited = AndroidProcess["LD_LIBRARY_PATH"]?.takeIf { it.isNotEmpty() }
        put("LD_LIBRARY_PATH", listOfNotNull(libs.absolutePath, nativeDir, inherited).joinToString(":"))
    }
}

internal fun runtimeEnvironment(
    directory: Path,
    installation: RuntimeManager.InstalledRuntime,
    settings: AppSettings
): EnvVars = baseEnvironment(directory) +
    checkNotNull(RuntimeManager.backend(installation.type)).environment(installation, settings)
