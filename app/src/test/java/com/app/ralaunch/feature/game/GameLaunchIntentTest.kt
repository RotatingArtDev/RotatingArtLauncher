package com.app.ralaunch.feature.game

import android.app.Application
import android.content.Intent
import android.os.Parcel
import com.app.ralaunch.RaLaunchApp
import com.app.ralaunch.feature.game.ui.legacy.GameActivity
import com.app.ralaunch.utils.RendererManager
import com.app.ralaunch.utils.env.baseEnvironment
import com.app.ralaunch.utils.launch.GameLaunchRequest
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeSelection
import com.app.ralaunch.utils.runtime.RuntimeType
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class GameLaunchIntentTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before
    fun useApplicationContext() {
        mockkObject(RaLaunchApp.Companion)
        every { RaLaunchApp.getAppContext() } returns app
    }

    @After
    fun tearDown() = unmockkObject(RaLaunchApp.Companion)

    @Test
    fun launchComponentsUseApplicationDirectoriesByDefault() {
        RuntimeManager.initialize()
        RendererManager.initialize()
        assertEquals(app.filesDir.resolve("runtimes").toPath(), RuntimeManager.getRuntimesRootPath())
        val library = app.filesDir.resolve("runtime_libs/libOSMesa.so")
        library.parentFile!!.mkdirs()
        library.createNewFile()
        assertEquals(library.absolutePath, RendererManager.libraryPath(library.name))
        val env = baseEnvironment(app.filesDir.toPath())
        assertEquals(app.packageName, env["PACKAGE_NAME"])
        assertEquals(app.cacheDir.absolutePath, env["XDG_CACHE_HOME"])
        assertEquals(library.parent, env["RALCORE_RUNTIMEDIR"])
    }

    @Test
    fun parcelPreservesIndependentRuntimeRendererAndEnvironment() {
        for (type in RuntimeType.entries) {
            val request = GameLaunchRequest(
                executable = "/games/Example Game/Start",
                gameId = "example",
                arguments = listOf("--name", "two words"),
                runtime = RuntimeSelection(type, "1.2.3"),
                renderer = "angle",
                environment = mapOf("DATA" to "{HOME}/data", "UNSET" to null)
            )
            val parcel = Parcel.obtain()
            try {
                GameActivity.launch(request)
                val intent = shadowOf(app).nextStartedActivity
                assertEquals(GameActivity::class.java.name, intent.component?.className)
                assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
                intent.writeToParcel(parcel, 0)
                parcel.setDataPosition(0)
                assertEquals(request, GameActivity.readRequest(Intent.CREATOR.createFromParcel(parcel)))
            } finally {
                parcel.recycle()
            }
        }
    }
}
