package com.app.ralaunch.utils.mods

import com.app.ralaunch.models.GameItem
import com.app.ralaunch.utils.env.EnvVars
import com.app.ralaunch.utils.env.baseEnvironment
import com.app.ralaunch.utils.env.interpolate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.Path

/** One switch per installed package, even when the package declares several modules. */
internal data class LocalMod(
    val id: String,
    val enabled: Boolean,
    val modules: List<ModModule> = emptyList(),
    val invalid: Boolean = false,
    val description: String? = null,
    /** Encoded thumbnail bytes, independent of the adapter's storage format. */
    val icon: ByteArray? = null
) {
    val name = modules.joinToString { it.label }.ifEmpty { id }
    val hasIssues = modules.any { module -> module.dependencies.any { it.hasIssue } }
}

internal data class ModModule(
    val name: String,
    val version: String?,
    val dependencies: List<ModDependency> = emptyList()
) {
    val label get() = version?.let { "$name $it" } ?: name
}

internal enum class DependencyStatus { Available, BuiltIn, Missing, Disabled, Incompatible }

internal data class ModDependency(
    val name: String,
    val version: String?,
    val optional: Boolean = false,
    val status: DependencyStatus = DependencyStatus.Missing
) {
    val hasIssue get() = when (status) {
        DependencyStatus.Missing, DependencyStatus.Disabled -> !optional
        DependencyStatus.Incompatible -> true
        else -> false
    }
}

/** Blocking operations on one installation's mod store. The caller owns the input stream. */
internal interface LocalMods {
    fun list(): List<LocalMod>
    fun setEnabled(id: String, enabled: Boolean)
    fun install(fileName: String, source: InputStream)
    fun remove(id: String)
}

internal object ModManager {
    private class Adapter(val remote: RemoteSource? = null, val open: (GameItem) -> LocalMods)

    private val adapters = mapOf(
        "Everest" to Adapter(EverestSource) { game -> EverestMods(everestDirectory(game)) }
    )
    val sources = adapters.mapNotNull { (id, adapter) -> adapter.remote?.let { id to it } }.toMap()

    private val changes = MutableStateFlow(0)
    val revision = changes.asStateFlow()

    // Different installations can share the same XDG directory. Serialize mutations, not downloads.
    @Synchronized
    fun change(action: () -> Unit) {
        action()
        changes.value++
    }

    fun supports(game: GameItem) = game.modLoaderEnabled && game.gameId in adapters

    fun open(game: GameItem): LocalMods {
        require(supports(game))
        return adapters.getValue(game.gameId).open(game)
    }
}

// Resolve per installation, never per loader: two versions may share a loader but not its data.
internal fun everestDirectory(game: GameItem): Path {
    val gameDir = Path(requireNotNull(game.gameExePathFull)).toRealPath().parent
    val base = baseEnvironment(gameDir)
    return everestDirectory(gameDir, base + game.gameEnvVars.interpolate(base))
}

/** Mirrors Everest.SetupPaths and Loader's EVEREST_MODDIR override. */
internal fun everestDirectory(gameDir: Path, env: EnvVars): Path {
    fun path(key: String) = env[key]?.takeIf { it.isNotEmpty() }?.let { gameDir.resolve(it).normalize() }
    path("EVEREST_MODDIR")?.let { return it }
    val data = path("EVEREST_DATA_DIR") ?: if (Files.isRegularFile(gameDir.resolve("EverestXDGFlag"))) {
        val home = path("XDG_DATA_HOME") ?: requireNotNull(path("HOME")).resolve(".local/share")
        home.resolve("Everest")
    } else gameDir
    return data.resolve("Mods")
}
