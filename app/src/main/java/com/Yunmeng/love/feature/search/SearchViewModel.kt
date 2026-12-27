package com.Yunmeng.love.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.Yunmeng.love.core.database.dao.chapterContentHead

/** 搜索片段只从章节开头取这么多字符，避免为了展示片段把整章读出来。 */
private const val SEARCH_SNIPPET_CHARS = 2_000

data class SearchHit(
    val novelId: Long,
    val novelTitle: String,
    val chapterId: Long,
    val chapterTitle: String,
    val snippet: String,
)

class SearchViewModel(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
) : ViewModel() {

    private val _query = MutableStateFlow("")

    val query: StateFlow<String> = _query.asStateFlow()

    private val _hits = MutableStateFlow<List<SearchHit>>(emptyList())

    val hits: StateFlow<List<SearchHit>> = _hits.asStateFlow()

    private val _searching = MutableStateFlow(false)

    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private var searchJob: Job? = null

    fun updateQuery(text: String) {
        _query.value = text
        searchJob?.cancel()
        val keyword = text.trim()
        if (keyword.isEmpty()) {
            _hits.value = emptyList()
            _searching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(250L)
            _searching.value = true
            val titleById = novelDao.observeAll().first().associate { it.id to it.title }
            val found = chapterDao.search(keyword, SEARCH_LIMIT)
            _hits.value = found.map { chapter ->
                SearchHit(
                    novelId = chapter.novelId,
                    novelTitle = titleById[chapter.novelId].orEmpty(),
                    chapterId = chapter.id,
                    chapterTitle = chapter.title,
                    snippet = buildSnippet(chapterDao.chapterContentHead(chapter.id, SEARCH_SNIPPET_CHARS), keyword),
                )
            }
            _searching.value = false
        }
    }

    private fun buildSnippet(content: String, keyword: String): String {
        if (content.isBlank()) return ""
        val flat = content.replace('\n', ' ')
        val index = flat.indexOf(keyword, ignoreCase = true)
        if (index < 0) return flat.take(SNIPPET_LENGTH)
        val start = (index - SNIPPET_CONTEXT).coerceAtLeast(0)
        val end = (index + keyword.length + SNIPPET_CONTEXT).coerceAtMost(flat.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < flat.length) "…" else ""
        return prefix + flat.substring(start, end) + suffix
    }

    private companion object {
        const val SEARCH_LIMIT = 200
        const val SNIPPET_LENGTH = 60
        const val SNIPPET_CONTEXT = 24
    }
}
