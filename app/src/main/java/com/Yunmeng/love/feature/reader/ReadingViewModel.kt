package com.Yunmeng.love.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.dao.ReadProgressDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.core.database.entity.ReadProgressEntity
import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.editor.EditorStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import com.Yunmeng.love.core.database.dao.readChapterContent

class ReadingViewModel(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val progressDao: ReadProgressDao,
    private val preferences: EditorPreferences,
    private val novelId: Long,
    private val startChapterId: Long? = null,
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

    /** 阅读正文排版直接取写作台章节编辑器的排版偏好，不再维护阅读页自己的一套设置。 */
    val style: StateFlow<EditorStyle> = preferences.style
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = EditorStyle(),
        )

    private val _currentChapterId = MutableStateFlow<Long?>(null)

    val currentChapterId: StateFlow<Long?> = _currentChapterId.asStateFlow()

    private val _restoreParagraphIndex = MutableStateFlow(0)

    /** 打开章节时要落到的段落位置，恢复进度后由界面消费。 */
    val restoreParagraphIndex: StateFlow<Int> = _restoreParagraphIndex.asStateFlow()

    val currentChapter: StateFlow<ChapterEntity?> =
        combine(chapters, _currentChapterId) { list, id ->
            list.firstOrNull { it.id == id } ?: list.firstOrNull()
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = null,
        )

    /**
     * 当前章节正文，与章节 id 绑定返回。
     *
     * 带上 id 是为了让界面判断「这段正文属于哪一章」：换章时正文还没读回来之前，
     * 界面先保持上一章的画面，等新章文本就绪再整体替换，中间不会出现空白帧。
     */
    val currentChapterText: StateFlow<Pair<Long?, String>> =
        currentChapter
            .map { chapter ->
                if (chapter == null) {
                    null to ""
                } else {
                    chapter.id to chapterDao.readChapterContent(chapter.id)
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = null to "",
            )

    private var lastSavedParagraphIndex: Int = -1

    init {
        val requested = startChapterId?.takeIf { it > 0L }
        if (requested != null) {
            // 从章节列表指定章节进入阅读：直接打开该章开头，不沿用其它章节的历史进度
            _currentChapterId.value = requested
            _restoreParagraphIndex.value = 0
            lastSavedParagraphIndex = -1
        } else {
            viewModelScope.launch { restoreProgress() }
        }
    }

    private suspend fun restoreProgress() {
        val saved = progressDao.find(novelId)
        val savedChapter = saved?.chapterId?.let { chapterDao.findMeta(it) }
        val target = savedChapter ?: chapterDao.firstChapterMetaOf(novelId)
        if (target == null) {
            _currentChapterId.value = null
            _restoreParagraphIndex.value = 0
            return
        }
        val paragraphIndex = saved
            ?.takeIf { savedChapter != null }
            ?.paragraphIndex
            ?.coerceAtLeast(0)
            ?: 0
        lastSavedParagraphIndex = paragraphIndex
        _restoreParagraphIndex.value = paragraphIndex
        _currentChapterId.value = target.id
    }

    fun openChapter(chapterId: Long) {
        if (_currentChapterId.value == chapterId) return
        _currentChapterId.value = chapterId
        _restoreParagraphIndex.value = 0
        lastSavedParagraphIndex = -1
    }

    fun openChapterAt(chapterId: Long, paragraphIndex: Int) {
        _currentChapterId.value = chapterId
        _restoreParagraphIndex.value = paragraphIndex.coerceAtLeast(0)
        lastSavedParagraphIndex = -1
    }

    fun previousChapter() {
        stepChapter(offset = -1)
    }

    fun nextChapter() {
        stepChapter(offset = 1)
    }

    private fun stepChapter(offset: Int) {
        val list = chapters.value
        if (list.isEmpty()) return
        val currentIndex = list.indexOfFirst { it.id == (_currentChapterId.value ?: return) }
        val targetIndex = if (currentIndex < 0) 0 else currentIndex + offset
        if (targetIndex !in list.indices) return
        _currentChapterId.value = list[targetIndex].id
        _restoreParagraphIndex.value = 0
        lastSavedParagraphIndex = -1
    }

    fun saveProgress(paragraphIndex: Int) {
        val chapterId = currentChapter.value?.id ?: return
        val safeIndex = paragraphIndex.coerceAtLeast(0)
        if (safeIndex == lastSavedParagraphIndex) return
        lastSavedParagraphIndex = safeIndex
        viewModelScope.launch { persistProgress(chapterId, safeIndex) }
    }

    /** 退出阅读页前强制落一次进度，避免防抖窗口内丢失位置。 */
    fun saveProgressNow(paragraphIndex: Int) {
        val chapterId = currentChapter.value?.id ?: return
        lastSavedParagraphIndex = paragraphIndex.coerceAtLeast(0)
        viewModelScope.launch { persistProgress(chapterId, lastSavedParagraphIndex) }
    }

    private suspend fun persistProgress(chapterId: Long, paragraphIndex: Int) {
        progressDao.upsert(
            ReadProgressEntity(
                novelId = novelId,
                chapterId = chapterId,
                paragraphIndex = paragraphIndex,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }
}
