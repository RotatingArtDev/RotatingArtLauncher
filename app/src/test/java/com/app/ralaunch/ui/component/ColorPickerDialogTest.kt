package com.app.ralaunch.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ColorPickerDialogTest {
    @Test
    fun rgbDefaultsToOpaqueAndAllowsPastedHex() {
        assertEquals(0xFF00ADB5.toInt(), parseColorHex("#00aDb5"))
        assertEquals(0xFFFFFFFF.toInt(), parseColorHex("  ffffff  "))
    }

    @Test
    fun argbPreservesLeadingAlphaAndTransparentRgb() {
        assertEquals(0x00123456, parseColorHex("#00123456"))
        assertEquals(0x80123456.toInt(), parseColorHex("80123456"))
        assertEquals(0xFFFFFFFF.toInt(), parseColorHex("#FFFFFFFF"))
    }

    @Test
    fun invalidInputCannotBeConfirmed() {
        listOf("", "#", "#abc", "1234567", "123456789", "##123456", "+12345", "#12345G", "12 345").forEach {
            assertNull(it, parseColorHex(it))
        }
    }
}
