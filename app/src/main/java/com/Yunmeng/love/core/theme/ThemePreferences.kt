package com.Yunmeng.love.core.theme

import android.content.Context

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

import com.Yunmeng.love.core.editor.EditorFontCatalog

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
        fun fromKey(key: String?): ThemePalette = entries.firstOrNull { it.storageKey == key } ?: Fern
    }
}

/** 界面文字字号可调范围与步进，只缩放主题排版。 */
const val INTERFACE_FONT_SCALE_MIN = 0.8f
const val INTERFACE_FONT_SCALE_MAX = 1.4f
const val INTERFACE_FONT_SCALE_STEP = 0.05f

/** 界面文字颜色「跟随主题」档位。 */
const val INTERFACE_TEXT_COLOR_FOLLOW_THEME = 0

/** 界面文字颜色预设，与界面字体的字号一起写进主题排版。 */
enum class InterfaceTextColor(val argb: Int) {
    FollowTheme(INTERFACE_TEXT_COLOR_FOLLOW_THEME),
    Ink(0xFF1A1A1A.toInt()),
    Sepia(0xFF5B4636.toInt()),
    Green(0xFF1F4D3A.toInt()),
    Navy(0xFF1B2A4A.toInt()),
    ;

    companion object {
        fun fromArgb(argb: Int): InterfaceTextColor? =
            entries.firstOrNull { it.argb == argb && it != FollowTheme }
    }
}

/**
 * 外观设置：深浅模式 + 内置主题配色 + 界面字体。
 *
 * [fontId]、[interfaceFontScale]、[interfaceTextColorArgb] 都只作用界面文字，
 * 写作台正文、章节标题与阅读正文各自读编辑器偏好，不读这里的值。
 */
data class AppearanceSettings(
    val mode: ThemeMode = ThemeMode.System,
    val palette: ThemePalette = ThemePalette.Fern,
    /** 界面字体：内置字体族 id 或 file:导入文件名。 */
    val fontId: String = EditorFontCatalog.SYSTEM_FONT_ID,
    /** 界面文字字号比例，只缩放主题排版的全部字号与行高。 */
    val interfaceFontScale: Float = 1.15f,
    /** 界面文字颜色；[INTERFACE_TEXT_COLOR_FOLLOW_THEME] 表示跟随主题。 */
    val interfaceTextColorArgb: Int = INTERFACE_TEXT_COLOR_FOLLOW_THEME,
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
        val fontId = stringPreferencesKey("global_font_id")
        val interfaceFontScale = floatPreferencesKey("interface_font_scale_v2")
        val interfaceTextColor = intPreferencesKey("interface_text_color")
    }

    val settings: Flow<AppearanceSettings> = context.themeDataStore.data.map { prefs ->
        AppearanceSettings(
            mode = ThemeMode.fromKey(prefs[Keys.mode]),
            palette = ThemePalette.fromKey(prefs[Keys.palette]),
            fontId = prefs[Keys.fontId] ?: EditorFontCatalog.SYSTEM_FONT_ID,
            interfaceFontScale = (prefs[Keys.interfaceFontScale] ?: 1.15f)
                .coerceIn(INTERFACE_FONT_SCALE_MIN, INTERFACE_FONT_SCALE_MAX),
            interfaceTextColorArgb = prefs[Keys.interfaceTextColor] ?: INTERFACE_TEXT_COLOR_FOLLOW_THEME,
        )
    }

    suspend fun setMode(mode: ThemeMode) {
        context.themeDataStore.edit { prefs -> prefs[Keys.mode] = mode.storageKey }
    }

    suspend fun setPalette(palette: ThemePalette) {
        context.themeDataStore.edit { prefs -> prefs[Keys.palette] = palette.storageKey }
    }

    /** 记录界面字体；只影响界面排版，不碰写作台与阅读页正文。 */
    suspend fun setFontId(fontId: String) {
        context.themeDataStore.edit { prefs -> prefs[Keys.fontId] = fontId }
    }

    /** 记录界面文字字号比例，越界值直接夹到可调区间。 */
    suspend fun setInterfaceFontScale(scale: Float) {
        val clamped = scale.coerceIn(INTERFACE_FONT_SCALE_MIN, INTERFACE_FONT_SCALE_MAX)
        context.themeDataStore.edit { prefs -> prefs[Keys.interfaceFontScale] = clamped }
    }

    /** 记录界面文字颜色；[INTERFACE_TEXT_COLOR_FOLLOW_THEME] 表示回到跟随主题。 */
    suspend fun setInterfaceTextColor(argb: Int) {
        context.themeDataStore.edit { prefs -> prefs[Keys.interfaceTextColor] = argb }
    }
}
