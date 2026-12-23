package com.Yunmeng.love.core.editor

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 写作台编辑正文的排版偏好，与阅读页各自独立。 */
data class EditorStyle(
    val fontSizeSp: Int = DEFAULT_FONT_SIZE,
    val lineHeightMultiplier: Float = DEFAULT_LINE_HEIGHT,
) {
    companion object {
        const val DEFAULT_FONT_SIZE = 18
        const val MIN_FONT_SIZE = 14
        const val MAX_FONT_SIZE = 28
        const val DEFAULT_LINE_HEIGHT = 1.8f
        const val MIN_LINE_HEIGHT = 1.4f
        const val MAX_LINE_HEIGHT = 2.4f
        const val LINE_HEIGHT_STEP = 0.2f
    }
}

private val Context.editorDataStore by preferencesDataStore(name = "editor_preferences")

private val KEY_FONT_SIZE = intPreferencesKey("editor_font_size_sp")
private val KEY_LINE_HEIGHT = floatPreferencesKey("editor_line_height")

class EditorPreferences(private val context: Context) {

    val style: Flow<EditorStyle> = context.editorDataStore.data.map { prefs ->
        EditorStyle(
            fontSizeSp = (prefs[KEY_FONT_SIZE] ?: EditorStyle.DEFAULT_FONT_SIZE)
                .coerceIn(EditorStyle.MIN_FONT_SIZE, EditorStyle.MAX_FONT_SIZE),
            lineHeightMultiplier = (prefs[KEY_LINE_HEIGHT] ?: EditorStyle.DEFAULT_LINE_HEIGHT)
                .coerceIn(EditorStyle.MIN_LINE_HEIGHT, EditorStyle.MAX_LINE_HEIGHT),
        )
    }

    suspend fun stepFontSize(delta: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_FONT_SIZE] ?: EditorStyle.DEFAULT_FONT_SIZE
            prefs[KEY_FONT_SIZE] = (current + delta)
                .coerceIn(EditorStyle.MIN_FONT_SIZE, EditorStyle.MAX_FONT_SIZE)
        }
    }

    suspend fun stepLineHeight(delta: Float) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_LINE_HEIGHT] ?: EditorStyle.DEFAULT_LINE_HEIGHT
            val next = current + delta
            val rounded = kotlin.math.round(next * 10f) / 10f
            prefs[KEY_LINE_HEIGHT] = rounded
                .coerceIn(EditorStyle.MIN_LINE_HEIGHT, EditorStyle.MAX_LINE_HEIGHT)
        }
    }

    suspend fun reset() {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_FONT_SIZE] = EditorStyle.DEFAULT_FONT_SIZE
            prefs[KEY_LINE_HEIGHT] = EditorStyle.DEFAULT_LINE_HEIGHT
        }
    }
}
