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
     * 相邻章正文预取。
     *
     * 换章时界面真正要等的只有两件事：把这一章正文从数据库读出来、按整章建排版。
     * 后者省不掉，前者可以提前做——当前章读完后就在后台按顺序读下一章，翻页时正文已经在手里。
     * 只留最近几章、超长章节不缓存，避免整本书的正文常驻内存。
     */
    private val prefetchedText = object : LinkedHashMap<Long, String>(4, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<Long, String>,
        ): Boolean = size > PREFETCHED_CHAPTER_LIMIT
    }

    private val prefetching = HashSet<Long>()

    private fun prefetchedTextOf(chapterId: Long): String? = synchronized(prefetchedText) {
        prefetchedText[chapterId]
    }

    private fun rememberPrefetchedText(chapterId: Long, text: String) {
        if (text.length > MAX_PREFETCHED_CHARS) return
        synchronized(prefetchedText) { prefetchedText[chapterId] = text }
    }

    private fun prefetchNextOf(chapterId: Long) {
        val list = chapters.value
        if (list.isEmpty()) return
        val index = list.indexOfFirst { it.id == chapterId }
        if (index < 0) return
        // 阅读是顺着往下走的，只预取下一章；回翻上一章命中缓存的概率本来就不高。
        prefetchChapterText(list.getOrNull(index + 1)?.id)
    }

    private fun prefetchChapterText(chapterId: Long?) {
        if (chapterId == null || prefetchedTextOf(chapterId) != null) return
        val started = synchronized(prefetching) { prefetching.add(chapterId) }
        if (!started) return
        viewModelScope.launch {
            try {
                rememberPrefetchedText(chapterId, chapterDao.readChapterContent(chapterId))
            } finally {
                synchronized(prefetching) { prefetching.remove(chapterId) }
            }
        }
    }

    /** 供界面预排下一章：取这一章正文（命中预取直接给，否则读库并记住）。 */
    suspend fun chapterTextFor(chapterId: Long): String {
        prefetchedTextOf(chapterId)?.let { return it }
        val text = chapterDao.readChapterContent(chapterId)
        rememberPrefetchedText(chapterId, text)
        // 读到这一章了，顺手把它后面那一章也备上，连续阅读不必停在这一步。
        prefetchNextOf(chapterId)
        return text
    }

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
                    // 预取命中就不必再读库：连续阅读翻到下一章时，读库这一段等待已经没有了。
                    val cached = prefetchedTextOf(chapter.id)
                    val text = cached ?: chapterDao.readChapterContent(chapter.id).also { loaded ->
                        rememberPrefetchedText(chapter.id, loaded)
                    }
                    // 当前章正文就绪后顺手把下一章读到内存里，供下一次翻页直接用。
                    prefetchNextOf(chapter.id)
                    chapter.id to text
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

    private companion object {
        /** 预取正文只留最近几章。 */
        const val PREFETCHED_CHAPTER_LIMIT = 3

        /** 单章超过这个字符数就不预取：超长章节本身就需要时间，占着内存没有意义。 */
        const val MAX_PREFETCHED_CHARS = 200_000
    }
}
