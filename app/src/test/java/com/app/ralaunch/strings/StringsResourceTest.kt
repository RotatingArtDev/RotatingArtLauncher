package com.app.ralaunch.strings

import androidx.compose.runtime.snapshots.Snapshot
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.strings.StringsResource.Language
import com.app.ralaunch.strings.generated.En
import com.app.ralaunch.strings.generated.Es
import com.app.ralaunch.strings.generated.Ru
import com.app.ralaunch.strings.generated.ZhHans
import com.app.ralaunch.utils.controls.KeyMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class StringsResourceTest {
    @Test
    fun regionalCodesSelectTheCorrectCatalogAndLanguageName() {
        assertEquals("Русский", Language.Ru.string())
        assertEquals("Español", Language.Es.string())
        assertEquals("ru-RU", Language.fromCode("ru").localeTag)
        assertEquals("es-ES", Language.fromCode("es").localeTag)
        assertEquals(Language.Ru, StringsResource.fromSystemLocale(Locale.forLanguageTag("ru-KZ")))
        assertEquals(Language.Es, StringsResource.fromSystemLocale(Locale.forLanguageTag("es-MX")))
        assertEquals(Language.En, StringsResource.fromSystemLocale(Locale.FRENCH))
        assertEquals(Language.System, Language.fromCode("auto"))
        assertEquals(Language.System, Language.fromCode("unknown"))

        val previousCode = AppConfig.c.language
        val previousStrings = StringsResource.Strings
        try {
            AppConfig.c.language = "ru-RU"
            StringsResource.refreshLanguage()
            assertEquals(Ru, StringsResource.Strings)
            assertEquals("Пробел", KeyMapper.getKeyName(KeyCode.KEYBOARD_SPACE))
            AppConfig.c.language = "es_MX"
            StringsResource.refreshLanguage()
            assertEquals(Es, StringsResource.Strings)
            assertEquals("Espacio", KeyMapper.getKeyName(KeyCode.KEYBOARD_SPACE))
        } finally {
            AppConfig.c.language = previousCode
            StringsResource.Strings = previousStrings
        }
    }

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
        assertEquals("Плотность сетки: 8 × 8", Ru.editor.gridDensity(8))
        assertEquals("Densidad de la cuadrícula: 8 × 8", Es.editor.gridDensity(8))
        for (strings in listOf(En, ZhHans, Ru, Es)) {
            val agreement = strings.initialization.agreementBody("Launcher", "Accept")
            assertTrue(agreement.contains("Launcher"))
            assertTrue(agreement.contains("Accept"))
            assertTrue(agreement.contains("\n\n"))
            assertEquals(2, strings.editor.polygonInstructionLines.lines().size)
        }
    }
}
