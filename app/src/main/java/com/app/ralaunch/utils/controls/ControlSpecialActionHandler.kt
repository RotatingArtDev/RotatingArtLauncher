package com.app.ralaunch.utils.controls

import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge

/** Commands survive button release: the IME and touchpad mode have their own lifetimes. */
object ControlSpecialActionHandler {
    fun handlePress(keycode: KeyCode, inputBridge: ControlInputBridge): Boolean {
        when (keycode) {
            KeyCode.SPECIAL_KEYBOARD -> inputBridge.startTextInput()
            KeyCode.SPECIAL_TOUCHPAD_RIGHT_BUTTON -> {
                ControlsSharedState.isTouchPadRightButton = !ControlsSharedState.isTouchPadRightButton
            }
            else -> return false
        }
        return true
    }
}
