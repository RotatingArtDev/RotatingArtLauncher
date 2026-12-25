package com.app.ralaunch.utils.renderers

import com.app.ralaunch.strings.StringsResource.Strings

internal object NativeRenderer : Renderer(
    id = "native",
    name = { Strings.settings.renderer.native },
    description = { Strings.settings.renderer.nativeDesc }
)
