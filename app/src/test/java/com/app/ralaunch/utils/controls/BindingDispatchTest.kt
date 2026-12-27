package com.app.ralaunch.utils.controls

import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.models.ControlData.KeyType
import com.app.ralaunch.utils.controls.bridges.ControlInputBridge
import io.mockk.mockk
import io.mockk.verifySequence
import org.junit.Assert.assertEquals
import org.junit.Test

class BindingDispatchTest {
    private val bridge = mockk<ControlInputBridge>(relaxUnitFun = true)

    private fun tap(key: KeyCode) {
        bridge.sendBinding(key, true)
        bridge.sendBinding(key, false)
    }

    @Test
    fun keyboardAndMouseButtonsSendBothEdgesButWheelOnlyScrollsOnPress() {
        tap(KeyCode.UNKNOWN)
        tap(KeyCode.KEYBOARD_KP_ENTER)
        tap(KeyCode.MOUSE_RIGHT)
        tap(KeyCode.MOUSE_WHEEL_UP)
        tap(KeyCode.MOUSE_WHEEL_DOWN)

        verifySequence {
            bridge.sendKey(KeyCode.KEYBOARD_KP_ENTER, true)
            bridge.sendKey(KeyCode.KEYBOARD_KP_ENTER, false)
            bridge.sendMouseButton(KeyCode.MOUSE_RIGHT, true)
            bridge.sendMouseButton(KeyCode.MOUSE_RIGHT, false)
            bridge.sendMouseWheel(1f)
            bridge.sendMouseWheel(-1f)
        }
    }

    @Test
    fun gamepadButtonsAndTriggerAxesUseSeparateBridgeMethods() {
        val triggers = listOf(KeyCode.XBOX_TRIGGER_LEFT, KeyCode.XBOX_TRIGGER_RIGHT)
        val buttons = KeyCode.entries.filter { it.type == KeyType.GAMEPAD && it !in triggers }
        buttons.forEach(::tap)
        triggers.forEach(::tap)

        verifySequence {
            for (button in buttons) {
                bridge.sendXboxButton(button, true)
                bridge.sendXboxButton(button, false)
            }
            for (trigger in triggers) {
                bridge.sendXboxTrigger(trigger, 1f)
                bridge.sendXboxTrigger(trigger, -1f)
            }
        }
    }

    @Test
    fun specialActionsFireOncePerPress() {
        val initial = ControlsSharedState.isTouchPadRightButton
        try {
            tap(KeyCode.SPECIAL_KEYBOARD)
            bridge.sendBinding(KeyCode.SPECIAL_TOUCHPAD_RIGHT_BUTTON, true)
            assertEquals(!initial, ControlsSharedState.isTouchPadRightButton)
            bridge.sendBinding(KeyCode.SPECIAL_TOUCHPAD_RIGHT_BUTTON, false)
            assertEquals(!initial, ControlsSharedState.isTouchPadRightButton)
            verifySequence { bridge.startTextInput() }
        } finally {
            ControlsSharedState.isTouchPadRightButton = initial
        }
    }
}
