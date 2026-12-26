package com.Yunmeng.love.core.reader

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.Yunmeng.love.core.editor.EditorFontCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** 阅读排版偏好，持久化在 DataStore。 */
data class ReaderStyle(
    val fontSizeSp: Int = DEFAULT_FONT_SIZE,
    val lineHeightMultiplier: Float = DEFAULT_LINE_HEIGHT,
    val serifEnabled: Boolean = false,
    /** 正文全局字体：内置字体族 id 或 file:导入文件名，system 表示跟随衬线开关。 */
    val fontId: String = EditorFontCatalog.SYSTEM_FONT_ID,
    /** 正文颜色：COLOR_FOLLOW_THEME 表示跟随主题，其它值为自定义 ARGB。 */
    val fontColorArgb: Int = COLOR_FOLLOW_THEME,
) {
    companion object {
        const val DEFAULT_FONT_SIZE = 18
        const val DEFAULT_LINE_HEIGHT = 1.8f
        const val MIN_FONT_SIZE = 12
        const val MAX_FONT_SIZE = 32
        const val MIN_LINE_HEIGHT = 1.2f
        const val MAX_LINE_HEIGHT = 2.6f
        const val LINE_HEIGHT_STEP = 0.2f

        /** 正文颜色跟随主题的哨兵值，0 为全透明，不会与任何自定义色冲突。 */
        const val COLOR_FOLLOW_THEME = 0
    }
}

private val Context.readerDataStore by preferencesDataStore(name = "reader_preferences")

private val KEY_FONT_SIZE = intPreferencesKey("font_size_sp")
private val KEY_LINE_HEIGHT = floatPreferencesKey("line_height_multiplier")
private val KEY_SERIF = booleanPreferencesKey("serif_enabled")
private val KEY_FONT_ID = stringPreferencesKey("reader_font_id")
private val KEY_FONT_COLOR = intPreferencesKey("reader_font_color_argb")

class ReaderPreferences(private val context: Context) {

    /**
     * 首帧后由后台线程调用：把 DataStore 的首次读盘提前到启动后，
     * 免得用户第一次进阅读页时才付这笔磁盘时间。
     */
    suspend fun prewarm() {
        runCatching { context.readerDataStore.data.first() }
    }

    val style: Flow<ReaderStyle> = context.readerDataStore.data.map { prefs ->
        ReaderStyle(
            fontSizeSp = prefs[KEY_FONT_SIZE] ?: ReaderStyle.DEFAULT_FONT_SIZE,
            lineHeightMultiplier = prefs[KEY_LINE_HEIGHT] ?: ReaderStyle.DEFAULT_LINE_HEIGHT,
            serifEnabled = prefs[KEY_SERIF] ?: false,
            fontId = prefs[KEY_FONT_ID] ?: EditorFontCatalog.SYSTEM_FONT_ID,
            fontColorArgb = prefs[KEY_FONT_COLOR] ?: ReaderStyle.COLOR_FOLLOW_THEME,
        )
    }

    suspend fun stepFontSize(delta: Int) {
        context.readerDataStore.edit { prefs ->
            val current = prefs[KEY_FONT_SIZE] ?: ReaderStyle.DEFAULT_FONT_SIZE
            prefs[KEY_FONT_SIZE] = (current + delta).coerceIn(ReaderStyle.MIN_FONT_SIZE, ReaderStyle.MAX_FONT_SIZE)
        }
    }

    suspend fun stepLineHeight(delta: Float) {
        context.readerDataStore.edit { prefs ->
            val current = prefs[KEY_LINE_HEIGHT] ?: ReaderStyle.DEFAULT_LINE_HEIGHT
            val next = (current + delta).coerceIn(ReaderStyle.MIN_LINE_HEIGHT, ReaderStyle.MAX_LINE_HEIGHT)
            prefs[KEY_LINE_HEIGHT] = (Math.round(next * 10f) / 10f)
        }
    }

    suspend fun setSerifEnabled(enabled: Boolean) {
        context.readerDataStore.edit { prefs -> prefs[KEY_SERIF] = enabled }
    }

    /** 记录正文全局字体；文件丢失时由显示层回落默认字体。 */
    suspend fun setFontId(fontId: String) {
        context.readerDataStore.edit { prefs -> prefs[KEY_FONT_ID] = fontId }
    }

    /** 直接指定正文字号，供设置页的全局字号使用，与阅读页字号步进共用同一份偏好。 */
    suspend fun setFontSize(sp: Int) {
        context.readerDataStore.edit { prefs ->
            prefs[KEY_FONT_SIZE] = sp.coerceIn(ReaderStyle.MIN_FONT_SIZE, ReaderStyle.MAX_FONT_SIZE)
        }
    }

    /** 记录正文颜色；传 [ReaderStyle.COLOR_FOLLOW_THEME] 恢复跟随主题。 */
    suspend fun setFontColor(argb: Int) {
        context.readerDataStore.edit { prefs -> prefs[KEY_FONT_COLOR] = argb }
    }
}
