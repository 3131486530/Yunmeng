package com.Yunmeng.love.feature.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.core.text.ChapterTitleRule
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

    /** 新建章节默认标题：第 N 章 + 一个英文空格占位，创作台与编辑器共用同一份规则。 */
    private fun nextChapterTitle(): String = ChapterTitleRule.nextTitle(chapters.value.map { it.title })

    /** 新建章节对话框打开时直接带出的默认标题，点确认就按规则续号。 */
    fun defaultChapterTitle(): String = nextChapterTitle()

    fun addChapter(title: String, onCreated: (Long) -> Unit = {}) {
        // 没填标题就按规则续号；填了就用原样输入，保留末尾的空格占位不被裁掉
        val finalTitle = if (title.isBlank()) nextChapterTitle() else title.trim('\n', '\r')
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