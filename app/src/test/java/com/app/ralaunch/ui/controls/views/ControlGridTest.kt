package com.app.ralaunch.ui.controls.views

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlGridTest {
    @Test
    fun gridIsCenteredAndMatchesDragTargets() {
        for (length in listOf(2340, 1080, 2341, 1081, 2000, 49)) {
            val center = length / 2
            val lines = ControlLayout.gridLines(length)
            assertTrue(center in lines)
            assertEquals(50, lines.step)
            assertEquals(length % 2, length - lines.last - lines.first)
            for (line in lines) {
                for (offset in -24..24) {
                    assertEquals(line, ControlLayout.nearestGridLine(line + offset, center))
                }
            }
        }
    }
}
