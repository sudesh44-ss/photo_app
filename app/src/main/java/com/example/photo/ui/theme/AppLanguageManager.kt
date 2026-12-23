package com.example.photo.ui.theme

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LanguageTab(val label: String) {
    ALL("All"),
    INDIA("India"),
    GLOBAL("Global")
}

data class AppLanguage(
    val code: String,
    val englishName: String,
    val nativeName: String,
    val inIndia: Boolean = false,
    val inGlobal: Boolean = false,
    val isRtl: Boolean = false
) {
    val subtitleSummary: String
        get() = when {
            code == AppLanguageManager.SYSTEM_CODE -> englishName
            code == AppLanguageManager.HINGLISH_CODE -> "Hinglish"
            nativeName.equals(englishName, ignoreCase = true) -> englishName
            else -> "$englishName ($nativeName)"
        }
}

/**
 * Manages persisted per-app language selection across All, India, and Global tabs.
 * Uses Android 13+ LocaleManager when available and falls back to AppCompatDelegate.
 */
object AppLanguageManager {
    private const val PREFS_NAME = "glimpse_language_prefs"
    private const val KEY_LANGUAGE_CODE = "selected_language_code"

    const val SYSTEM_CODE = "system"
    const val HINGLISH_CODE = "en-IN-hinglish"

    val ALL_LANGUAGES: List<AppLanguage> = listOf(
        AppLanguage(SYSTEM_CODE, "System Default", "Follow device language", inIndia = false, inGlobal = false),
        AppLanguage("en", "English", "English", inIndia = true, inGlobal = true),
        AppLanguage(HINGLISH_CODE, "Hinglish", "Roman Hindi (Hinglish)", inIndia = true, inGlobal = false),
        AppLanguage("hi", "Hindi", "हिन्दी", inIndia = true, inGlobal = true),
        AppLanguage("bn", "Bengali", "বাংলা", inIndia = true, inGlobal = true),
        AppLanguage("mr", "Marathi", "मराठी", inIndia = true, inGlobal = false),
        AppLanguage("te", "Telugu", "తెలుగు", inIndia = true, inGlobal = false),
        AppLanguage("ta", "Tamil", "தமிழ்", inIndia = true, inGlobal = false),
        AppLanguage("gu", "Gujarati", "ગુજરાતી", inIndia = true, inGlobal = false),
        AppLanguage("ur", "Urdu", "اردو", inIndia = true, inGlobal = false, isRtl = true),
        AppLanguage("kn", "Kannada", "ಕನ್ನಡ", inIndia = true, inGlobal = false),
        AppLanguage("or", "Odia", "ଓଡ଼ିଆ", inIndia = true, inGlobal = false),
        AppLanguage("ml", "Malayalam", "മലയാളം", inIndia = true, inGlobal = false),
        AppLanguage("pa", "Punjabi", "ਪੰਜਾਬੀ", inIndia = true, inGlobal = false),
        AppLanguage("zh-CN", "Mandarin Chinese (Simplified)", "简体中文", inIndia = false, inGlobal = true),
        AppLanguage("es", "Spanish", "Español", inIndia = false, inGlobal = true),
        AppLanguage("fr", "French", "Français", inIndia = false, inGlobal = true),
        AppLanguage("pt", "Portuguese", "Português", inIndia = false, inGlobal = true),
        AppLanguage("ru", "Russian", "Русский", inIndia = false, inGlobal = true),
        AppLanguage("ja", "Japanese", "日本語", inIndia = false, inGlobal = true),
        AppLanguage("de", "German", "Deutsch", inIndia = false, inGlobal = true),
        AppLanguage("ko", "Korean", "한국어", inIndia = false, inGlobal = true)
    )

    private val _selectedLanguageFlow = MutableStateFlow(ALL_LANGUAGES.first())
    val selectedLanguageFlow: StateFlow<AppLanguage> = _selectedLanguageFlow.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedCode = prefs.getString(KEY_LANGUAGE_CODE, SYSTEM_CODE) ?: SYSTEM_CODE
            _selectedLanguageFlow.value = ALL_LANGUAGES.firstOrNull { it.code == savedCode } ?: ALL_LANGUAGES.first()
            initialized = true
        }
    }

    fun selectLanguage(context: Context, language: AppLanguage) {
        _selectedLanguageFlow.value = language
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE_CODE, language.code)
            .apply()
        applyLocale(context, language.code)
        // Recreate FragmentActivity cleanly on pre-Android 13 where LocaleManager doesn't auto-recreate
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            (context as? android.app.Activity)?.recreate()
        }
    }

    /**
     * Wraps a Context with the persisted locale configuration for Android 12 and below
     * (and as a safe fallback on cold start across all API levels).
     */
    fun wrapContext(base: Context): Context {
        val prefs = base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedCode = prefs.getString(KEY_LANGUAGE_CODE, SYSTEM_CODE) ?: SYSTEM_CODE
        if (savedCode == SYSTEM_CODE) return base
        val bcp47Tag = if (savedCode == HINGLISH_CODE) "en-IN" else savedCode
        val locale = java.util.Locale.forLanguageTag(bcp47Tag)
        java.util.Locale.setDefault(locale)
        val config = android.content.res.Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun filterLanguages(tab: LanguageTab, query: String): List<AppLanguage> {
        val base = when (tab) {
            LanguageTab.ALL -> ALL_LANGUAGES
            LanguageTab.INDIA -> ALL_LANGUAGES.filter { it.inIndia }
            LanguageTab.GLOBAL -> ALL_LANGUAGES.filter { it.inGlobal }
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) return base
        return base.filter { lang ->
            lang.englishName.lowercase().contains(q) ||
                lang.nativeName.lowercase().contains(q) ||
                lang.code.lowercase().contains(q)
        }
    }

    private fun applyLocale(context: Context, code: String) {
        val bcp47Tag = when (code) {
            SYSTEM_CODE -> ""
            HINGLISH_CODE -> "en-IN"
            else -> code
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val lm = context.getSystemService(LocaleManager::class.java)
                if (lm != null) {
                    lm.applicationLocales = if (bcp47Tag.isEmpty()) {
                        LocaleList.getEmptyLocaleList()
                    } else {
                        LocaleList.forLanguageTags(bcp47Tag)
                    }
                    return
                }
            }
        }
        runCatching {
            val locales = if (bcp47Tag.isEmpty()) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(bcp47Tag)
            }
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }
}
