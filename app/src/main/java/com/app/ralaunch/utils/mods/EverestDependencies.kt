package com.app.ralaunch.utils.mods

internal val everestBuiltIns = setOf("Everest", "EverestCore", "API", "Celeste")

/** Everest resolves dependencies by exact module name, not by archive name. */
internal fun resolveEverestDependencies(mods: List<LocalMod>): List<LocalMod> {
    val installed = mods.flatMap { it.modules }.mapTo(mutableSetOf()) { it.name }
    val enabled = mods.filter { it.enabled }.flatMap { it.modules }.groupBy { it.name }

    fun resolve(dep: ModDependency): ModDependency {
        val providers = enabled[dep.name]
        val status = when {
            dep.name in everestBuiltIns -> DependencyStatus.BuiltIn
            dep.name !in installed -> DependencyStatus.Missing
            providers == null -> DependencyStatus.Disabled
            providers.any { everestCompatible(dep.version, it.version) } -> DependencyStatus.Available
            else -> DependencyStatus.Incompatible
        }
        return dep.copy(status = status)
    }

    return mods.map { mod ->
        mod.copy(modules = mod.modules.map { module ->
            module.copy(dependencies = module.dependencies.map(::resolve))
        })
    }
}

// EverestModuleMetadata defaults to 1.0. System.Version treats omitted build/revision as -1.
internal fun everestVersion(value: String?): List<Int>? {
    val parts = (value ?: "1.0").substringBefore('-').split('.')
    if (parts.size !in 2..4) return null
    return parts.map { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: return null }
}

internal fun everestCompatible(required: String?, installed: String?): Boolean {
    val actual = everestVersion(installed) ?: return false
    if (actual[0] == 0 && actual[1] == 0) return true
    val expected = everestVersion(required) ?: return false
    if (actual[0] != expected[0]) return false
    for (index in 1..3) {
        val comparison = (actual.getOrNull(index) ?: -1).compareTo(expected.getOrNull(index) ?: -1)
        if (comparison != 0) return comparison > 0
    }
    return true
}
