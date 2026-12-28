package com.app.ralaunch.utils.controls.bridges

import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.utils.controls.sendBinding
import io.mockk.mockk
import io.mockk.verifySequence
import org.junit.Test

class ControlInputSessionTest {
    private val output = mockk<ControlInputBridge>(relaxUnitFun = true)
    private val session = ControlInputSession(output)
    private val a = session.newSource()
    private val b = session.newSource()

    @Test
    fun sharedBindingsIgnoreDuplicatesAndReleaseOnlyAfterTheirLastOwner() {
        val key = KeyCode.KEYBOARD_KP_ENTER
        val mouse = KeyCode.MOUSE_LEFT
        val pad = KeyCode.XBOX_BUTTON_LB
        for (binding in listOf(key, mouse, pad)) {
            a.sendBinding(binding, true)
            a.sendBinding(binding, true)
            b.sendBinding(binding, false)
            b.sendBinding(binding, true)
            a.sendBinding(binding, false)
            a.sendBinding(binding, false)
        }
        b.sendMouseButton(mouse, false)
        b.sendBinding(key, false)
        b.sendBinding(pad, false)
        session.reset()

        verifySequence {
            output.sendKey(key, true)
            output.sendMouseButton(mouse, true)
            output.sendXboxButton(pad, true)
            output.sendMouseButton(mouse, false)
            output.sendKey(key, false)
            output.sendXboxButton(pad, false)
        }
    }

    @Test
    fun resetReleasesAllChannelsOnceAndExistingSourcesCanPressAgain() {
        val key = KeyCode.KEYBOARD_KP_ENTER
        val mouse = KeyCode.MOUSE_RIGHT
        val pad = KeyCode.XBOX_BUTTON_A
        val trigger = KeyCode.XBOX_TRIGGER_LEFT
        a.sendBinding(key, true)
        b.sendBinding(key, true)
        b.sendMouseButton(mouse, true)
        b.sendBinding(pad, true)
        a.sendXboxLeftStick(0.5f, 0f)
        b.sendXboxRightStick(-1f, 1f)
        a.sendBinding(trigger, true)
        b.sendBinding(trigger, true)
        session.reset()
        session.reset()
        a.sendBinding(key, false)
        b.sendBinding(trigger, false)
        a.sendBinding(key, true)
        b.sendBinding(key, false)
        a.sendBinding(key, false)

        verifySequence {
            output.sendKey(key, true)
            output.sendMouseButton(mouse, true)
            output.sendXboxButton(pad, true)
            output.sendXboxLeftStick(0.5f, 0f)
            output.sendXboxRightStick(-1f, 1f)
            output.sendXboxTrigger(trigger, 1f)
            output.sendKey(key, false)
            output.sendMouseButton(mouse, false)
            output.sendXboxButton(pad, false)
            output.sendXboxLeftStick(0f, 0f)
            output.sendXboxRightStick(0f, 0f)
            output.sendXboxTrigger(trigger, -1f)
            output.sendKey(key, true)
            output.sendKey(key, false)
        }
    }

    @Test
    fun centeringRestoresTheOtherStickOnlyWhenTheCurrentOwnerLetsGo() {
        a.sendXboxLeftStick(1f, 0f)
        b.sendXboxLeftStick(0f, -1f)
        b.sendXboxLeftStick(0f, -1f)
        b.sendXboxLeftStick(0f, 0f)
        b.sendXboxLeftStick(0.5f, 1f)
        a.sendXboxLeftStick(0f, 0f)
        b.sendXboxLeftStick(0f, 0f)
        session.reset()

        verifySequence {
            output.sendXboxLeftStick(1f, 0f)
            output.sendXboxLeftStick(0f, -1f)
            output.sendXboxLeftStick(1f, 0f)
            output.sendXboxLeftStick(0.5f, 1f)
            output.sendXboxLeftStick(0f, 0f)
        }
    }

    @Test
    fun triggersRetainTheStrongestPressIndependently() {
        val left = KeyCode.XBOX_TRIGGER_LEFT
        val right = KeyCode.XBOX_TRIGGER_RIGHT
        a.sendBinding(left, true)
        b.sendXboxTrigger(left, 0.25f)
        b.sendBinding(right, true)
        a.sendBinding(left, false)
        b.sendBinding(left, false)
        session.reset()

        verifySequence {
            output.sendXboxTrigger(left, 1f)
            output.sendXboxTrigger(right, 1f)
            output.sendXboxTrigger(left, 0.25f)
            output.sendXboxTrigger(left, -1f)
            output.sendXboxTrigger(right, -1f)
        }
    }

    @Test
    fun repeatedImpulsesAndTextCommandsDoNotAcquireHolds() {
        a.sendMouseMove(-2f, 5f)
        b.sendMousePosition(10f, 30f)
        repeat(2) { a.sendBinding(KeyCode.MOUSE_WHEEL_UP, true) }
        a.sendBinding(KeyCode.SPECIAL_KEYBOARD, true)
        a.sendBinding(KeyCode.SPECIAL_KEYBOARD, false)
        session.reset()
        b.sendMouseMove(1f, 0f)
        b.stopTextInput()

        verifySequence {
            output.sendMouseMove(-2f, 5f)
            output.sendMousePosition(10f, 30f)
            output.sendMouseWheel(1f)
            output.sendMouseWheel(1f)
            output.startTextInput()
            output.sendMouseMove(1f, 0f)
            output.stopTextInput()
        }
    }
}
