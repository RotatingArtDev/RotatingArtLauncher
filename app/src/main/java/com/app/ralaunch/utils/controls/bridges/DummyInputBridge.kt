package com.app.ralaunch.utils.controls.bridges

import com.app.ralaunch.models.ControlData.KeyCode

/** Editor preview sink; never initializes SDL. */
class DummyInputBridge : ControlInputBridge {
    override fun sendKey(keycode: KeyCode, isDown: Boolean) = Unit
    override fun sendMouseButton(button: KeyCode, isDown: Boolean) = Unit
    override fun sendMouseMove(deltaX: Float, deltaY: Float) = Unit
    override fun sendMouseWheel(scrollY: Float) = Unit
    override fun sendMousePosition(x: Float, y: Float) = Unit
    override fun sendXboxLeftStick(x: Float, y: Float) = Unit
    override fun sendXboxRightStick(x: Float, y: Float) = Unit
    override fun sendXboxButton(xboxButton: KeyCode, isDown: Boolean) = Unit
    override fun sendXboxTrigger(xboxTrigger: KeyCode, value: Float) = Unit
    override fun startTextInput() = Unit
    override fun stopTextInput() = Unit
}
