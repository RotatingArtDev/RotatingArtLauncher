package com.app.ralaunch.utils.renderers

internal open class Renderer(
    val id: String,
    val name: () -> String,
    val description: () -> String,
    val eglLibrary: String? = null,
    val glesLibrary: String? = eglLibrary,
    val minSdk: Int = 0,
    val forceEs3: Boolean = true
) {
    open val variables: Map<String, String> = emptyMap()
}

/** 保留原生回退；其余渲染器按声明顺序注册，同 ID 后者覆盖前者。 */
internal class Renderers {
    private val registered = linkedMapOf<String, Renderer>(NativeRenderer.id to NativeRenderer)

    operator fun Renderer.unaryPlus() {
        require(id.isNotBlank() && id == id.trim()) { "Invalid renderer id: $id" }
        require(id != NativeRenderer.id || this === NativeRenderer) { "Reserved renderer id: $id" }
        registered[id] = this
    }

    fun snapshot() = registered.toMap()
}

internal fun Renderers.builtIns() {
    +Gl4esRenderer
    +Gl4esAngleRenderer
    +MobileGluesRenderer
    +AngleRenderer
    +ZinkRenderer
}
