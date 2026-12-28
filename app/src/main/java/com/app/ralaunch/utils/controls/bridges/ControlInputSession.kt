package com.app.ralaunch.utils.controls.bridges

import com.app.ralaunch.models.ControlData.KeyCode

/** UI-thread input shared by one layout. Only active controls are retained. */
internal class ControlInputSession(private val output: ControlInputBridge) {
    private val keys = Buttons(output::sendKey)
    private val mouse = Buttons(output::sendMouseButton)
    private val gamepad = Buttons(output::sendXboxButton)
    private val left = Stick(output::sendXboxLeftStick)
    private val right = Stick(output::sendXboxRightStick)
    private val leftTrigger = Trigger(KeyCode.XBOX_TRIGGER_LEFT)
    private val rightTrigger = Trigger(KeyCode.XBOX_TRIGGER_RIGHT)

    fun newSource(): ControlInputBridge = Source()

    fun reset() {
        keys.reset()
        mouse.reset()
        gamepad.reset()
        left.reset()
        right.reset()
        leftTrigger.reset()
        rightTrigger.reset()
    }

    // Motion, wheel impulses and IME commands pass through without acquiring a hold.
    private inner class Source : ControlInputBridge by output {
        override fun sendKey(keycode: KeyCode, isDown: Boolean) = keys.set(this, keycode, isDown)
        override fun sendMouseButton(button: KeyCode, isDown: Boolean) = mouse.set(this, button, isDown)
        override fun sendXboxButton(xboxButton: KeyCode, isDown: Boolean) = gamepad.set(this, xboxButton, isDown)
        override fun sendXboxLeftStick(x: Float, y: Float) = left.set(this, x, y)
        override fun sendXboxRightStick(x: Float, y: Float) = right.set(this, x, y)

        override fun sendXboxTrigger(xboxTrigger: KeyCode, value: Float) {
            when (xboxTrigger) {
                KeyCode.XBOX_TRIGGER_LEFT -> leftTrigger.set(this, value)
                KeyCode.XBOX_TRIGGER_RIGHT -> rightTrigger.set(this, value)
                else -> return
            }
        }
    }

    private class Buttons(private val send: (KeyCode, Boolean) -> Unit) {
        private val owners = mutableMapOf<KeyCode, MutableSet<Source>>()

        fun set(source: Source, key: KeyCode, down: Boolean) {
            if (down) {
                val held = owners.getOrPut(key) { mutableSetOf() }
                if (held.add(source) && held.size == 1) send(key, true)
            } else {
                val held = owners[key] ?: return
                if (held.remove(source) && held.isEmpty()) {
                    owners.remove(key)
                    send(key, false)
                }
            }
        }

        fun reset() {
            owners.keys.forEach { send(it, false) }
            owners.clear()
        }
    }

    /** The last moved stick wins until centered, then the previous position resumes. */
    private class Stick(private val send: (Float, Float) -> Unit) {
        private class Position(val source: Source, var x: Float, var y: Float)
        private val active = ArrayList<Position>()

        fun set(source: Source, x: Float, y: Float) {
            val last = active.lastOrNull()
            val oldX = last?.x ?: 0f
            val oldY = last?.y ?: 0f
            val index = active.indexOfLast { it.source === source }
            if (x == 0f && y == 0f) {
                if (index < 0) return
                active.removeAt(index)
            } else if (index < 0) {
                active.add(Position(source, x, y))
            } else {
                val position = active[index]
                position.x = x
                position.y = y
                if (index != active.lastIndex) active.add(active.removeAt(index))
            }
            val nextX = active.lastOrNull()?.x ?: 0f
            val nextY = active.lastOrNull()?.y ?: 0f
            if (oldX != nextX || oldY != nextY) send(nextX, nextY)
        }

        fun reset() {
            if (active.isEmpty()) return
            active.clear()
            send(0f, 0f)
        }
    }

    /** SDL joystick triggers are signed; use the strongest outstanding press. */
    private inner class Trigger(private val key: KeyCode) {
        private val values = mutableMapOf<Source, Float>()
        private var current = TRIGGER_RELEASED

        fun set(source: Source, value: Float) {
            if (value <= TRIGGER_RELEASED) values.remove(source) else values[source] = value
            val next = values.values.maxOrNull() ?: TRIGGER_RELEASED
            if (next == current) return
            current = next
            output.sendXboxTrigger(key, next)
        }

        fun reset() {
            if (values.isEmpty()) return
            values.clear()
            current = TRIGGER_RELEASED
            output.sendXboxTrigger(key, current)
        }
    }
}
