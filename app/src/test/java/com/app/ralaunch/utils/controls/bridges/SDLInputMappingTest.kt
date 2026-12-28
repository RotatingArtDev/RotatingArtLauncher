package com.app.ralaunch.utils.controls.bridges

import com.app.ralaunch.models.ControlData.KeyCode
import org.junit.Assert.assertEquals
import org.junit.Test

class SDLInputMappingTest {
    @Test
    fun onlyPhysicalMouseButtonsMapToAndroidButtonMasks() {
        assertEquals(
            mapOf(KeyCode.MOUSE_LEFT to 1, KeyCode.MOUSE_RIGHT to 2, KeyCode.MOUSE_MIDDLE to 4),
            KeyCode.entries.mapNotNull { key -> key.mouseButtonMask()?.let { key to it } }.toMap()
        )
    }

    @Test
    fun gamepadButtonsAndSignedAxesHaveSeparateNativeIndices() {
        val orderedButtons = listOf(
            KeyCode.XBOX_BUTTON_A, KeyCode.XBOX_BUTTON_B, KeyCode.XBOX_BUTTON_X, KeyCode.XBOX_BUTTON_Y,
            KeyCode.XBOX_BUTTON_BACK, KeyCode.XBOX_BUTTON_GUIDE, KeyCode.XBOX_BUTTON_START,
            KeyCode.XBOX_BUTTON_LEFT_STICK, KeyCode.XBOX_BUTTON_RIGHT_STICK,
            KeyCode.XBOX_BUTTON_LB, KeyCode.XBOX_BUTTON_RB,
            KeyCode.XBOX_BUTTON_DPAD_UP, KeyCode.XBOX_BUTTON_DPAD_DOWN,
            KeyCode.XBOX_BUTTON_DPAD_LEFT, KeyCode.XBOX_BUTTON_DPAD_RIGHT
        )
        assertEquals(
            orderedButtons.zip(orderedButtons.indices).toMap(),
            KeyCode.entries.mapNotNull { key -> key.xboxButtonIndex()?.let { key to it } }.toMap()
        )
        assertEquals(
            mapOf(KeyCode.XBOX_TRIGGER_LEFT to 4, KeyCode.XBOX_TRIGGER_RIGHT to 5),
            KeyCode.entries.mapNotNull { key -> key.xboxTriggerAxis()?.let { key to it } }.toMap()
        )
    }
}
