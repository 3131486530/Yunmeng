package com.Yunmeng.love.feature.bookshelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.entity.NovelEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BookshelfViewModel(
    private val novelDao: NovelDao,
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

    fun togglePinned(novel: NovelEntity) {
        viewModelScope.launch {
            novelDao.setPinned(
                id = novel.id,
                pinned = !novel.isPinned,
                now = System.currentTimeMillis(),
            )
        }
    }

    fun deleteNovel(novel: NovelEntity) {
        viewModelScope.launch {
            novelDao.deleteById(novel.id)
        }
    }
}