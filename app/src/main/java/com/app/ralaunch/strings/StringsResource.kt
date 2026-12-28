package com.app.ralaunch.strings

import android.content.res.Resources
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.strings.generated.En as EnglishStrings
import com.app.ralaunch.strings.generated.Es as SpanishStrings
import com.app.ralaunch.strings.generated.LocaleStrings
import com.app.ralaunch.strings.generated.Ru as RussianStrings
import com.app.ralaunch.strings.generated.ZhHans as ChineseStrings

/*******************************************************************************
 * RotatingArtLauncher - StringsResource
 *
 * This file is part of the RotatingArtLauncher project.
 *
 * Copyright (C) 2026 RotatingArtLauncher Contributors
 *
 * Created by: eternalfuture-e38299 (2026/7/5)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *******************************************************************************/

object StringsResource {
    var Strings by mutableStateOf<LocaleStrings>(ChineseStrings)

    internal fun refreshLanguage() {
        // 只读内存配置（AppConfig.c），避免启动阶段触发落盘
        updateStrings(Language.fromCode(AppConfig.c.language))
    }

    fun setLanguage(code: Language) {
        AppConfig.s.language = code.code
        updateStrings(code)
    }

    private fun updateStrings(code: Language) {
        Strings = code.catalog ?: checkNotNull(fromSystemLocale().catalog)
    }

    enum class Language(val code: String, val catalog: LocaleStrings?) {
        System("auto", null),
        ZhHans("zh", ChineseStrings),
        En("en", EnglishStrings),
        Ru("ru", RussianStrings),
        Es("es", SpanishStrings);

        fun string(): String = when (this) {
            System -> Strings.settings.system
            ZhHans -> ChineseStrings.settings.appearance.chinese
            En -> EnglishStrings.settings.appearance.english
            Ru -> RussianStrings.settings.appearance.russian
            Es -> SpanishStrings.settings.appearance.spanish
        }

        val localeTag: String
            get() = when (this) {
                System -> fromSystemLocale().localeTag
                ZhHans -> "zh-CN"
                En -> "en-US"
                Ru -> "ru-RU"
                Es -> "es-ES"
            }

        companion object {
            fun fromCode(code: String): Language {
                val language = code.trim().substringBefore('-').substringBefore('_')
                return entries.firstOrNull { it.code.equals(language, ignoreCase = true) } ?: System
            }
        }
    }

    // LocaleManager 可能已覆盖进程默认语言，跟随系统时读取设备配置。
    fun fromSystemLocale(locale: java.util.Locale = Resources.getSystem().configuration.locales[0]): Language =
        Language.fromCode(locale.language).takeUnless { it == Language.System } ?: Language.En

    fun getCurrentLanguage(): Language = Language.fromCode(AppConfig.c.language)
}
