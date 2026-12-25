package com.app.ralaunch.utils.renderers

import com.app.ralaunch.strings.StringsResource.Strings

internal object Gl4esAngleRenderer : Renderer(
    id = "gl4es+angle",
    name = { Strings.settings.renderer.gl4esAngle },
    description = { Strings.settings.renderer.gl4esAngleDesc },
    eglLibrary = "libEGL_gl4es.so",
    glesLibrary = "libGL_gl4es.so"
) {
    override val variables = gl4esVariables
}
