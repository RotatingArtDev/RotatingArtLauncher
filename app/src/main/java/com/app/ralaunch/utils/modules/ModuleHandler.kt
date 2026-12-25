package com.app.ralaunch.utils.modules

import com.app.ralaunch.models.ModuleItem
import com.app.ralaunch.utils.ModuleManager
import kotlinx.serialization.json.JsonObject

/** 一个类型对应一个解码器；返回 null 只跳过该类型，不影响同包的其他类型。 */
open class ModuleHandler<T : Any>(
    val type: String,
    val decode: (ModuleItem, JsonObject) -> T?
) {
    /** 按模块顺序返回该类型所有可解码的已安装项，包括已禁用的项。 */
    fun all(): List<T> = ModuleManager[this]
}

/** 每次初始化独立构建，按声明顺序注册，同名的后者覆盖前者。 */
class ModuleHandlers {
    private val handlers = mutableMapOf<String, ModuleHandler<*>>()

    operator fun ModuleHandler<*>.unaryPlus() {
        require(type.isNotBlank())
        handlers[type] = this
    }

    internal fun snapshot() = handlers.toMap()
}

internal fun ModuleHandlers.builtIns() {
    +PatchModuleHandler
    +StaticPatchModuleHandler
    +LibraryProviderModuleHandler
}
