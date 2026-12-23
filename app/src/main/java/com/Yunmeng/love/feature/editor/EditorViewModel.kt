package com.Yunmeng.love.feature.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.text.TextMetrics
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class SaveState {
    Idle,
    Pending,
    Saving,
    Saved,
}

/**
 * 单章编辑器状态：内存草稿 + 防抖落库，落库后回写章节字数与作品统计。
 * 同时维护内存级撤销/重做历史，历史只覆盖本次编辑会话，不落库。
 */
class EditorViewModel(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val novelId: Long,
    private val chapterId: Long,
) : ViewModel() {

    private val _chapter = MutableStateFlow<ChapterEntity?>(null)
    val chapter: StateFlow<ChapterEntity?> = _chapter

    private val _draft = MutableStateFlow("")
    val draft: StateFlow<String> = _draft

    private val _saveState = MutableStateFlow(SaveState.Idle)
    val saveState: StateFlow<SaveState> = _saveState

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo

    private var savedSnapshot: String = ""
    private var saveJob: Job? = null

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private var lastHistoryAt: Long = 0L
    private val writeMutex = Mutex()

    init {
        viewModelScope.launch {
            val loaded = chapterDao.findById(chapterId)
            if (loaded != null) {
                _chapter.value = loaded
                _draft.value = loaded.content
                savedSnapshot = loaded.content
                _saveState.value = SaveState.Saved
            } else {
                _saveState.value = SaveState.Idle
            }
        }
    }

    fun onDraftChange(text: String) {
        if (text != _draft.value) {
            pushHistory(_draft.value)
        }
        applyDraft(text)
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        if (_draft.value != previous) {
            redoStack.addLast(_draft.value)
        }
        lastHistoryAt = 0L
        applyDraft(previous)
        syncHistoryFlags()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        if (_draft.value != next) {
            undoStack.addLast(_draft.value)
        }
        lastHistoryAt = 0L
        applyDraft(next)
        syncHistoryFlags()
    }

    fun renameChapter(rawTitle: String) {
        val title = rawTitle.trim()
        val current = _chapter.value ?: return
        if (title.isEmpty() || title == current.title) return
        _chapter.value = current.copy(
            title = title,
            updatedAt = System.currentTimeMillis(),
        )
        viewModelScope.launch {
            writeMutex.withLock {
                val latest = _chapter.value ?: return@withLock
                chapterDao.update(latest)
            }
        }
    }

    fun saveNow() {
        saveJob?.cancel()
        val snapshot = _draft.value
        if (snapshot == savedSnapshot) return
        viewModelScope.launch { persist(snapshot) }
    }

    private fun pushHistory(previous: String) {
        val now = System.currentTimeMillis()
        if (now - lastHistoryAt < HISTORY_MERGE_MS && undoStack.isNotEmpty()) {
            lastHistoryAt = now
            return
        }
        lastHistoryAt = now
        undoStack.addLast(previous)
        while (undoStack.size > HISTORY_LIMIT) {
            undoStack.removeFirst()
        }
        redoStack.clear()
        syncHistoryFlags()
    }

    private fun syncHistoryFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    private fun applyDraft(text: String) {
        _draft.value = text
        if (text == savedSnapshot) {
            saveJob?.cancel()
            _saveState.value = SaveState.Saved
            return
        }
        _saveState.value = SaveState.Pending
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(AUTO_SAVE_DELAY_MS)
            persist(text)
        }
    }

    private suspend fun persist(text: String) {
        writeMutex.withLock {
            val current = _chapter.value ?: return
            if (text == savedSnapshot) {
                _saveState.value = SaveState.Saved
                return
            }
            _saveState.value = SaveState.Saving
            val now = System.currentTimeMillis()
            val updated = current.copy(
                content = text,
                wordCount = TextMetrics.countWords(text),
                updatedAt = now,
            )
            chapterDao.update(updated)
            _chapter.value = updated
            savedSnapshot = text
            refreshNovelStats(now)
            _saveState.value = SaveState.Saved
        }
    }

    private suspend fun refreshNovelStats(now: Long) {
        val novel = novelDao.findById(novelId) ?: return
        val chapterCount = chapterDao.countOf(novelId)
        val wordCount = chapterDao.totalWordCount(novelId)
        if (novel.chapterCount == chapterCount && novel.wordCount == wordCount) return
        novelDao.update(
            novel.copy(
                chapterCount = chapterCount,
                wordCount = wordCount,
                updatedAt = now,
            ),
        )
    }

    companion object {
        private const val AUTO_SAVE_DELAY_MS = 700L
        private const val HISTORY_MERGE_MS = 600L
        private const val HISTORY_LIMIT = 100
    }
}
