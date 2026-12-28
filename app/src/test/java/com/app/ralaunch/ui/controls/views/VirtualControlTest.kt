package com.app.ralaunch.ui.controls.views

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import android.os.Looper
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import com.app.ralaunch.utils.controls.bridges.DummyInputBridge
import com.app.ralaunch.utils.controls.textures.TextureConfig
import com.app.ralaunch.utils.controls.textures.TextureRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VirtualControlTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val events = mutableListOf<Pair<KeyCode, Boolean>>()
    private val bridge = object : ControlInputBridge by DummyInputBridge() {
        override fun sendKey(keycode: KeyCode, isDown: Boolean) { events += keycode to isDown }
        override fun sendMouseButton(button: KeyCode, isDown: Boolean) { events += button to isDown }
    }

    private fun advance() = shadowOf(Looper.getMainLooper()).idleFor(500, TimeUnit.MILLISECONDS)

    @Test fun pendingTapAndLongPressAreCanceledWithoutClick() {
        val pad = VirtualTouchPad(context, ControlData.TouchPad(), bridge)
        pad.layout(0, 0, 100, 100)
        assertTrue(pad.tryAcquireTouch(1, 50f, 50f))
        pad.releaseTouch(1)
        pad.cancelAllTouches()
        advance()
        assertTrue(pad.tryAcquireTouch(2, 50f, 50f))
        pad.cancelAllTouches()
        advance()
        assertTrue(events.isEmpty())
    }

    @Test fun cancelDuringClickReleasesImmediatelyAndOnlyOnce() {
        val data = ControlData.TouchPad().apply { isDoubleClickSimulateJoystick = false }
        val pad = VirtualTouchPad(context, data, bridge)
        pad.layout(0, 0, 100, 100)
        assertTrue(pad.tryAcquireTouch(1, 50f, 50f))
        pad.releaseTouch(1)
        val key = events.single().first
        pad.cancelAllTouches()
        assertEquals(listOf(key to true, key to false), events)
        advance()
        assertEquals(2, events.size)
    }

    @Test fun radialHighlightFollowsSectorNotFingerPosition() {
        val data = ControlData.RadialMenu().apply {
            editorPreviewExpanded = true
            expandedScale = 1f
        }
        val menu = VirtualRadialMenu(context, data, bridge)
        menu.layout(0, 0, 300, 300)
        fun frame() = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also { menu.draw(Canvas(it)) }
        assertTrue(menu.tryAcquireTouch(1, 150f, 80f))
        val up = frame()
        menu.handleTouchMove(1, 150f, 20f)
        assertTrue(up.sameAs(frame()))
        menu.handleTouchMove(1, 280f, 150f)
        assertFalse(up.sameAs(frame()))
        menu.cancelAllTouches()
    }

    @Test fun canceledSectorDoesNotFireAndCommittedPulseIsReleased() {
        val menu = VirtualRadialMenu(context, ControlData.RadialMenu(), bridge)
        menu.layout(0, 0, 100, 100)
        assertTrue(menu.tryAcquireTouch(1, 50f, 50f))
        menu.handleTouchMove(1, 50f, 0f)
        menu.cancelAllTouches()
        menu.releaseTouch(1)
        advance()
        assertTrue(events.isEmpty())
        assertTrue(menu.tryAcquireTouch(2, 50f, 50f))
        menu.handleTouchMove(2, 50f, 0f)
        menu.releaseTouch(2)
        menu.cancelAllTouches()
        assertEquals(listOf(KeyCode.KEYBOARD_1 to true, KeyCode.KEYBOARD_1 to false), events)
        advance()
        assertEquals(2, events.size)
    }

    @Test fun directionChangesKeepCommonKeysPressedAndReleaseOnce() {
        val stick = VirtualJoystick(context, ControlData.Joystick(), bridge)
        stick.layout(0, 0, 100, 100)
        assertTrue(stick.tryAcquireTouch(1, 50f, 10f))
        stick.handleTouchMove(1, 85f, 15f)
        stick.handleTouchMove(1, 90f, 50f)
        stick.cancelAllTouches()
        assertEquals(listOf(KeyCode.KEYBOARD_W to true, KeyCode.KEYBOARD_D to true,
            KeyCode.KEYBOARD_W to false, KeyCode.KEYBOARD_D to false), events)
        events.clear()
        val dpad = VirtualDPad(context, ControlData.DPad().apply { rightKeycode = upKeycode }, bridge)
        dpad.layout(0, 0, 100, 100)
        assertTrue(dpad.tryAcquireTouch(2, 50f, 10f))
        dpad.handleTouchMove(2, 90f, 10f)
        dpad.handleTouchMove(2, 90f, 50f)
        assertEquals(listOf(KeyCode.KEYBOARD_W to true), events)
        dpad.releaseTouch(2)
        assertEquals(listOf(KeyCode.KEYBOARD_W to true, KeyCode.KEYBOARD_W to false), events)
    }

    @Test fun textureAlphaMatchesRenderedPixelsAcrossScaleModesAndTransforms() {
        val bitmap = Bitmap.createBitmap(20, 10, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawRect(0f, 0f, 10f, 10f, android.graphics.Paint().apply { color = Color.RED })
        val target = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(target)
        val area = RectF(0f, 0f, 80f, 80f)
        val clip = Path().apply { addRect(area, Path.Direction.CW) }
        val renderer = TextureRenderer()
        for (mode in TextureConfig.ScaleMode.entries) {
            val config = TextureConfig(enabled = true, scaleMode = mode, flipHorizontal = true, rotation = 90f)
            target.eraseColor(Color.TRANSPARENT)
            renderer.render(canvas, bitmap, config, area, clip, 1f)
            var opaque = 0
            for (x in 2 until 80 step 5) for (y in 2 until 80 step 5) {
                val painted = Color.alpha(target.getPixel(x, y)) > 50
                if (painted) opaque++
                assertEquals("$mode at $x,$y", painted, renderer.hits(bitmap, config, area, x + 0.5f, y + 0.5f))
            }
            assertTrue(opaque in 1..255)
        }
    }

    @Test fun editedAndResizedOutlineMatchesDrawingAndHitRegion() {
        val data = ControlData.Button().apply {
            shape = ControlData.Button.Shape.CIRCLE
            name = ""
            bgColor = Color.RED
            opacity = 1f
        }
        val button = VirtualButton(context, data, bridge)
        button.layout(10, 20, 110, 120)
        val image = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        button.draw(canvas)
        assertFalse(button.isTouchInBounds(15f, 25f))
        assertEquals(Color.TRANSPARENT, image.getPixel(5, 5))
        data.shape = ControlData.Button.Shape.RECTANGLE
        data.cornerRadius = 0f
        button.controlData = data
        assertTrue(button.isTouchInBounds(15f, 25f))
        button.layout(10, 20, 210, 120)
        button.draw(canvas)
        assertTrue(button.isTouchInBounds(160f, 70f))
        assertEquals(Color.RED, image.getPixel(150, 50))
    }
}
