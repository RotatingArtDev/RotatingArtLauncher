package com.app.ralaunch.utils.renderers

import android.os.Environment
import com.app.ralaunch.strings.StringsResource.Strings

internal object MobileGluesRenderer : Renderer(
    id = "mobileglues",
    name = { Strings.settings.renderer.mobileGlues },
    description = { Strings.settings.renderer.mobileGluesDesc },
    eglLibrary = "libmobileglues.so"
) {
    override val variables: Map<String, String>
        get() = mapOf(
            "RALCORE_RENDERER" to "mobileglues",
            "MOBILEGLUES_GLES_VERSION" to "3.2",
            "FNA3D_MOJOSHADER_PROFILE" to "glsles3",
            "MG_DIR_PATH" to Environment.getExternalStorageDirectory().resolve("MG").absolutePath
        )
}
