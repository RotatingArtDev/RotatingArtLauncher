package com.app.ralaunch.utils.renderers

import android.os.Build
import com.app.ralaunch.strings.StringsResource.Strings

internal object AngleRenderer : Renderer(
    id = "angle",
    name = { Strings.settings.renderer.angle },
    description = { Strings.settings.renderer.angleDesc },
    eglLibrary = "libEGL_angle.so",
    glesLibrary = "libGLESv2_angle.so",
    minSdk = Build.VERSION_CODES.N
) {
    override val variables = mapOf(
        "RALCORE_EGL" to "libEGL_angle.so",
        "LIBGL_GLES" to "libGLESv2_angle.so"
    )
}
