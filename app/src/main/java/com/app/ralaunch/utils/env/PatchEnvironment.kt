package com.app.ralaunch.utils.env

import com.app.ralaunch.utils.modules.LibraryProviderModuleHandler
import com.app.ralaunch.utils.modules.Patch
import com.app.ralaunch.utils.modules.PatchModuleHandler
import timber.log.Timber
import kotlin.io.path.exists

/** RAL_PATCHES 按补丁优先级保留首次出现的 ID 和程序集路径。 */
internal fun encodePatches(patches: List<Patch>): String = patches
    .distinctBy { it.id }
    .map { it.getEntryAssemblyAbsolutePath().toString() }
    .distinct()
    .joinToString(":")

fun patchEnvironment(patches: List<Patch>): EnvVars {
    val encoded = patches.takeIf { it.isNotEmpty() }?.let(::encodePatches)
    val bootstrap = encoded?.let { PatchModuleHandler.bootstrapAssemblyFile() }?.takeIf { it.exists() }
    if (encoded != null && bootstrap == null) Timber.e("Bootstrap assembly missing, launching unpatched")
    return mapOf(
        "DOTNET_STARTUP_HOOKS" to bootstrap?.toString(),
        "RAL_PATCHES" to encoded,
        "MONOMOD_PATH" to LibraryProviderModuleHandler.directory("monomod")?.toString()
    )
}
