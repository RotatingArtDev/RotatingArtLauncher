package com.app.ralaunch.strings

import androidx.compose.runtime.snapshots.Snapshot
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.strings.generated.En
import com.app.ralaunch.strings.generated.ZhHans
import com.app.ralaunch.utils.controls.KeyMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StringsResourceTest {
    @Test
    fun overlayReadsConfiguredLanguageAcrossSnapshots() {
        val previousCode = AppConfig.c.language
        val previousStrings = StringsResource.Strings
        try {
            AppConfig.c.language = "en"
            StringsResource.refreshLanguage()
            val overlay = Snapshot.takeSnapshot()
            try {
                AppConfig.c.language = "zh"
                StringsResource.refreshLanguage()
                assertEquals(En.editor.menu, overlay.enter { StringsResource.Strings.editor.menu })
                assertEquals(ZhHans.editor.menu, StringsResource.Strings.editor.menu)
            } finally {
                overlay.dispose()
            }
        } finally {
            AppConfig.c.language = previousCode
            StringsResource.Strings = previousStrings
        }
    }

    @Test
    fun changingLanguageRefreshesKeyNamesWithoutRestarting() {
        val previous = StringsResource.Strings
        try {
            StringsResource.Strings = En
            assertEquals("Space", KeyMapper.getKeyName(KeyCode.KEYBOARD_SPACE))
            StringsResource.Strings = ZhHans
            assertEquals("空格", KeyMapper.getKeyName(KeyCode.KEYBOARD_SPACE))
            assertEquals("未绑定", KeyMapper.getKeyName(KeyCode.UNKNOWN))
            assertEquals("A", KeyMapper.getKeyName(KeyCode.KEYBOARD_A))
        } finally {
            StringsResource.Strings = previous
        }
    }

    @Test
    fun generatedStringsPreserveRepeatedArgumentsAndLineBreaks() {
        assertEquals("Grid Density: 8 x 8", En.editor.gridDensity(8))
        assertEquals("网格密度: 8×8", ZhHans.editor.gridDensity(8))
        for (strings in listOf(En, ZhHans)) {
            val agreement = strings.initialization.agreementBody("Launcher", "Accept")
            assertTrue(agreement.contains("Launcher"))
            assertTrue(agreement.contains("Accept"))
            assertTrue(agreement.contains("\n\n"))
            assertEquals(2, strings.editor.polygonInstructionLines.lines().size)
        }
    }
}
