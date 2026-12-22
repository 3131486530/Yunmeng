package com.Yunmeng.love.feature.bookshelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 书架视图模型。
 *
 * 除作品的增删改外，承担本地文本导入：导入的作品按整篇正文建一个章节，
 * 字数与章节数同步写入作品记录，保证书架卡片与统计页一致。
 */
class BookshelfViewModel(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
) : ViewModel() {

    val novels: StateFlow<List<NovelEntity>> = novelDao.observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    fun createNovel(title: String, author: String = "") {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            novelDao.upsert(
                NovelEntity(
                    title = trimmedTitle,
                    author = author.trim(),
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
    }

    /**
     * 从本地文本导入作品。
     *
     * 文件名去掉扩展名作为作品名，整篇正文作为唯一章节「正文」写入，
     * 空内容直接忽略，避免产生零字作品。
     */
    fun importNovel(fileName: String, content: String) {
        val text = content.trim()
        if (text.isEmpty()) return
        val title = fileName.substringBeforeLast('.').trim().ifEmpty { "未命名作品" }
        val now = System.currentTimeMillis()
        val wordCount = text.length
        viewModelScope.launch {
            val novelId = novelDao.upsert(
                NovelEntity(
                    title = title,
                    wordCount = wordCount,
                    chapterCount = 1,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            chapterDao.upsert(
                ChapterEntity(
                    novelId = novelId,
                    title = "正文",
                    content = text,
                    position = 0,
                    wordCount = wordCount,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
    }

    fun togglePinned(novel: NovelEntity) {
        viewModelScope.launch {
            novelDao.setPinned(id = novel.id, pinned = !novel.isPinned, now = System.currentTimeMillis())
        }
    }

    /** 把作品移入回收站：与旧版一致，删除先入回收站，由用户在回收站里彻底删除。 */
    fun deleteNovel(novel: NovelEntity) {
        viewModelScope.launch {
            novelDao.moveToRecycleBin(id = novel.id, now = System.currentTimeMillis())
        }
    }

    /** 批量把选中作品移入回收站。 */
    fun deleteNovels(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            novelDao.moveToRecycleBinBatch(ids = ids.toList(), now = System.currentTimeMillis())
        }
    }
}