package com.app.ralaunch.utils.env

import com.app.ralaunch.core.model.AppSettings
import com.app.ralaunch.utils.RendererManager

internal fun rendererEnvironment(settings: AppSettings, overrideId: String?): EnvVars {
    val selected = RendererManager.resolve(settings.fnaRenderer, overrideId)
    return buildMap {
        putAll(selected.variables)
        selected.eglLibrary?.let { put("FNA3D_OPENGL_LIBRARY", RendererManager.libraryPath(it)) }
        put("FNA3D_OPENGL_DRIVER", selected.id)
        put("FNA3D_FORCE_DRIVER", "OpenGL")
        put("FNA3D_OPENGL_FORCE_ES3", if (selected.forceEs3) "1" else null)
        put("FNA3D_OPENGL_FORCE_VER_MAJOR", if (selected.forceEs3) "3" else null)
        put("FNA3D_OPENGL_FORCE_VER_MINOR", if (selected.forceEs3) "0" else null)
        when (settings.qualityLevel) {
            1 -> {
                put("FNA3D_TEXTURE_LOD_BIAS", "1.0")
                put("FNA3D_MAX_ANISOTROPY", "2")
                put("FNA3D_RENDER_SCALE", "0.85")
            }
            2 -> {
                put("FNA3D_TEXTURE_LOD_BIAS", "2.0")
                put("FNA3D_MAX_ANISOTROPY", "1")
                put("FNA3D_RENDER_SCALE", "0.7")
                put("FNA3D_SHADER_LOW_PRECISION", "1")
            }
            else -> with(settings) {
                if (fnaTextureLodBias > 0f) put("FNA3D_TEXTURE_LOD_BIAS", fnaTextureLodBias.toString())
                if (fnaMaxAnisotropy < 16) put("FNA3D_MAX_ANISOTROPY", fnaMaxAnisotropy.toString())
                if (fnaRenderScale < 1f) put("FNA3D_RENDER_SCALE", fnaRenderScale.toString())
                if (shaderLowPrecision) put("FNA3D_SHADER_LOW_PRECISION", "1")
            }
        }
        if (settings.targetFps > 0) put("FNA3D_TARGET_FPS", settings.targetFps.toString())
    }
}