package com.app.ralaunch.ui.controls.views

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import android.os.Looper
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.models.AppSettings
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.utils.VibrationManager
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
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

    @Test fun circularRangeOnlyLimitsDoubleTapJoystick() {
        val original = AppConfig.value
        val targets = mutableListOf<Pair<Float, Float>>()
        val moves = mutableListOf<Pair<Float, Float>>()
        val mouse = object : ControlInputBridge by bridge {
            override fun sendMouseMove(deltaX: Float, deltaY: Float) { moves += deltaX to deltaY }
            override fun sendMousePosition(x: Float, y: Float) { targets += x to y }
        }
        val pad = VirtualTouchPad(context, ControlData.TouchPad(), mouse)
        pad.layout(0, 0, 400, 200)
        fun doubleTap(x: Float, y: Float) {
            assertTrue(pad.tryAcquireTouch(1, x, y))
            pad.releaseTouch(1)
            assertTrue(pad.tryAcquireTouch(1, x, y))
        }
        try {
            AppConfig.update { AppSettings(mouseRightStickSpeed = 100) }
            assertFalse(AppConfig.value.mouseRangeEnabled)
            doubleTap(300f, 100f)
            assertEquals(300f to 100f, targets.last())
            pad.releaseTouch(1)
            AppConfig.update { it.copy(mouseRangeEnabled = true, mouseRangeRadius = 0.5f) }
            doubleTap(140f, 20f)
            assertEquals(170f to 60f, targets.last())
            pad.handleTouchMove(1, 212f, 108f)
            assertEquals(212f to 108f, targets.last())
            pad.releaseTouch(1)
            targets.clear()
            for (longPress in listOf(false, true)) {
                assertTrue(pad.tryAcquireTouch(1, 100f, 50f))
                if (longPress) advance()
                pad.handleTouchMove(1, 250f, 120f)
                pad.releaseTouch(1)
            }
            assertEquals(listOf(150f to 70f, 150f to 70f), moves)
            assertTrue(targets.isEmpty())
            val stick = VirtualJoystick(context, ControlData.Joystick(), mouse)
            stick.layout(0, 0, 400, 200)
            stick.moveMouseFromCenter(mouse, 120f, 0f)
            assertEquals(320f to 100f, targets.last())
            pad.layout(0, 0, 200, 400)
            doubleTap(100f, 20f)
            assertEquals(100f to 150f, targets.last())
            pad.releaseTouch(1)
        } finally {
            AppConfig.update { original }
        }
    }

    @Test fun slowMotionAccumulatesWithinEachGestureOnly() {
        val moves = mutableListOf<Pair<Float, Float>>()
        val pad = VirtualTouchPad(context, ControlData.TouchPad(), object : ControlInputBridge by bridge {
            override fun sendMouseMove(deltaX: Float, deltaY: Float) { moves += deltaX to deltaY }
        })
        pad.layout(0, 0, 200, 200)
        val speed = AppConfig.c.mouseRightStickSpeed / 100f
        for (id in 1..2) {
            assertTrue(pad.tryAcquireTouch(id, 50f, 100f))
            if (id == 1) pad.handleTouchMove(id, 100f, 100f) else advance()
            moves.clear()
            val start = if (id == 1) 100f else 50f
            for (step in 1..7) {
                val delta = step * 0.25f / speed
                pad.handleTouchMove(id, start + delta, 100f - delta)
            }
            assertEquals(listOf(1f to -1f), moves)
            pad.releaseTouch(id)
        }
    }

    @Test fun dpadVibratesOncePerCellAndHighlightsOnlyTheSelectedDiagonal() {
        val data = ControlData.DPad().apply {
            bgColor = Color.BLACK
            activeColor = Color.RED
            opacity = 1f
        }
        val pad = VirtualDPad(context, data, bridge)
        pad.layout(0, 0, 300, 300)
        val frame = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        mockkObject(VibrationManager)
        try {
            assertTrue(pad.tryAcquireTouch(1, 150f, 50f))
            verify(exactly = 1) { VibrationManager.vibrateOneShot(any(), any()) }
            for (cell in listOf(0, 2, 8, 6)) {
                val x = 50f + 100f * (cell % 3)
                val y = 50f + 100f * (cell / 3)
                pad.handleTouchMove(1, x, y)
                pad.handleTouchMove(1, x + 1, y)
                pad.draw(Canvas(frame))
                for (i in 0..8) {
                    assertEquals(if (i == cell) Color.RED else Color.BLACK,
                        frame.getPixel(50 + 100 * (i % 3), 50 + 100 * (i / 3)))
                }
            }
            pad.releaseTouch(1)
            verify(exactly = 5) { VibrationManager.vibrateOneShot(any(), any()) }
        } finally {
            unmockkObject(VibrationManager)
        }
    }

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
