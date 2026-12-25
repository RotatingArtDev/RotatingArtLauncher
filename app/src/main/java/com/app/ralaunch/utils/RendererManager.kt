package com.app.ralaunch.utils

import android.os.Build
import com.app.ralaunch.RaLaunchApp
import com.app.ralaunch.utils.renderers.NativeRenderer
import com.app.ralaunch.utils.renderers.Renderer
import com.app.ralaunch.utils.renderers.Renderers
import com.app.ralaunch.utils.renderers.builtIns
import java.io.File

/** 每个进程初始化一次。运行库可能在初始化后才解压，兼容性在查询时判断。 */
internal object RendererManager {
    private var nativeDir: File? = null
    private lateinit var runtimeDir: File
    private var sdk = 0
    private var renderers: Map<String, Renderer> = emptyMap()

    fun initialize(
        nativeDir: File? = RaLaunchApp.getAppContext().applicationInfo.nativeLibraryDir?.let(::File),
        runtimeDir: File = RaLaunchApp.getAppContext().filesDir.resolve("runtime_libs"),
        sdk: Int = Build.VERSION.SDK_INT,
        register: Renderers.() -> Unit = Renderers::builtIns
    ) {
        val registered = Renderers().apply(register).snapshot()
        this.nativeDir = nativeDir
        this.runtimeDir = runtimeDir
        this.sdk = sdk
        renderers = registered
    }

    operator fun get(id: String?): Renderer? = renderers[id?.trim()]

    fun compatible(): List<Renderer> = renderers.values.filter(::supports)

    fun resolve(globalId: String, overrideId: String? = null): Renderer =
        get(overrideId)?.takeIf(::supports) ?: get(globalId)?.takeIf(::supports) ?: NativeRenderer

    fun libraryPath(name: String): String? =
        (nativeDir?.resolve(name)?.takeIf { it.isFile } ?: runtimeDir.resolve(name).takeIf { it.isFile })
            ?.absolutePath

    private fun supports(renderer: Renderer): Boolean = sdk >= renderer.minSdk &&
        listOfNotNull(renderer.eglLibrary, renderer.glesLibrary).distinct().all { libraryPath(it) != null }
}
