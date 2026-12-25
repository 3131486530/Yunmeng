package com.Yunmeng.love.core.editor

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 段落整理设置：断行标点与段落排版规则。 */
data class ParagraphFormatSettings(
    val breakMarks: List<Char> = ParagraphFormatter.DEFAULT_BREAK_MARKS,
    val indent: Boolean = false,
    val blankLine: Boolean = false,
) {
    companion object {
        /** 设置面板里可勾选的内置标点，顺序固定，保证回写后展示稳定。 */
        val BUILTIN_OPTIONS: List<Char> = ParagraphFormatter.DEFAULT_BREAK_MARKS
    }
}

private val Context.paragraphFormatDataStore by preferencesDataStore(name = "paragraph_format_preferences")

private val KEY_BREAK_MARKS = stringPreferencesKey("paragraph_break_marks")
private val KEY_INDENT = booleanPreferencesKey("paragraph_indent")
private val KEY_BLANK_LINE = booleanPreferencesKey("paragraph_blank_line_v2")

/** 段落整理设置的持久化，规则在界面与应用之间共享。 */
class ParagraphFormatPreferences(private val context: Context) {

    val settings: Flow<ParagraphFormatSettings> = context.paragraphFormatDataStore.data.map { prefs ->
        val rawMarks = prefs[KEY_BREAK_MARKS]
        val marks = if (rawMarks.isNullOrEmpty()) {
            ParagraphFormatter.DEFAULT_BREAK_MARKS
        } else {
            rawMarks.toList()
        }
        ParagraphFormatSettings(
            breakMarks = marks,
            indent = prefs[KEY_INDENT] ?: false,
            blankLine = prefs[KEY_BLANK_LINE] ?: false,
        )
    }

    /** 切换某个断行标点；至少保留一个标点，避免整篇不参与断句。 */
    suspend fun toggleBreakMark(mark: Char) {
        context.paragraphFormatDataStore.edit { prefs ->
            val raw = prefs[KEY_BREAK_MARKS].orEmpty().toList()
            val current = if (raw.isEmpty()) ParagraphFormatter.DEFAULT_BREAK_MARKS else raw
            val next = if (current.contains(mark)) {
                val filtered = current.filter { it != mark }
                if (filtered.isEmpty()) current else filtered
            } else {
                current + mark
            }
            prefs[KEY_BREAK_MARKS] = orderMarks(next)
        }
    }

    /** 把一段自定义输入逐个字符并入断行标点。 */
    suspend fun addCustomMarks(text: String) {
        if (text.isBlank()) return
        context.paragraphFormatDataStore.edit { prefs ->
            val raw = prefs[KEY_BREAK_MARKS].orEmpty().toList()
            val current = if (raw.isEmpty()) ParagraphFormatter.DEFAULT_BREAK_MARKS else raw
            val merged = LinkedHashSet(current)
            text.forEach { char -> if (!char.isWhitespace()) merged += char }
            prefs[KEY_BREAK_MARKS] = orderMarks(merged.toList())
        }
    }

    suspend fun setIndent(enabled: Boolean) {
        context.paragraphFormatDataStore.edit { prefs -> prefs[KEY_INDENT] = enabled }
    }

    suspend fun setBlankLine(enabled: Boolean) {
        context.paragraphFormatDataStore.edit { prefs -> prefs[KEY_BLANK_LINE] = enabled }
    }

    /** 内置标点按固定顺序在前，自定义标点按添加顺序在后。 */
    private fun orderMarks(marks: List<Char>): String {
        val builtin = ParagraphFormatSettings.BUILTIN_OPTIONS.filter { marks.contains(it) }
        val custom = marks.filter { !ParagraphFormatSettings.BUILTIN_OPTIONS.contains(it) }
        return (builtin + custom).joinToString("")
    }
}
