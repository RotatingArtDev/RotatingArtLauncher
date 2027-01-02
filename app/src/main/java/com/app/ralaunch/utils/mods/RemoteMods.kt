package com.app.ralaunch.utils.mods

import com.app.ralaunch.models.GameItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.io.File

@Serializable
internal data class RemoteMod(
    val id: String,
    val version: String,
    val url: String,
    val size: Long,
    @Transient val dependencies: List<ModDependency> = emptyList(),
    val hash: String? = null
)

internal fun interface RemoteCatalog {
    fun load(cacheDir: File, refresh: Boolean): List<RemoteMod>
}

/** Loader-specific policy. The browser and queue never assume ZIPs or a version scheme. */
internal interface RemoteSource : RemoteCatalog {
    val metadata: ModMetadata? get() = null
    fun builtIn(name: String): Boolean
    fun newer(candidate: String, installed: String?): Boolean
    fun satisfies(dependency: ModDependency, version: String?): Boolean
    fun install(game: GameItem, mod: RemoteMod, file: File)
}

internal object EverestSource : RemoteSource, RemoteCatalog by EverestCatalog {
    override val metadata = EverestMetadata()
    override fun builtIn(name: String) = name in everestBuiltIns
    override fun satisfies(dependency: ModDependency, version: String?) = everestCompatible(dependency.version, version)
    override fun newer(candidate: String, installed: String?): Boolean {
        val next = everestVersion(candidate) ?: return false
        val current = everestVersion(installed) ?: return false
        for (i in 0..3) {
            val diff = (next.getOrNull(i) ?: -1).compareTo(current.getOrNull(i) ?: -1)
            if (diff != 0) return diff > 0
        }
        return false
    }

    override fun install(game: GameItem, mod: RemoteMod, file: File) =
        EverestMods(everestDirectory(game)).installRemote(mod, file.toPath())
}

internal data class ModPlan(
    val files: List<RemoteMod>,
    val unavailable: Set<String>,
    val disabled: Set<String>
)

/** Visit even up-to-date modules: their required dependencies may be missing or outdated. */
internal fun RemoteSource.plan(
    root: RemoteMod,
    catalog: Map<String, RemoteMod>,
    local: List<LocalMod>
): ModPlan {
    val installed = local.flatMap { it.modules }.associateBy { it.name }
    val disabled = local.filterNot { it.enabled }.flatMap { it.modules }.mapTo(mutableSetOf()) { it.name }
    val unavailable = linkedSetOf<String>()
    val visited = mutableSetOf<String>()
    val files = mutableListOf<RemoteMod>()
    val stack = ArrayDeque<Pair<String, Boolean>>()
    stack.add(root.id to false)
    while (stack.isNotEmpty()) {
        val (id, expanded) = stack.removeLast()
        val existing = installed[id]
        val remote = catalog[id]
        val update = remote != null && (existing == null || newer(remote.version, existing.version))
        if (expanded) {
            if (update) files.add(remote)
            continue
        }
        if (!visited.add(id)) continue
        stack.add(id to true)
        val dependencies = if (update) remote.dependencies else existing?.dependencies.orEmpty()
        for (dep in dependencies) {
            if (dep.optional || builtIn(dep.name)) continue
            val current = installed[dep.name]
            val candidate = catalog[dep.name]
            val available = when {
                candidate != null && (current == null || newer(candidate.version, current.version)) -> satisfies(dep, candidate.version)
                current != null -> satisfies(dep, current.version)
                else -> false
            }
            if (!available) unavailable.add(dep.name)
            stack.add(dep.name to false)
        }
    }
    return ModPlan(files.distinctBy { it.url }, unavailable, disabled.intersect(visited))
}
