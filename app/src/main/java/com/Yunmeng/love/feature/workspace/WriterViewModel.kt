package com.Yunmeng.love.feature.workspace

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
 * 写作台：作品下的章节列表维护（新增、删除、统计回写）。
 */
class WriterViewModel(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val novelId: Long,
) : ViewModel() {

    val novel: StateFlow<NovelEntity?> = novelDao.observeById(novelId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = null,
        )

    val chapters: StateFlow<List<ChapterEntity>> = chapterDao.observeByNovel(novelId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    fun addChapter(title: String, onCreated: (Long) -> Unit = {}) {
        val trimmed = title.trim()
        val finalTitle = trimmed.ifEmpty { "第" + (chapters.value.size + 1) + "章" }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val position = chapterDao.maxPosition(novelId) + 1
            val createdId = chapterDao.upsert(
                ChapterEntity(
                    novelId = novelId,
                    title = finalTitle,
                    content = "",
                    position = position,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            refreshStats(now)
            onCreated(createdId)
        }
    }

    fun deleteChapter(chapterId: Long) {
        viewModelScope.launch {
            val target = chapterDao.findById(chapterId) ?: return@launch
            chapterDao.deleteById(chapterId)
            chapterDao.shiftPositionsAfter(novelId, target.position)
            refreshStats(System.currentTimeMillis())
        }
    }

    private suspend fun refreshStats(now: Long) {
        val novel = novelDao.findById(novelId) ?: return
        novelDao.update(
            novel.copy(
                chapterCount = chapterDao.countOf(novelId),
                wordCount = chapterDao.totalWordCount(novelId),
                updatedAt = now,
            ),
        )
    }
}