package com.app.ralaunch.ui.controls.editor

import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.models.ControlData.KeyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BindingLayoutTest {
    @Test
    fun fullKeyboardAndGamepadHaveDistinctReachableKeys() {
        val ansiCodes = (4..99).toSet() - 50 + 101 + (224..231)
        assertEquals(104, keyboardKeys.size)
        assertEquals(ansiCodes, keyboardKeys.map { it.code.code }.toSet())
        assertEquals(17, gamepadKeys.size)
        assertEquals(KeyCode.entries.filter { it.type == KeyType.GAMEPAD }.toSet(), gamepadKeys.map { it.code }.toSet())
        checkGeometry(keyboardKeys, 23f, 6.25f)
        checkGeometry(gamepadKeys, 13f, 5.25f)
    }

    private fun checkGeometry(keys: List<BindingKey>, width: Float, height: Float) {
        keys.forEachIndexed { index, a ->
            assertTrue(a.x >= 0 && a.y >= 0 && a.x + a.width <= width && a.y + a.height <= height)
            keys.take(index).forEach { b ->
                assertTrue("${a.code} overlaps ${b.code}",
                    a.x >= b.x + b.width || b.x >= a.x + a.width ||
                        a.y >= b.y + b.height || b.y >= a.y + a.height)
            }
        }
    }
}
