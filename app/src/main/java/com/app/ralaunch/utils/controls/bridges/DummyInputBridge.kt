package com.app.ralaunch.utils.controls.bridges

import com.app.ralaunch.models.ControlData

class DummyInputBridge : ControlInputBridge {
    override fun sendKey(
        keycode: ControlData.KeyCode,
        isDown: Boolean
    ) {}

    override fun sendMouseButton(
        button: ControlData.KeyCode,
        isDown: Boolean
    ) {}

    override fun sendMouseMove(deltaX: Float, deltaY: Float) {}

    override fun sendMouseWheel(scrollY: Float) {}

    override fun sendMousePosition(x: Float, y: Float) {}

    override fun sendXboxLeftStick(x: Float, y: Float) {}

    override fun sendXboxRightStick(x: Float, y: Float) {}

    override fun sendXboxButton(
        xboxButton: ControlData.KeyCode,
        isDown: Boolean
    ) {}

    override fun sendXboxTrigger(
        xboxTrigger: ControlData.KeyCode,
        value: Float
    ) {}

    override fun startTextInput() {}

    override fun stopTextInput() {}
}