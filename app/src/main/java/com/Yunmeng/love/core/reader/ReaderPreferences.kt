package com.Yunmeng.love.core.reader

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 阅读排版偏好，持久化在 DataStore。 */
data class ReaderStyle(
    val fontSizeSp: Int = DEFAULT_FONT_SIZE,
    val lineHeightMultiplier: Float = DEFAULT_LINE_HEIGHT,
    val serifEnabled: Boolean = false,
    val theme: ReaderTheme = ReaderTheme.Paper,
) {
    companion object {
        const val DEFAULT_FONT_SIZE = 18
        const val DEFAULT_LINE_HEIGHT = 1.8f
        const val MIN_FONT_SIZE = 12
        const val MAX_FONT_SIZE = 32
        const val MIN_LINE_HEIGHT = 1.2f
        const val MAX_LINE_HEIGHT = 2.6f
        const val LINE_HEIGHT_STEP = 0.2f
    }
}

enum class ReaderTheme { Paper, Sepia, Night }

private val Context.readerDataStore by preferencesDataStore(name = "reader_preferences")

private val KEY_FONT_SIZE = intPreferencesKey("font_size_sp")
private val KEY_LINE_HEIGHT = floatPreferencesKey("line_height_multiplier")
private val KEY_SERIF = booleanPreferencesKey("serif_enabled")
private val KEY_THEME = stringPreferencesKey("reader_theme")

class ReaderPreferences(private val context: Context) {

    val style: Flow<ReaderStyle> = context.readerDataStore.data.map { prefs ->
        ReaderStyle(
            fontSizeSp = prefs[KEY_FONT_SIZE] ?: ReaderStyle.DEFAULT_FONT_SIZE,
            lineHeightMultiplier = prefs[KEY_LINE_HEIGHT] ?: ReaderStyle.DEFAULT_LINE_HEIGHT,
            serifEnabled = prefs[KEY_SERIF] ?: false,
            theme = ReaderTheme.entries.firstOrNull { it.name == prefs[KEY_THEME] } ?: ReaderTheme.Paper,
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

    suspend fun setTheme(theme: ReaderTheme) {
        context.readerDataStore.edit { prefs -> prefs[KEY_THEME] = theme.name }
    }
}
