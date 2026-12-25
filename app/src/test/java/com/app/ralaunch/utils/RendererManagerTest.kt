package com.app.ralaunch.utils

import com.app.ralaunch.core.model.AppSettings
import com.app.ralaunch.utils.env.rendererEnvironment
import com.app.ralaunch.utils.renderers.Renderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RendererManagerTest {
    @get:Rule val temp = TemporaryFolder()
    private val native by lazy { temp.newFolder("native") }
    private val runtime by lazy { temp.newFolder("runtime") }

    @Before
    fun initialize() {
        RendererManager.initialize(native, runtime, 34)
    }

    private fun environment(
        settings: AppSettings = AppSettings(),
        overrideId: String? = null
    ) = rendererEnvironment(settings, overrideId)

    @Test
    fun customRegistrationReplacesBuiltInsButKeepsNativeFallback() {
        val custom = object : Renderer("custom", { "custom" }, { "" }) {
            override val variables = mapOf("CUSTOM_DRIVER" to "1")
        }
        RendererManager.initialize(native, runtime, 34) {
            +Renderer("custom", { "custom" }, { "" })
            +custom
        }
        assertEquals(listOf("native", "custom"), RendererManager.compatible().map { it.id })
        assertNull(RendererManager["angle"])
        assertEquals(custom, RendererManager["custom"])
        assertEquals("1", environment(overrideId = "custom")["CUSTOM_DRIVER"])
        assertEquals("native", RendererManager.resolve("unknown").id)
    }

    @Test
    fun invalidRegistrationPreservesThePreviousRegistry() {
        for (id in listOf("", " native ", "native")) {
            assertThrows(IllegalArgumentException::class.java) {
                RendererManager.initialize(native, runtime, 34) { +Renderer(id, { id }, { "" }) }
            }
            assertEquals("angle", RendererManager["angle"]?.id)
        }
    }

    @Test
    fun unavailableOverrideFallsBackToGlobalThenNative() {
        val settings = AppSettings(fnaRenderer = " zink ")
        assertEquals("native", environment(settings, "unknown")["FNA3D_OPENGL_DRIVER"])
        val mesa = runtime.resolve("libOSMesa.so").apply { createNewFile() }
        native.resolve("libEGL_angle.so").createNewFile()
        for (overrideId in listOf(null, " ", "unknown", "angle")) {
            val env = environment(settings, overrideId)
            assertEquals("zink", env["FNA3D_OPENGL_DRIVER"])
            assertEquals(mesa.absolutePath, env["FNA3D_OPENGL_LIBRARY"])
            assertEquals("vulkan_zink", env["RALCORE_RENDERER"])
            assertTrue(env.containsKey("FNA3D_OPENGL_FORCE_ES3"))
            assertNull(env["FNA3D_OPENGL_FORCE_ES3"])
        }
        RendererManager.initialize(native, runtime, 23)
        assertEquals("native", environment(settings)["FNA3D_OPENGL_DRIVER"])
    }

    @Test
    fun overrideUsesLibrariesFromEitherDirectoryAndPrefersNative() {
        val egl = native.resolve("libEGL_angle.so").apply { createNewFile() }
        runtime.resolve("libEGL_angle.so").createNewFile()
        runtime.resolve("libGLESv2_angle.so").createNewFile()
        val env = environment(overrideId = " angle ")
        assertEquals("angle", env["FNA3D_OPENGL_DRIVER"])
        assertEquals(egl.absolutePath, env["FNA3D_OPENGL_LIBRARY"])
        assertEquals("libGLESv2_angle.so", env["LIBGL_GLES"])
        assertFalse(env.containsKey("LD_LIBRARY_PATH"))
        assertFalse(env.containsKey("RALCORE_NATIVEDIR"))
        assertFalse(env.containsKey("RALCORE_RUNTIMEDIR"))
    }

    @Test
    fun gl4esVariantsShareFlagsButNotFnaProfiles() {
        native.resolve("libEGL_gl4es.so").createNewFile()
        native.resolve("libGL_gl4es.so").createNewFile()
        val desktop = environment(overrideId = "gl4es")
        val es = environment(overrideId = "gl4es+angle")
        assertEquals("gl4es", desktop["RALCORE_RENDERER"])
        assertEquals("gl4es", es["RALCORE_RENDERER"])
        assertEquals("gl4es+angle", es["FNA3D_OPENGL_DRIVER"])
        assertNull(desktop.getValue("FNA3D_OPENGL_FORCE_VER_MAJOR"))
        assertEquals("3", es["FNA3D_OPENGL_FORCE_VER_MAJOR"])
    }

    @Test
    fun presetsReplaceCustomQualityWithoutChangingFps() {
        val settings = AppSettings(
            fnaTextureLodBias = 0.5f, fnaMaxAnisotropy = 8, fnaRenderScale = 0.9f,
            shaderLowPrecision = true, targetFps = 60
        )
        val custom = environment(settings)
        assertEquals("0.5", custom["FNA3D_TEXTURE_LOD_BIAS"])
        assertEquals("8", custom["FNA3D_MAX_ANISOTROPY"])
        assertEquals("0.9", custom["FNA3D_RENDER_SCALE"])
        assertEquals("1", custom["FNA3D_SHADER_LOW_PRECISION"])
        val medium = environment(settings.copy(qualityLevel = 1))
        assertEquals("0.85", medium["FNA3D_RENDER_SCALE"])
        assertFalse(medium.containsKey("FNA3D_SHADER_LOW_PRECISION"))
        val low = environment(settings.copy(qualityLevel = 2))
        assertEquals("0.7", low["FNA3D_RENDER_SCALE"])
        assertEquals("1", low["FNA3D_SHADER_LOW_PRECISION"])
        assertEquals("60", low["FNA3D_TARGET_FPS"])
    }
}
