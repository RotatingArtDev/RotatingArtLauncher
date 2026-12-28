package com.app.ralaunch.utils.controls.bridges

import com.app.ralaunch.models.ControlData.KeyCode

internal const val TRIGGER_RELEASED = -1f

/** Logical control output. Keyboard bindings carry SDL scancodes, not Android keycodes. */
interface ControlInputBridge {
    fun sendKey(keycode: KeyCode, isDown: Boolean)
    fun sendMouseButton(button: KeyCode, isDown: Boolean)
    fun sendMouseMove(deltaX: Float, deltaY: Float)
    fun sendMouseWheel(scrollY: Float)

    /** Absolute screen coordinates. */
    fun sendMousePosition(x: Float, y: Float)

    /** Signed axes in [-1, 1], centered at (0, 0). */
    fun sendXboxLeftStick(x: Float, y: Float)
    fun sendXboxRightStick(x: Float, y: Float)
    fun sendXboxButton(xboxButton: KeyCode, isDown: Boolean)

    /** Raw SDL joystick axis: -1 released, +1 fully pressed. */
    fun sendXboxTrigger(xboxTrigger: KeyCode, value: Float)

    fun startTextInput()
    fun stopTextInput()
}
