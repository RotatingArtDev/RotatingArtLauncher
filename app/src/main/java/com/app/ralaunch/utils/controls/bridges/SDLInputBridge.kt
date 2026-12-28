package com.app.ralaunch.utils.controls.bridges

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.models.ControlData.KeyType
import org.libsdl.app.SDLActivity
import org.libsdl.app.SDLControllerManager
import org.libsdl.app.VirtualXboxController
import timber.log.Timber

/** SDL sink. Keep JNI names and signatures in sync with core/src/sdl. */
class SDLInputBridge : ControlInputBridge {
    private val mainHandler = Handler(Looper.getMainLooper())

    // Do not post just the keyboard half of a keyboard + mouse chord behind the click.
    private inline fun dispatch(crossinline action: () -> Unit) {
        if (Looper.myLooper() === mainHandler.looper) {
            sendSafely { action() }
        } else {
            mainHandler.post { sendSafely { action() } }
        }
    }

    private inline fun sendSafely(action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            Timber.e(e, "SDL input failed")
        } catch (e: UnsatisfiedLinkError) {
            Timber.e(e, "SDL input unavailable")
        }
    }

    private inline fun controller(crossinline action: (VirtualXboxController) -> Unit) = dispatch {
        SDLControllerManager.getVirtualController()?.let { action(it) }
    }

    // Saved keyboard bindings are SDL scancodes. Android keycode conversion loses keys.
    private external fun nativeSendScancode(scancode: Int, isDown: Boolean)

    override fun sendKey(keycode: KeyCode, isDown: Boolean) {
        if (keycode.type != KeyType.KEYBOARD || keycode == KeyCode.UNKNOWN) return
        dispatch { nativeSendScancode(keycode.code, isDown) }
    }

    fun sdlOnNativeMouseDirect(button: Int, action: Int, x: Float, y: Float, relative: Boolean) = dispatch {
        SDLActivity.onNativeMouseDirect(button, action, x, y, relative)
    }

    fun sdlNativeGetMouseStateX(): Int = SDLActivity.nativeGetMouseStateX()
    fun sdlNativeGetMouseStateY(): Int = SDLActivity.nativeGetMouseStateY()

    override fun sendMouseButton(button: KeyCode, isDown: Boolean) {
        val mask = button.mouseButtonMask() ?: return
        val action = if (isDown) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_UP
        sdlOnNativeMouseDirect(mask, action, 0f, 0f, true)
    }

    override fun sendMousePosition(x: Float, y: Float) =
        sdlOnNativeMouseDirect(0, MotionEvent.ACTION_MOVE, x, y, false)

    override fun sendMouseMove(deltaX: Float, deltaY: Float) =
        sdlOnNativeMouseDirect(0, MotionEvent.ACTION_MOVE, deltaX, deltaY, true)

    override fun sendMouseWheel(scrollY: Float) = dispatch { nativeSendMouseWheelSDL(scrollY) }

    override fun sendXboxLeftStick(x: Float, y: Float) = controller { it.setLeftStick(x, y) }
    override fun sendXboxRightStick(x: Float, y: Float) = controller { it.setRightStick(x, y) }

    override fun sendXboxButton(xboxButton: KeyCode, isDown: Boolean) {
        val index = xboxButton.xboxButtonIndex() ?: return
        controller { it.setButton(index, isDown) }
    }

    override fun sendXboxTrigger(xboxTrigger: KeyCode, value: Float) {
        val axis = xboxTrigger.xboxTriggerAxis() ?: return
        controller { it.setAxis(axis, value) }
    }

    override fun startTextInput() = dispatch { nativeStartTextInput() }
    override fun stopTextInput() = dispatch { nativeStopTextInput() }

    companion object {
        @JvmStatic private external fun nativeSendMouseWheelSDL(scrollY: Float)
        @JvmStatic private external fun nativeStartTextInput()
        @JvmStatic private external fun nativeStopTextInput()

        init {
            try {
                System.loadLibrary("main")
            } catch (e: UnsatisfiedLinkError) {
                Timber.w("Native library not loaded yet")
            }
        }
    }
}

// Android_OnMouseDirect expects Android button masks, not SDL button indices.
internal fun KeyCode.mouseButtonMask(): Int? = when (this) {
    KeyCode.MOUSE_LEFT -> MotionEvent.BUTTON_PRIMARY
    KeyCode.MOUSE_RIGHT -> MotionEvent.BUTTON_SECONDARY
    KeyCode.MOUSE_MIDDLE -> MotionEvent.BUTTON_TERTIARY
    else -> null
}

internal fun KeyCode.xboxTriggerAxis(): Int? = when (this) {
    KeyCode.XBOX_TRIGGER_LEFT -> VirtualXboxController.AXIS_LEFT_TRIGGER
    KeyCode.XBOX_TRIGGER_RIGHT -> VirtualXboxController.AXIS_RIGHT_TRIGGER
    else -> null
}

internal fun KeyCode.xboxButtonIndex(): Int? = when (this) {
    KeyCode.XBOX_BUTTON_A -> VirtualXboxController.BUTTON_A
    KeyCode.XBOX_BUTTON_B -> VirtualXboxController.BUTTON_B
    KeyCode.XBOX_BUTTON_X -> VirtualXboxController.BUTTON_X
    KeyCode.XBOX_BUTTON_Y -> VirtualXboxController.BUTTON_Y
    KeyCode.XBOX_BUTTON_BACK -> VirtualXboxController.BUTTON_BACK
    KeyCode.XBOX_BUTTON_GUIDE -> VirtualXboxController.BUTTON_GUIDE
    KeyCode.XBOX_BUTTON_START -> VirtualXboxController.BUTTON_START
    KeyCode.XBOX_BUTTON_LEFT_STICK -> VirtualXboxController.BUTTON_LEFT_STICK
    KeyCode.XBOX_BUTTON_RIGHT_STICK -> VirtualXboxController.BUTTON_RIGHT_STICK
    KeyCode.XBOX_BUTTON_LB -> VirtualXboxController.BUTTON_LEFT_SHOULDER
    KeyCode.XBOX_BUTTON_RB -> VirtualXboxController.BUTTON_RIGHT_SHOULDER
    KeyCode.XBOX_BUTTON_DPAD_UP -> VirtualXboxController.BUTTON_DPAD_UP
    KeyCode.XBOX_BUTTON_DPAD_DOWN -> VirtualXboxController.BUTTON_DPAD_DOWN
    KeyCode.XBOX_BUTTON_DPAD_LEFT -> VirtualXboxController.BUTTON_DPAD_LEFT
    KeyCode.XBOX_BUTTON_DPAD_RIGHT -> VirtualXboxController.BUTTON_DPAD_RIGHT
    else -> null
}
