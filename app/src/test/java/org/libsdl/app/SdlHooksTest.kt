package org.libsdl.app

import android.app.Application
import android.content.Intent
import android.hardware.input.InputManager
import android.net.Uri
import android.os.Environment
import android.os.Looper
import android.provider.DocumentsContract
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.ui.screen.game.GameSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.libsdl.app.ral.SdlHooks
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.InputDeviceBuilder
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], shadows = [SdlInputShadow::class],
    instrumentedPackages = ["org.libsdl.app.SDLActivity"])
class SdlHooksTest {
    @Before fun resetEvents() = SdlInputShadow.events.clear()

    @Test
    @Config(shadows = [ControllerShadow::class, PadShadow::class],
        instrumentedPackages = ["org.libsdl.app.SDLControllerManager"])
    fun virtualControllerRegistersOnceInConfiguredOrder() {
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(InputManager::class.java)!!
        val physical = 42
        val virtual = VirtualXboxController.VIRTUAL_DEVICE_ID
        shadowOf(manager).addInputDevice(InputDeviceBuilder.newBuilder()
            .setId(physical).setName("Pad").setDescriptor("physical")
            .setSources(InputDevice.SOURCE_GAMEPAD).build())
        val original = AppConfig.value
        val previousContext = SDL.getContext()
        try {
            SDL.mContext = context
            for (first in listOf(false, true)) {
                AppConfig.update { it.copy(virtualControllerAsFirst = first) }
                ControllerShadow.added.clear()
                val handler = RALJoystickHandler()
                repeat(2) { handler.pollInputDevices() }
                val order = if (first) listOf(virtual, physical) else listOf(physical, virtual)
                assertEquals(order, ControllerShadow.added)
            }
        } finally {
            SDL.mContext = previousContext
            AppConfig.update { original }
        }
    }

    @Test fun onlyExternalDirectoriesBecomeDocuments() {
        val folder = File(Environment.getExternalStorageDirectory(), "SDL test")
        assertTrue(folder.mkdir())
        try {
            val intent = Intent(Intent.ACTION_VIEW)
            SdlHooks.setViewUri(intent, Uri.fromFile(folder))
            assertEquals(DocumentsContract.Document.MIME_TYPE_DIR, intent.type)
            assertEquals("primary:SDL test", DocumentsContract.getDocumentId(intent.data!!))
            for (uri in listOf(Uri.parse("https://example.org"), Uri.fromFile(File(folder, "file.txt")))) {
                SdlHooks.setViewUri(intent, uri)
                assertEquals(uri, intent.data)
                assertNull(intent.type)
            }
        } finally {
            folder.delete()
        }
    }

    @Test fun imeReleaseIsDelayedAndNotDuplicated() {
        val key = KeyEvent.KEYCODE_ENTER
        assertFalse(SdlHooks.handleImeKey(KeyEvent.KEYCODE_A, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)))
        assertTrue(SdlHooks.handleImeKey(key, KeyEvent(KeyEvent.ACTION_DOWN, key)))
        assertTrue(SdlHooks.handleImeKey(key, KeyEvent(KeyEvent.ACTION_UP, key)))
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(39, TimeUnit.MILLISECONDS)
        assertEquals(listOf("down:$key"), SdlInputShadow.events)
        looper.idleFor(1, TimeUnit.MILLISECONDS)
        assertEquals(listOf("down:$key", "up:$key"), SdlInputShadow.events)
    }

    @Test fun disablingTouchStillForwardsMouseAndDex() {
        val surface = GameSurface(RuntimeEnvironment.getApplication())
        val original = AppConfig.value
        val event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 1f, 1f, 0)
        try {
            AppConfig.update { it.copy(touchEventEnabled = false) }
            for (source in listOf(InputDevice.SOURCE_TOUCHSCREEN, InputDevice.SOURCE_MOUSE,
                InputDevice.SOURCE_MOUSE or InputDevice.SOURCE_TOUCHSCREEN)) {
                event.source = source
                assertTrue(surface.onTouch(surface, event))
            }
            assertEquals(listOf("mouse", "mouse"), SdlInputShadow.events)
            AppConfig.update { it.copy(touchEventEnabled = true) }
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            surface.onTouch(surface, event)
            assertEquals(listOf("mouse", "mouse", "touch"), SdlInputShadow.events)
        } finally {
            event.recycle()
            AppConfig.update { original }
        }
    }
}

// Robolectric does not populate the input service's per-device vibrator IDs.
@Implements(InputDevice::class)
class PadShadow {
    @Implementation fun getVibratorManager(): android.os.VibratorManager =
        RuntimeEnvironment.getApplication().getSystemService(android.os.VibratorManager::class.java)!!
}

@Implements(SDLControllerManager::class, isInAndroidSdk = false)
class ControllerShadow {
    companion object {
        val added = mutableListOf<Int>()

        @JvmStatic @Implementation fun nativeAddJoystick(
            id: Int, name: String, desc: String, vendor: Int, product: Int, accelerometer: Boolean,
            buttons: Int, axes: Int, mask: Int, hats: Int, balls: Int, rumble: Boolean
        ): Int {
            added += id
            return 0
        }
    }
}

@Implements(SDLActivity::class, isInAndroidSdk = false)
class SdlInputShadow {
    companion object {
        val events = mutableListOf<String>()

        @JvmStatic @Implementation fun onNativeKeyDown(key: Int) { events += "down:$key" }
        @JvmStatic @Implementation fun onNativeKeyUp(key: Int) { events += "up:$key" }
        @JvmStatic @Implementation fun onNativeMouse(button: Int, action: Int, x: Float, y: Float, relative: Boolean) {
            events += "mouse"
        }
        @JvmStatic @Implementation fun onNativeTouch(device: Int, finger: Int, action: Int, x: Float, y: Float, pressure: Float) {
            events += "touch"
        }
    }
}
