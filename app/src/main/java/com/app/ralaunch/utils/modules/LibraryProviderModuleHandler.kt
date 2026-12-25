package com.app.ralaunch.utils.modules

import com.app.ralaunch.models.ModuleItem
import com.app.ralaunch.utils.ModuleManager
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.nio.file.Path

data class LibraryProvider(val module: ModuleItem, val provides: Set<String>)

private fun decodeProvider(module: ModuleItem, config: JsonObject): LibraryProvider? {
    val names = config["provides"] as? JsonArray ?: return null
    val provides = names.map { name ->
        if (name !is JsonPrimitive || !name.isString || name.content.isBlank()) return null
        name.content
    }.toSet()
    return if (provides.isEmpty()) null else LibraryProvider(module, provides)
}

/** 每个 provider 导出模块根目录。多个包提供同一库时按模块列表顺序选择。 */
object LibraryProviderModuleHandler : ModuleHandler<LibraryProvider>("library_provider", ::decodeProvider) {
    fun directory(library: String): Path? =
        all().firstNotNullOfOrNull { provider ->
            if (provider.module.enabled && library in provider.provides) {
                runCatching { ModuleManager.directory(provider.module.id) }.getOrNull()
            } else null
        }
}
