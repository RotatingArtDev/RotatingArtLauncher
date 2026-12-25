package com.app.ralaunch.utils.renderers

import android.os.Build
import com.app.ralaunch.strings.StringsResource.Strings

internal object ZinkRenderer : Renderer(
    id = "zink",
    name = { Strings.settings.renderer.zink },
    description = { Strings.settings.renderer.zinkDesc },
    eglLibrary = "libOSMesa.so",
    minSdk = Build.VERSION_CODES.N,
    forceEs3 = false
) {
    override val variables = mapOf(
        "RALCORE_RENDERER" to "vulkan_zink",
        "GALLIUM_DRIVER" to "zink",
        "MESA_LOADER_DRIVER_OVERRIDE" to "zink",
        "MESA_GL_VERSION_OVERRIDE" to "4.3",
        "MESA_GLSL_VERSION_OVERRIDE" to "430",
        "MESA_NO_ERROR" to "1",
        "ZINK_DESCRIPTORS" to "auto",
        "TU_DEBUG" to "log",
        "MESA_LOG" to "debug",
        "MESA_DEBUG" to "1",
        "LIBGL_DEBUG" to "verbose"
    )
}
