package com.Yunmeng.love.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ReadingViewModel(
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

    private val _selectedChapterId = MutableStateFlow<Long?>(null)

    val selectedChapterId: StateFlow<Long?> = _selectedChapterId

    fun selectChapter(chapterId: Long?) {
        _selectedChapterId.value = chapterId
    }

    fun addChapter(title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val nextPosition = chapterDao.countOf(novelId)
            chapterDao.upsert(
                ChapterEntity(
                    novelId = novelId,
                    title = trimmed,
                    content = "",
                    position = nextPosition,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            novelDao.findById(novelId)?.let { current ->
                novelDao.update(
                    current.copy(
                        chapterCount = chapterDao.countOf(novelId),
                        updatedAt = now,
                    ),
                )
            }
        }
    }
}