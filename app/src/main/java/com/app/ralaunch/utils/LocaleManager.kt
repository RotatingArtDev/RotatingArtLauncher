package com.app.ralaunch.utils

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.config.AppConstants
import org.json.JSONObject
import java.io.File
import java.util.Locale

object LocaleManager {
    private const val LANGUAGE_AUTO = "auto"
    private const val LANGUAGE_ZH = "zh"
    private const val LANGUAGE_EN = "en"
    private const val LANGUAGE_RU = "ru"
    private const val LANGUAGE_ES = "es"

    private val LOCALE_RUSSIAN = Locale.forLanguageTag("ru")
    private val LOCALE_SPANISH = Locale.forLanguageTag("es")

    private var currentLanguage: String = LANGUAGE_AUTO

    fun applyLanguage(context: Context?): Context? {
        context ?: return null
        val language = readLanguage(context)
        currentLanguage = language
        if (language == LANGUAGE_AUTO) return context

        val localeList = LocaleList(getLocaleFromLanguage(language))
        LocaleList.setDefault(localeList)
        val config = Configuration(context.resources.configuration)
        config.setLocales(localeList)
        return context.createConfigurationContext(config)
    }

    private fun getLocaleFromLanguage(language: String): Locale = when (normalizeLanguageCode(language)) {
        LANGUAGE_ZH -> Locale.SIMPLIFIED_CHINESE
        LANGUAGE_EN -> Locale.ENGLISH
        LANGUAGE_RU -> LOCALE_RUSSIAN
        LANGUAGE_ES -> LOCALE_SPANISH
        else -> Locale.getDefault()
    }

    private fun readLanguage(context: Context): String {
        // 启动早期（AppConfig 尚未 load）直接读设置文件；写入均同步落盘，两者始终一致
        val language = readLanguageFromSettingsFile(context)
            ?: AppConfig.value.language

        return language.takeIf { it.isNotBlank() }
            ?: currentLanguage.takeIf { it.isNotBlank() }
            ?: LANGUAGE_AUTO
    }

    private fun readLanguageFromSettingsFile(context: Context): String? {
        return runCatching {
            val settingsFile = File(context.filesDir, AppConstants.Files.SETTINGS)
            if (!settingsFile.exists()) return null

            val raw = settingsFile.readText()
            if (raw.isBlank()) return null

            JSONObject(raw).opt("language") as? String
        }.getOrNull()
    }

    private fun normalizeLanguageCode(language: String?): String {
        val value = language
            ?.trim()
            ?.lowercase(Locale.ROOT)
            .orEmpty()

        return when {
            value.isBlank() -> LANGUAGE_AUTO
            value == LANGUAGE_AUTO || value == "follow system" || value == "跟随系统" -> LANGUAGE_AUTO
            value.startsWith("zh") || value == "简体中文" || value == "繁體中文" -> LANGUAGE_ZH
            value.startsWith("en") || value == "english" -> LANGUAGE_EN
            value.startsWith("ru") || value == "русский" -> LANGUAGE_RU
            value.startsWith("es") || value == "español" -> LANGUAGE_ES
            else -> LANGUAGE_AUTO
        }
    }
}
