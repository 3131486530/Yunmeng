package com.Yunmeng.love.core.editor

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.lastChapterDataStore by preferencesDataStore(name = "editor_last_chapters")

/**
 * 每部作品最后编辑的那一章。
 *
 * 书架点开一部作品时，直接落到上次停笔的章节，不必每次都从第一章翻起。
 * 只记 `novelId -> chapterId` 一个映射，章节正文、光标位置各有自己的仓库，这里不重复存。
 *
 * 记录会在进入章节编辑器时写入；读的时候若那一章已经不在了（被删进回收站、云同步被覆盖），
 * 调用方回退到首章，不会卡在一个打不开的 id 上。
 */
class EditorLastChapterStore(private val context: Context) {

    /** 上次编辑的章节 id；没有记录或记录无效时返回 null。 */
    suspend fun read(novelId: Long): Long? {
        if (novelId <= 0L) return null
        val stored = context.lastChapterDataStore.data.first()[key(novelId)] ?: 0L
        return stored.takeIf { it > 0L }
    }

    /** 进章节编辑器时记一笔，后写覆盖先写。 */
    suspend fun save(novelId: Long, chapterId: Long) {
        if (novelId <= 0L || chapterId <= 0L) return
        context.lastChapterDataStore.edit { prefs -> prefs[key(novelId)] = chapterId }
    }

    /** 那一章已经删掉时把记录清掉，下次直接走首章。 */
    suspend fun clear(novelId: Long) {
        if (novelId <= 0L) return
        context.lastChapterDataStore.edit { prefs -> prefs.remove(key(novelId)) }
    }

    private fun key(novelId: Long) = longPreferencesKey("last_chapter_$novelId")
}