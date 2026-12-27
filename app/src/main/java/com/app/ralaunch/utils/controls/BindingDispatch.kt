package com.app.ralaunch.utils.controls

import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.models.ControlData.KeyType
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge

internal fun ControlInputBridge.sendBinding(keycode: KeyCode, pressed: Boolean) {
    when (keycode) {
        KeyCode.UNKNOWN -> return
        KeyCode.MOUSE_WHEEL_UP -> if (pressed) sendMouseWheel(1f)
        KeyCode.MOUSE_WHEEL_DOWN -> if (pressed) sendMouseWheel(-1f)
        KeyCode.XBOX_TRIGGER_LEFT, KeyCode.XBOX_TRIGGER_RIGHT ->
            sendXboxTrigger(keycode, if (pressed) 1f else -1f)
        else -> when (keycode.type) {
            KeyType.KEYBOARD -> sendKey(keycode, pressed)
            KeyType.MOUSE -> sendMouseButton(keycode, pressed)
            KeyType.GAMEPAD -> sendXboxButton(keycode, pressed)
            KeyType.SPECIAL -> if (pressed) ControlSpecialActionHandler.handlePress(keycode, this)
        }
    }
}
