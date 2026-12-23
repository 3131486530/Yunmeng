package com.Yunmeng.love.core.editor

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 写作台编辑正文的排版偏好，与阅读页各自独立。
 * 缩进、空行、段间距都在显示层生效，不写入正文内容。
 */
data class EditorStyle(
    val fontSizeSp: Int = DEFAULT_FONT_SIZE,
    val lineHeightMultiplier: Float = DEFAULT_LINE_HEIGHT,
    val firstLineIndentChars: Int = DEFAULT_INDENT_CHARS,
    val paragraphGapEnabled: Boolean = DEFAULT_PARAGRAPH_GAP_ENABLED,
    val paragraphGapSp: Int = DEFAULT_PARAGRAPH_GAP_SP,
    val focusModeEnabled: Boolean = DEFAULT_FOCUS_MODE_ENABLED,
) {
    /** 段间距换算成段落行高，供显示层使用。 */
    val paragraphGapLineHeight: Float get() = paragraphGapSp.toFloat()

    companion object {
        const val DEFAULT_FONT_SIZE = 18
        const val MIN_FONT_SIZE = 14
        const val MAX_FONT_SIZE = 28
        const val DEFAULT_LINE_HEIGHT = 1.8f
        const val MIN_LINE_HEIGHT = 1.4f
        const val MAX_LINE_HEIGHT = 2.4f
        const val LINE_HEIGHT_STEP = 0.2f

        const val DEFAULT_INDENT_CHARS = 0
        const val MIN_INDENT_CHARS = 0
        const val MAX_INDENT_CHARS = 4

        const val DEFAULT_FOCUS_MODE_ENABLED = false

        const val DEFAULT_PARAGRAPH_GAP_ENABLED = false
        const val DEFAULT_PARAGRAPH_GAP_SP = 12
        const val MIN_PARAGRAPH_GAP_SP = 4
        const val MAX_PARAGRAPH_GAP_SP = 40
        const val PARAGRAPH_GAP_STEP = 2
    }
}

private val Context.editorDataStore by preferencesDataStore(name = "editor_preferences")

private val KEY_FONT_SIZE = intPreferencesKey("editor_font_size_sp")
private val KEY_LINE_HEIGHT = floatPreferencesKey("editor_line_height")
private val KEY_INDENT_CHARS = intPreferencesKey("editor_first_line_indent_chars")
private val KEY_PARAGRAPH_GAP_ENABLED = booleanPreferencesKey("editor_paragraph_gap_enabled")
private val KEY_PARAGRAPH_GAP_SP = intPreferencesKey("editor_paragraph_gap_sp")
private val KEY_FOCUS_MODE = booleanPreferencesKey("editor_focus_mode_enabled")

class EditorPreferences(private val context: Context) {

    val style: Flow<EditorStyle> = context.editorDataStore.data.map { prefs ->
        EditorStyle(
            fontSizeSp = (prefs[KEY_FONT_SIZE] ?: EditorStyle.DEFAULT_FONT_SIZE)
                .coerceIn(EditorStyle.MIN_FONT_SIZE, EditorStyle.MAX_FONT_SIZE),
            lineHeightMultiplier = (prefs[KEY_LINE_HEIGHT] ?: EditorStyle.DEFAULT_LINE_HEIGHT)
                .coerceIn(EditorStyle.MIN_LINE_HEIGHT, EditorStyle.MAX_LINE_HEIGHT),
            firstLineIndentChars = (prefs[KEY_INDENT_CHARS] ?: EditorStyle.DEFAULT_INDENT_CHARS)
                .coerceIn(EditorStyle.MIN_INDENT_CHARS, EditorStyle.MAX_INDENT_CHARS),
            paragraphGapEnabled = prefs[KEY_PARAGRAPH_GAP_ENABLED] ?: EditorStyle.DEFAULT_PARAGRAPH_GAP_ENABLED,
            paragraphGapSp = (prefs[KEY_PARAGRAPH_GAP_SP] ?: EditorStyle.DEFAULT_PARAGRAPH_GAP_SP)
                .coerceIn(EditorStyle.MIN_PARAGRAPH_GAP_SP, EditorStyle.MAX_PARAGRAPH_GAP_SP),
            focusModeEnabled = prefs[KEY_FOCUS_MODE] ?: EditorStyle.DEFAULT_FOCUS_MODE_ENABLED,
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

    suspend fun stepIndentChars(delta: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_INDENT_CHARS] ?: EditorStyle.DEFAULT_INDENT_CHARS
            prefs[KEY_INDENT_CHARS] = (current + delta)
                .coerceIn(EditorStyle.MIN_INDENT_CHARS, EditorStyle.MAX_INDENT_CHARS)
        }
    }

    suspend fun setParagraphGapEnabled(enabled: Boolean) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_PARAGRAPH_GAP_ENABLED] = enabled
        }
    }

    suspend fun stepParagraphGap(delta: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_PARAGRAPH_GAP_SP] ?: EditorStyle.DEFAULT_PARAGRAPH_GAP_SP
            prefs[KEY_PARAGRAPH_GAP_SP] = (current + delta)
                .coerceIn(EditorStyle.MIN_PARAGRAPH_GAP_SP, EditorStyle.MAX_PARAGRAPH_GAP_SP)
        }
    }

    suspend fun setFocusMode(enabled: Boolean) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_FOCUS_MODE] = enabled
        }
    }

    suspend fun reset() {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_FONT_SIZE] = EditorStyle.DEFAULT_FONT_SIZE
            prefs[KEY_LINE_HEIGHT] = EditorStyle.DEFAULT_LINE_HEIGHT
            prefs[KEY_INDENT_CHARS] = EditorStyle.DEFAULT_INDENT_CHARS
            prefs[KEY_PARAGRAPH_GAP_ENABLED] = EditorStyle.DEFAULT_PARAGRAPH_GAP_ENABLED
            prefs[KEY_PARAGRAPH_GAP_SP] = EditorStyle.DEFAULT_PARAGRAPH_GAP_SP
            prefs[KEY_FOCUS_MODE] = EditorStyle.DEFAULT_FOCUS_MODE_ENABLED
        }
    }
}
