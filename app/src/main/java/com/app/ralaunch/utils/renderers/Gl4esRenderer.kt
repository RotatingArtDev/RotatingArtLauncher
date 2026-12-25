package com.app.ralaunch.utils.renderers

import com.app.ralaunch.strings.StringsResource.Strings

internal object Gl4esRenderer : Renderer(
    id = "gl4es",
    name = { Strings.settings.renderer.gl4es },
    description = { Strings.settings.renderer.gl4esDesc },
    eglLibrary = "libEGL_gl4es.so",
    glesLibrary = "libGL_gl4es.so",
    forceEs3 = false
) {
    override val variables = gl4esVariables
}

internal val gl4esVariables = mapOf(
    "RALCORE_RENDERER" to "gl4es",
    "LIBGL_ES" to "3",
    "LIBGL_MIPMAP" to "3",
    "LIBGL_NORMALIZE" to "1",
    "LIBGL_NOINTOVLHACK" to "1",
    "LIBGL_NOERROR" to "1"
)
