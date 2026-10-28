package com.app.ralaunch.utils.controls

import com.app.ralaunch.models.ControlData
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge

object ControlSpecialActionHandler {
    fun handlePress(
        keycode: ControlData.KeyCode,
        inputBridge: ControlInputBridge
    ): Boolean {
        return when (keycode) {
            ControlData.KeyCode.SPECIAL_KEYBOARD -> {
                inputBridge.startTextInput()
                true
            }
            ControlData.KeyCode.SPECIAL_TOUCHPAD_RIGHT_BUTTON -> {
                ControlsSharedState.isTouchPadRightButton = !ControlsSharedState.isTouchPadRightButton
                true
            }
            else -> false
        }
    }
}
