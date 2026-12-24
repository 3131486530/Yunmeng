package com.Yunmeng.love.core.theme

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 主题模式：跟随系统、强制浅色、强制深色。 */
enum class ThemeMode(val storageKey: String) {
    System("system"),
    Light("light"),
    Dark("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.storageKey == key } ?: System
    }
}

/** 外观设置：主题模式与动态取色（Android 12 起由系统壁纸取色）。 */
data class AppearanceSettings(
    val mode: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = false,
) {
    companion object {
        val Default: AppearanceSettings = AppearanceSettings()
    }
}

private val Context.themeDataStore by preferencesDataStore(name = "theme_preferences")

private val KEY_MODE = stringPreferencesKey("theme_mode")
private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_enabled")

class ThemePreferences(private val context: Context) {

    val settings: Flow<AppearanceSettings> = context.themeDataStore.data.map { prefs ->
        AppearanceSettings(
            mode = ThemeMode.fromKey(prefs[KEY_MODE]),
            dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: false,
        )
    }

    suspend fun setMode(mode: ThemeMode) {
        context.themeDataStore.edit { prefs -> prefs[KEY_MODE] = mode.storageKey }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.themeDataStore.edit { prefs -> prefs[KEY_DYNAMIC_COLOR] = enabled }
    }
}
