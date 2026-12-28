package com.app.ralaunch.utils.controls

import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.models.ControlData.KeyType
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import com.app.ralaunch.utils.controls.bridges.TRIGGER_RELEASED

/** Translate a saved binding before the per-control bridge arbitrates held inputs. */
internal fun ControlInputBridge.sendBinding(keycode: KeyCode, pressed: Boolean) {
    if (keycode == KeyCode.UNKNOWN) return
    when (keycode.type) {
        KeyType.KEYBOARD -> sendKey(keycode, pressed)
        KeyType.MOUSE -> when (keycode) {
            KeyCode.MOUSE_WHEEL_UP -> if (pressed) sendMouseWheel(1f)
            KeyCode.MOUSE_WHEEL_DOWN -> if (pressed) sendMouseWheel(-1f)
            else -> sendMouseButton(keycode, pressed)
        }
        KeyType.GAMEPAD -> when (keycode) {
            KeyCode.XBOX_TRIGGER_LEFT, KeyCode.XBOX_TRIGGER_RIGHT ->
                sendXboxTrigger(keycode, if (pressed) 1f else TRIGGER_RELEASED)
            else -> sendXboxButton(keycode, pressed)
        }
        KeyType.SPECIAL -> if (pressed) ControlSpecialActionHandler.handlePress(keycode, this)
    }
}
