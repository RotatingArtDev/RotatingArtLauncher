package com.app.ralaunch.ui.controls.views

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.*
import android.view.View
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.models.ControlLayout as LayoutData
import com.app.ralaunch.utils.controls.ControlsSharedState
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import com.app.ralaunch.utils.controls.bridges.DummyInputBridge
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ControlLayoutDispatchTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val keys = mutableListOf<Pair<KeyCode, Boolean>>()
    private val mousePositions = mutableListOf<Pair<Float, Float>>()
    private val usage = mutableListOf<Boolean>()
    private val game = mutableListOf<Sample>()
    private var time = 100L
    private data class Sample(val action: Int, val ids: List<Int>, val index: Int = 0)

    private fun button(x: Float = 0f) = ControlData.Button().apply {
        this.x = x
        keycode = KeyCode.KEYBOARD_A
        width = 0.5f
        height = 0.5f
    }

    private fun create(vararg controls: ControlData): ControlLayout = ControlLayout(context).apply {
        inputBridge = object : ControlInputBridge by DummyInputBridge() {
            override fun sendMouseButton(button: KeyCode, isDown: Boolean) {
                keys += button to isDown
            }
            override fun sendMousePosition(x: Float, y: Float) {
                mousePositions += x to y
            }
            override fun sendKey(keycode: KeyCode, isDown: Boolean) {
                keys += keycode to isDown
            }
        }
        setOnControlChangedListener(object : ControlLayout.OnControlChangedListener {
            override fun onControlChanged() = Unit
            override fun onControlInUse(inUse: Boolean) { usage += inUse }
        })
        setSDLSurface(object : View(context) {
            override fun onTouchEvent(event: MotionEvent): Boolean {
                game += Sample(event.actionMasked, List(event.pointerCount) { event.getPointerId(it) }, event.actionIndex)
                return true
            }
        })
        assertTrue(loadLayout(LayoutData(name = "test", controls = controls.toMutableList())))
        resize(400, 200)
    }

    private fun ControlLayout.resize(w: Int, h: Int) {
        measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        layout(0, 0, w, h)
    }

    private fun ControlLayout.touch(action: Int, vararg fingers: Pair<Int, Int>, index: Int = 0, mouse: Boolean = false, flags: Int = 0) {
        val event = MotionEvent.obtain(
            100L, time++, action or (index shl ACTION_POINTER_INDEX_SHIFT), fingers.size,
            Array(fingers.size) { i -> PointerProperties().apply {
                id = fingers[i].first
                toolType = if (mouse) TOOL_TYPE_MOUSE else TOOL_TYPE_FINGER
            } },
            Array(fingers.size) { i -> PointerCoords().apply { x = fingers[i].second.toFloat(); y = 50f; pressure = 1f } },
            0, 0, 1f, 1f, 1, 0, if (mouse) InputDevice.SOURCE_MOUSE else InputDevice.SOURCE_TOUCHSCREEN, flags
        )
        try {
            dispatchTouchEvent(event)
        } finally {
            event.recycle()
        }
    }

    @Test fun rtlKeepsPhysicalButtonPositionsAndHitTargetsAfterResize() {
        val host = create(button(0.1f), button(0.6f).apply { keycode = KeyCode.KEYBOARD_B })
        host.layoutDirection = View.LAYOUT_DIRECTION_RTL
        for (scale in 1..2) {
            host.resize(400 * scale, 200 * scale)
            assertEquals(View.LAYOUT_DIRECTION_RTL, host.layoutDirection)
            assertEquals(40 * scale, host.getChildAt(0).left)
            assertEquals(240 * scale, host.getChildAt(1).left)
            for ((x, key) in listOf(90 to KeyCode.KEYBOARD_A, 290 to KeyCode.KEYBOARD_B)) {
                keys.clear()
                host.touch(ACTION_DOWN, 0 to x * scale)
                host.touch(ACTION_UP, 0 to x * scale)
                assertEquals(listOf(key to true, key to false), keys)
            }
            assertTrue(game.isEmpty())
        }
    }

    @Test fun mixedGestureProjectsOnlyGamePointersAndRemapsIndices() {
        val host = create(button())
        host.touch(ACTION_DOWN, 7 to 50)
        host.touch(ACTION_POINTER_DOWN, 7 to 50, 3 to 210, index = 1)
        host.touch(ACTION_POINTER_DOWN, 7 to 50, 3 to 210, 31 to 300, index = 2)
        host.touch(ACTION_MOVE, 7 to 220, 3 to 40, 31 to 290)
        host.touch(ACTION_POINTER_UP, 7 to 220, 3 to 40, 31 to 290, index = 1)
        host.touch(ACTION_POINTER_UP, 7 to 220, 31 to 290)
        host.touch(ACTION_UP, 31 to 290)
        assertEquals(listOf(
            Sample(ACTION_DOWN, listOf(3)), Sample(ACTION_POINTER_DOWN, listOf(3, 31), 1),
            Sample(ACTION_MOVE, listOf(3, 31)), Sample(ACTION_POINTER_UP, listOf(3, 31)),
            Sample(ACTION_UP, listOf(31))
        ), game)
        assertEquals(listOf(KeyCode.KEYBOARD_A to true, KeyCode.KEYBOARD_A to false), keys)
        assertEquals(listOf(true, false), usage)
    }

    @Test fun twoControlsSharingAKeyReleaseOnlyAfterLastOwnerAndDoNotLeakToGame() {
        val host = create(button(), button(0.5f))
        host.touch(ACTION_DOWN, 1 to 50)
        host.touch(ACTION_POINTER_DOWN, 1 to 50, 2 to 250, index = 1)
        host.touch(ACTION_POINTER_UP, 1 to 50, 2 to 250)
        assertEquals(listOf(KeyCode.KEYBOARD_A to true), keys)
        host.touch(ACTION_MOVE, 2 to 150)
        host.touch(ACTION_CANCEL, 2 to 150)
        host.cancelActiveInput()
        assertEquals(listOf(KeyCode.KEYBOARD_A to true, KeyCode.KEYBOARD_A to false), keys)
        assertEquals(listOf(true, false), usage)
        assertTrue(game.isEmpty())
    }

    @Test fun hiddenPassthroughControlReceivesInputAndHideCancelsOnlyLiveGameFingers() {
        val host = create(button().apply { isVisible = false; isPassThrough = true })
        assertEquals(0f, host.getChildAt(0).alpha, 0f)
        host.touch(ACTION_DOWN, 3 to 280)
        host.touch(ACTION_POINTER_DOWN, 3 to 280, 6 to 50, index = 1)
        host.touch(ACTION_POINTER_UP, 3 to 280, 6 to 50)
        host.isControlsVisible = false
        assertEquals(listOf(
            Sample(ACTION_DOWN, listOf(3)), Sample(ACTION_POINTER_DOWN, listOf(3, 6), 1),
            Sample(ACTION_POINTER_UP, listOf(3, 6)), Sample(ACTION_CANCEL, listOf(6))
        ), game)
        assertEquals(listOf(KeyCode.KEYBOARD_A to true, KeyCode.KEYBOARD_A to false), keys)
        host.isModifiable = true
        assertEquals(1f, host.getChildAt(0).alpha, 0f)
    }

    @Test fun hiddenHostStillForwardsFreshGameGesturesAndDoesNotRenderChildren() {
        val host = create(button())
        host.isControlsVisible = false
        host.touch(ACTION_DOWN, 1 to 50)
        host.isControlsVisible = true
        host.touch(ACTION_UP, 1 to 50)
        assertTrue(keys.isEmpty())
        assertEquals(listOf(Sample(ACTION_DOWN, listOf(1)), Sample(ACTION_UP, listOf(1))), game)
        host.isControlsVisible = false
        val image = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        host.draw(Canvas(image))
        assertEquals(0, image.getPixel(50, 50))
    }

    @Test fun mouseBypassesControlsAndFocusLossReleasesToggleEvenAfterFingerUp() {
        val host = create(button().apply { isToggle = true })
        host.touch(ACTION_DOWN, 0 to 50, mouse = true)
        host.touch(ACTION_UP, 0 to 50, mouse = true)
        assertTrue(keys.isEmpty())
        host.touch(ACTION_DOWN, 0 to 50)
        host.touch(ACTION_UP, 0 to 50)
        assertEquals(listOf(KeyCode.KEYBOARD_A to true), keys)
        host.onWindowFocusChanged(false)
        host.loadLayout(null)
        assertEquals(0, host.childCount)
        assertEquals(listOf(KeyCode.KEYBOARD_A to true, KeyCode.KEYBOARD_A to false), keys)
        assertEquals(listOf(Sample(ACTION_DOWN, listOf(0)), Sample(ACTION_UP, listOf(0))), game)
    }

    @Test fun editorCancelRestoresPositionWithoutOpeningPropertiesOrSendingBindings() {
        val data = button()
        val host = create(data)
        var edits = 0
        host.setEditControlListener { edits++ }
        host.isModifiable = true
        host.touch(ACTION_DOWN, 0 to 50)
        host.touch(ACTION_MOVE, 0 to 200)
        assertTrue(host.getChildAt(0).translationX > 0f)
        host.touch(ACTION_CANCEL, 0 to 200)
        assertEquals(0f, host.getChildAt(0).translationX, 0f)
        assertEquals(0f, data.x, 0f)
        assertEquals(0, edits)
        host.touch(ACTION_DOWN, 0 to 50)
        host.touch(ACTION_UP, 0 to 50)
        assertEquals(1, edits)
        assertTrue(keys.isEmpty())
        assertTrue(game.isEmpty())
    }

    @Test fun palmRejectionCancelsOnlyTheAffectedControl() {
        val wheel = ControlData.RadialMenu().apply { width = 0.5f; height = 0.5f }
        val host = create(wheel, button(0.5f))
        host.touch(ACTION_DOWN, 3 to 50)
        host.touch(ACTION_POINTER_DOWN, 3 to 50, 7 to 250, index = 1)
        host.touch(ACTION_MOVE, 3 to 140, 7 to 250)
        host.touch(ACTION_POINTER_UP, 3 to 140, 7 to 250, flags = FLAG_CANCELED)
        assertEquals(listOf(KeyCode.KEYBOARD_A to true), keys)
        host.touch(ACTION_UP, 7 to 250)
        assertEquals(listOf(KeyCode.KEYBOARD_A to true, KeyCode.KEYBOARD_A to false), keys)
        assertEquals(listOf(true, false), usage)
        assertTrue(game.isEmpty())
    }

    @Test fun missingFingerReleasesHeldMouseButtonAndAllowsAnotherClick() {
        val host = create(ControlData.TouchPad().apply { width = 0.5f; height = 0.5f })
        val original = ControlsSharedState.isTouchPadRightButton
        val main = shadowOf(Looper.getMainLooper())
        try {
            for (button in listOf(KeyCode.MOUSE_LEFT, KeyCode.MOUSE_RIGHT)) {
                keys.clear()
                ControlsSharedState.isTouchPadRightButton = button == KeyCode.MOUSE_RIGHT
                host.touch(ACTION_DOWN, 1 to 300)
                host.touch(ACTION_POINTER_DOWN, 1 to 300, 31 to 50, index = 1)
                main.idleFor(250, TimeUnit.MILLISECONDS)
                assertEquals(listOf(button to true), keys)
                host.touch(ACTION_MOVE, 1 to 310)
                assertEquals(listOf(button to true, button to false), keys)
                host.touch(ACTION_UP, 1 to 310)
                host.touch(ACTION_DOWN, 2 to 50)
                host.touch(ACTION_UP, 2 to 50)
                main.idleFor(300, TimeUnit.MILLISECONDS)
                assertEquals(listOf(button to true, button to false, button to true, button to false), keys)
            }
        } finally {
            ControlsSharedState.isTouchPadRightButton = original
        }
    }

    @Test fun switchingButtonsDuringDoubleTapWindowSendsTwoCompleteClicks() {
        val host = create(ControlData.TouchPad().apply { width = 0.5f; height = 0.5f })
        val original = ControlsSharedState.isTouchPadRightButton
        try {
            for (right in listOf(false, true)) {
                ControlsSharedState.isTouchPadRightButton = right
                host.touch(ACTION_DOWN, 1 to 50)
                host.touch(ACTION_UP, 1 to 50)
            }
            shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS)
            assertEquals(listOf(KeyCode.MOUSE_LEFT to true, KeyCode.MOUSE_LEFT to false,
                KeyCode.MOUSE_RIGHT to true, KeyCode.MOUSE_RIGHT to false), keys)
        } finally {
            ControlsSharedState.isTouchPadRightButton = original
        }
    }

    @Test fun missingPointerUpDoesNotBlockNextTouchPadGesture() {
        val host = create(ControlData.TouchPad().apply { width = 0.5f; height = 0.5f })
        host.touch(ACTION_DOWN, 1 to 300)
        host.touch(ACTION_POINTER_DOWN, 1 to 300, 2 to 50, index = 1)
        for (id in listOf(2, 3)) {
            host.touch(ACTION_POINTER_DOWN, 1 to 300, id to 50, index = 1)
            assertEquals(1, game.size)
        }
        host.touch(ACTION_POINTER_UP, 1 to 300, 3 to 50, index = 1)
        host.touch(ACTION_UP, 1 to 300)
        assertEquals(false, usage.last())
        assertEquals(listOf(Sample(ACTION_DOWN, listOf(1)), Sample(ACTION_UP, listOf(1))), game)
    }

    @Test fun rotatedDirectionPadMapsScreenRightToLocalUp() {
        val host = create(ControlData.DPad().apply {
            rotation = 90f
            width = 0.5f
            height = 0.5f
            upKeycode = KeyCode.KEYBOARD_W
        })
        host.touch(ACTION_DOWN, 1 to 90)
        host.touch(ACTION_UP, 1 to 90)
        assertEquals(listOf(KeyCode.KEYBOARD_W to true, KeyCode.KEYBOARD_W to false), keys)
        assertTrue(game.isEmpty())
    }

    @Test fun mouseStickAndDoubleTapUseResizedGameViewport() {
        val host = create(ControlData.Joystick().apply {
            mode = ControlData.Joystick.Mode.MOUSE
            width = 0.5f
            height = 0.5f
        })
        host.resize(600, 200)
        host.touch(ACTION_DOWN, 1 to 75)
        host.touch(ACTION_UP, 1 to 75)
        assertEquals(350f to 100f, mousePositions.single())
        val pad = create(ControlData.TouchPad().apply { width = 0.5f; height = 0.5f })
        pad.resize(600, 200)
        pad.touch(ACTION_DOWN, 1 to 75)
        pad.touch(ACTION_UP, 1 to 75)
        pad.touch(ACTION_DOWN, 1 to 75)
        pad.touch(ACTION_UP, 1 to 75)
        assertEquals(listOf(350f to 100f, 350f to 100f), mousePositions)
    }

    @Test fun drawingUsesActualViewportAfterResizeAndLeavesCanvasBalanced() {
        val host = create(button(0.5f).apply { rotation = 45f })
        host.resize(600, 300)
        assertEquals(300, host.getChildAt(0).left)
        assertEquals(150, host.getChildAt(0).width)
        val image = Bitmap.createBitmap(600, 300, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val before = canvas.saveCount
        host.draw(canvas)
        assertEquals(before, canvas.saveCount)
        assertNotEquals(0, image.getPixel(375, 75))
        assertEquals(0, image.getPixel(350, 180))
    }
}
