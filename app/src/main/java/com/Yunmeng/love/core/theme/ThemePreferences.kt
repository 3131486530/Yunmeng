package com.Yunmeng.love.core.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 主题模式：跟随系统 / 强制浅色 / 强制深色。 */
enum class ThemeMode(val storageKey: String) {
    System("system"),
    Light("light"),
    Dark("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.storageKey == key } ?: System
    }
}

/** 外观设置：主题模式与动态取色开关。旧配置缺失时回落跟随系统 + 关闭动态取色。 */
data class AppearanceSettings(
    val mode: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = false,
) {
    companion object {
        val Default = AppearanceSettings()
    }
}

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "theme_preferences")

class ThemePreferences(private val context: Context) {

    private object Keys {
        val mode = stringPreferencesKey("theme_mode")
        val dynamicColor = booleanPreferencesKey("dynamic_color_enabled")
    }

    val settings: Flow<AppearanceSettings> = context.themeDataStore.data.map { prefs ->
        AppearanceSettings(
            mode = ThemeMode.fromKey(prefs[Keys.mode]),
            dynamicColor = prefs[Keys.dynamicColor] ?: false,
        )
    }

    suspend fun setMode(mode: ThemeMode) {
        context.themeDataStore.edit { prefs -> prefs[Keys.mode] = mode.storageKey }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.themeDataStore.edit { prefs -> prefs[Keys.dynamicColor] = enabled }
    }
}
