package com.Yunmeng.love.core.theme

import android.content.Context

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 深浅模式。 */
enum class ThemeMode(val storageKey: String) {
    System("system"),
    Light("light"),
    Dark("dark"),
    ;

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.storageKey == key } ?: System
    }
}

/**
 * 内置主题配色。
 *
 * 每个主题由一组种子色推导出完整的浅色与深色 scheme，不再依赖系统动态取色，
 * 保证同一主题在浅色与深色下同源，也不会因为机型不同而变色。
 */
enum class ThemePalette(val storageKey: String) {
    Cloud("cloud"),
    Bamboo("bamboo"),
    Ocean("ocean"),
    Sunset("sunset"),
    Ink("ink"),
    Sakura("sakura"),
    Amber("amber"),
    Pine("pine"),
    Glacier("glacier"),
    Plum("plum"),
    Coral("coral"),
    Moss("moss"),
    Iris("iris"),
    Jade("jade"),
    Cocoa("cocoa"),
    Mint("mint"),
    Wine("wine"),
    Copper("copper"),
    Slate("slate"),
    Lilac("lilac"),
    Sepia("sepia"),
    Peach("peach"),
    Indigo("indigo"),
    Fern("fern"),
    Cobalt("cobalt"),
    Olive("olive"),
    Cherry("cherry"),
    Aurora("aurora"),
    Graphite("graphite"),
    Honey("honey"),
    Quartz("quartz"),
    Sandalwood("sandalwood"),
    ;

    companion object {
        fun fromKey(key: String?): ThemePalette = entries.firstOrNull { it.storageKey == key } ?: Cloud
    }
}

/** 外观设置：深浅模式 + 内置主题配色。 */
data class AppearanceSettings(
    val mode: ThemeMode = ThemeMode.System,
    val palette: ThemePalette = ThemePalette.Cloud,
) {
    companion object {
        val Default = AppearanceSettings()
    }
}

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "theme_preferences")

class ThemePreferences(private val context: Context) {

    private object Keys {
        val mode = stringPreferencesKey("theme_mode")
        val palette = stringPreferencesKey("theme_palette")
    }

    val settings: Flow<AppearanceSettings> = context.themeDataStore.data.map { prefs ->
        AppearanceSettings(
            mode = ThemeMode.fromKey(prefs[Keys.mode]),
            palette = ThemePalette.fromKey(prefs[Keys.palette]),
        )
    }

    suspend fun setMode(mode: ThemeMode) {
        context.themeDataStore.edit { prefs -> prefs[Keys.mode] = mode.storageKey }
    }

    suspend fun setPalette(palette: ThemePalette) {
        context.themeDataStore.edit { prefs -> prefs[Keys.palette] = palette.storageKey }
    }
}
