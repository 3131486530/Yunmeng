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

    /** 新建章节默认标题：第 N 章 + 一个全角空格占位。 */
    private fun nextChapterTitle(): String {
        val pattern = Regex("第\\s*(\\d+)\\s*章")
        val maxIndex = chapters.value
            .mapNotNull { chapter ->
                pattern.find(chapter.title)?.groupValues?.getOrNull(1)?.toIntOrNull()
            }
            .maxOrNull()
        val next = (maxIndex ?: 0) + 1
        return "第" + next + "章\u3000"
    }

    fun addChapter(title: String, onCreated: (Long) -> Unit = {}) {
        val trimmed = title.trim()
        val finalTitle = trimmed.ifEmpty { nextChapterTitle() }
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

    /** 把章节移入回收站。位置改写为作品内的最小值减一，腾出在架唯一位置且不影响排序。 */
    fun deleteChapter(chapterId: Long) {
        viewModelScope.launch {
            val target = chapterDao.findByIdIncludingDeleted(chapterId) ?: return@launch
            if (target.deletedAt != 0L) return@launch
            val now = System.currentTimeMillis()
            val recycledPosition = chapterDao.minPosition(novelId) - 1
            if (chapterDao.markDeleted(chapterId, recycledPosition, now) > 0) {
                refreshStats(now)
            }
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