package com.Yunmeng.love.core.editor

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 章节上次退出时的光标与滚动位置。 */
data class EditorReadingPosition(
    val cursor: Int = 0,
    val scroll: Int = 0,
)

private val Context.editorCursorDataStore by preferencesDataStore(name = "editor_cursor_positions")

/**
 * 按章节记录光标与滚动位置，重新进入章节时直接回到上次停下的地方。
 * 只记录位置，不参与正文存储，异常数据一律回落到开头。
 */
class EditorCursorStore(private val context: Context) {

    fun positionOf(chapterId: Long): Flow<EditorReadingPosition> =
        context.editorCursorDataStore.data.map { prefs ->
            EditorReadingPosition(
                cursor = (prefs[intPreferencesKey(cursorKey(chapterId))] ?: 0).coerceAtLeast(0),
                scroll = (prefs[intPreferencesKey(scrollKey(chapterId))] ?: 0).coerceAtLeast(0),
            )
        }

    suspend fun save(chapterId: Long, cursor: Int, scroll: Int) {
        context.editorCursorDataStore.edit { prefs ->
            prefs[intPreferencesKey(cursorKey(chapterId))] = cursor.coerceAtLeast(0)
            prefs[intPreferencesKey(scrollKey(chapterId))] = scroll.coerceAtLeast(0)
        }
    }

    private fun cursorKey(chapterId: Long): String = "cursor_$chapterId"

    private fun scrollKey(chapterId: Long): String = "scroll_$chapterId"
}
