package com.example.photo.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemePreset(val displayName: String, val subtitle: String) {
    DEFAULT("Default", "Liquid Glass & AMOLED"),
    EDITORIAL("Editorial", "Warm parchment & serif headings")
}

object ThemePresetManager {
    private const val PREFS_NAME = "glimpse_theme_preset_prefs"
    private const val KEY_PRESET = "theme_preset"

    private var initialized = false
    private val _presetFlow = MutableStateFlow(ThemePreset.DEFAULT)
    val presetFlow: StateFlow<ThemePreset> = _presetFlow.asStateFlow()

    fun ensureInitialized(context: Context) {
        if (initialized) return
        initialized = true
        val saved = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PRESET, ThemePreset.DEFAULT.name)
        _presetFlow.value = ThemePreset.entries.firstOrNull { it.name == saved } ?: ThemePreset.DEFAULT
    }

    fun setPreset(context: Context, preset: ThemePreset) {
        initialized = true
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PRESET, preset.name)
            .apply()
        _presetFlow.value = preset
    }
}
