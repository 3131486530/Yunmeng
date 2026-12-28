package com.Yunmeng.love.feature.editor

import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.dao.WritingStatDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.editor.EditorBracketRule
import com.Yunmeng.love.core.editor.EditorSymbol
import com.Yunmeng.love.core.editor.EditorSymbols
import com.Yunmeng.love.core.editor.FindMatch
import com.Yunmeng.love.core.editor.FindMatches
import com.Yunmeng.love.core.editor.FindReplaceEngine
import com.Yunmeng.love.core.editor.LineEditingEngine
import com.Yunmeng.love.core.editor.ParagraphFormatOutput
import com.Yunmeng.love.core.editor.ParagraphFormatSettings
import com.Yunmeng.love.core.editor.ParagraphFormatter
import com.Yunmeng.love.core.stats.WritingDay
import com.Yunmeng.love.core.text.ChapterTitleRule
import com.Yunmeng.love.core.text.TextMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.Yunmeng.love.core.database.dao.readChapterContent

enum class SaveState {
    Idle,
    Pending,
    Saving,
    Saved,
}

/** 段落整理的执行结果，用于给出准确的界面提示。 */
enum class ParagraphFormatOutcome {
    Applied,
    Empty,
    Unchanged,
}

/**
 * 写作台章节编辑器。
 *
 * 正文状态由 Compose 的 [TextFieldState] 持有，撤销重做直接使用其内置的 UndoState，
 * 不再在 ViewModel 里维护字符串历史栈，撤销粒度、合并策略与选区恢复都由框架按原生规则处理。
 */
class EditorViewModel(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val writingStatDao: WritingStatDao,
    private val novelId: Long,
    private val chapterId: Long,
) : ViewModel() {

    /** 正文编辑状态，界面直接把它交给 BasicTextField。 */
    val textState: TextFieldState = TextFieldState()

    /** 是否正处在一次正文编辑块里，用来挡住嵌套编辑。 */
    private var editing = false

    /**
     * 章节标题状态，独立于正文持有。
     *
     * 标题与正文各自一个 TextFieldState，撤销栈物理隔离：
     * 正文撤销永远不会回滚标题，标题撤销也不会打断正文写作。
     */
    val titleState: TextFieldState = TextFieldState()

    val titleCanUndo: StateFlow<Boolean> = snapshotFlow { titleState.undoState.canUndo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val titleCanRedo: StateFlow<Boolean> = snapshotFlow { titleState.undoState.canRedo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _chapter = MutableStateFlow<ChapterEntity?>(null)
    val chapter: StateFlow<ChapterEntity?> = _chapter.asStateFlow()

    private val _saveState = MutableStateFlow(SaveState.Idle)
    val saveState: StateFlow<SaveState> = _saveState.asStateFlow()

    private val _wordCount = MutableStateFlow(0)
    /**
     * 顶栏字数。
     *
     * 原来 UI 直接订阅整篇正文的 String，每敲一个字都要复制全文再逐字扫一遍算字数，
     * 而且订阅点在整屏最外层，改一个字就带着顶栏、正文、底栏、面板一起重组。
     * 这里改成只在输入停顿后算一次字数，UI 只依赖一个 Int。
     */
    val wordCount: StateFlow<Int> = _wordCount.asStateFlow()

    private var wordCountJob: Job? = null

    /** 查找命中刷新的去抖任务。 */
    private var matchJob: Job? = null

    /** 查找面板是否展开，未展开时正文变化完全不跑全文检索。 */
    private var findPanelVisible = false

    val canUndo: StateFlow<Boolean> = snapshotFlow { textState.undoState.canUndo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val canRedo: StateFlow<Boolean> = snapshotFlow { textState.undoState.canRedo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _findQuery = MutableStateFlow("")
    private val _caseSensitive = MutableStateFlow(false)
    private val _matches = MutableStateFlow(FindMatches.Empty)
    private val _activeMatchIndex = MutableStateFlow(-1)

    val findQuery: StateFlow<String> = _findQuery.asStateFlow()
    val caseSensitive: StateFlow<Boolean> = _caseSensitive.asStateFlow()
    val matches: StateFlow<FindMatches> = _matches.asStateFlow()
    val activeMatchIndex: StateFlow<Int> = _activeMatchIndex.asStateFlow()

    private var savedSnapshot: String = ""
    private var saveJob: Job? = null
    private var loaded = false
    private val writeMutex = Mutex()

    /** 上一轮已处理过的正文文本，用于判断换行是不是这次编辑新插入的。 */
    private var lastObservedText: String? = null

    private val _contentLoaded = MutableStateFlow(false)

    /**
     * 正文是否已经整章装完。
     *
     * 整章一次性装进 [textState]，装完即为 true，光标与滚动位置的恢复都以此为准。
     */
    val contentLoaded: StateFlow<Boolean> = _contentLoaded.asStateFlow()

    /**
     * 把章节正文一次性装进 [textState]。
     *
     * 不分批、不延时、不让帧：进页面即全文，整篇排版只走一次。
     */
    private fun loadChapterContent(content: String) {
        editText {
            replace(0, length, content)
            selection = TextRange(0)
        }
    }

    init {
        viewModelScope.launch {
            // 元信息与正文分开取：正文按块拼接，单章再大也不会撑爆游标窗口
            val chapter = chapterDao.findMeta(chapterId)
            if (chapter != null) {
                val content = chapterDao.readChapterContent(chapterId)
                _chapter.value = chapter
                _wordCount.value = chapter.wordCount
                savedSnapshot = content
                // 标题排版成本极低，先落标题，进页面时顶栏不会空着等正文
                titleState.edit {
                    replace(0, length, chapter.title)
                    selection = TextRange(chapter.title.length)
                }
                titleState.undoState.clearHistory()
                loadChapterContent(content)
                // 初始化写入不应进入撤销历史，否则第一次撤销会清空整章
                textState.undoState.clearHistory()
                // 装完之后把基准对齐到全文，
                // 否则第一次用户输入会拿 null 当上一次正文去判断换行是不是新插入的
                lastObservedText = content
                _saveState.value = SaveState.Saved
            } else {
                _saveState.value = SaveState.Idle
            }
            loaded = true
            _contentLoaded.value = true
            observeTextChanges()
            observeTitleChanges()
        }
    }

    /** 标题编辑只做防抖提交，与正文自动保存分离，两套状态互不触发。 */
    private fun observeTitleChanges() {
        viewModelScope.launch {
            snapshotFlow { titleState.text.toString() }
                .drop(1)
                .collectLatest {
                    delay(TITLE_SAVE_DELAY_MS)
                    commitTitle()
                }
        }
    }

    /**
     * 正文文本编辑的唯一入口。
     *
     * [TextFieldState] 不允许并发或嵌套编辑：显示变换、快照通知、输入法提交都可能在
     * 一次编辑块还没关闭时回调进来再改文本，抛出
     * "TextFieldState does not support concurrent or nested editing"。
     * 这里用 [editing] 标记挡住重入，命中时改投到主线程队列（Dispatchers.Main 会重新派发，
     * 不会像 Main.immediate 那样在当前编辑块里直接执行），等编辑块结束后再改。
     */
    private fun editText(block: TextFieldBuffer.() -> Unit) {
        if (editing) {
            viewModelScope.launch(Dispatchers.Main) { editText(block) }
            return
        }
        editing = true
        try {
            textState.edit(block)
        } finally {
            editing = false
        }
    }

    private fun observeTextChanges() {
        viewModelScope.launch {
            // 只盯正文文本本身。原来把光标位置一起包进 Pair，点击定位、方向键移动光标都会
            // 命中一次通知，进而跑一整套自动保存与查找刷新，长章节里光点一下都发涩；
            // 这里按文本内容去重，光标位置在处理时才读当前值。
            snapshotFlow { textState.text.toString() }
                .drop(1)
                .collect { text ->
                    // 快照通知可能在某次编辑块还没关的时候就送到，这时再去改文本就是嵌套编辑。
                    // Dispatchers.Main（非 immediate）会重新派发一次，把处理挪到当前编辑块之后。
                    withContext(Dispatchers.Main) { handleTextChanged(text) }
                }
        }
    }

    private fun handleTextChanged(text: String) {
        if (!loaded) return
        // 内容与上一轮相同说明只是光标或选区变了，不必重跑下游逻辑
        if (text == lastObservedText) return
        val caret = textState.selection.end
        val previous = lastObservedText
        lastObservedText = text
        // 成对符号回车跳出兜底：输入法不一定走 InputTransformation，
        // 这里直接在文本落地后校验一次，命中就把多出来的换行删掉
        if (repairBracketExit(previous, text, caret)) return
        scheduleAutoSave(text)
        scheduleWordCount(text)
        // 查找面板没展开时正文变化不需要任何全文检索；
        // 展开时也去抖，避免每敲一个字都重跑一遍 findAll。
        if (findPanelVisible) scheduleMatchRefresh()
    }

    /**
     * 成对符号回车跳出的兜底修复。
     *
     * 光标左边是这次编辑新插入的换行、光标右侧同一行内有闭符号、左侧有对应开符号时，
     * 说明用户想在括号里换行却只想跳到闭符号右侧：删掉换行、光标落到闭符号右边，
     * 光标与闭符号之间隔着正文也算命中。判断换行是否为这次新插入的，避免撤销、
     * 光标移动时把用户原有换行吞掉。
     */
    private fun repairBracketExit(previous: String?, text: String, caret: Int): Boolean {
        if (caret < 2 || caret > text.length) return false
        val newlineIndex = caret - 1
        if (text[newlineIndex] != '\n') return false
        if (previous != null && newlineIndex < previous.length && previous[newlineIndex] == '\n') return false
        val closeIndex = EditorBracketRule.exitCloseIndex(text, newlineIndex)
        if (closeIndex < caret) return false
        editText {
            replace(newlineIndex, caret, "")
            selection = TextRange(closeIndex.coerceIn(0, length))
        }
        return true
    }

    /**
     * 字数统计去抖。
     *
     * 统计要逐字扫全文，连续输入时每个按键都算一遍纯属浪费；等输入停顿再算一次，
     * 顶栏数字落后两百毫秒用户看不出来，但长章节的输入手感差别很明显。
     */
    private fun scheduleWordCount(text: String) {
        wordCountJob?.cancel()
        wordCountJob = viewModelScope.launch {
            delay(WORD_COUNT_DELAY_MS)
            _wordCount.value = TextMetrics.countWords(text)
        }
    }

    private fun scheduleAutoSave(text: String) {
        // 先比长度：绝大多数按键长度都会变，可以直接跳过整篇逐字比较
        if (text.length == savedSnapshot.length && text == savedSnapshot) {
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

    fun undo() {
        textState.undoState.undo()
    }

    fun redo() {
        textState.undoState.redo()
    }

    /**
     * 快捷功能栏里的「新建章节」。
     *
     * 命名规则与创作台一致（第 N 章 + 一个英文空格），新章节排在作品末尾；
     * 建好后回调章节 id，由导航层落到新章节。
     */
    fun createChapter(onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val titles = chapterDao.listByNovel(novelId).map { it.title }
            val now = System.currentTimeMillis()
            val createdId = chapterDao.upsert(
                ChapterEntity(
                    novelId = novelId,
                    title = ChapterTitleRule.nextTitle(titles),
                    content = "",
                    position = chapterDao.maxPosition(novelId) + 1,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            onCreated(createdId)
        }
    }

    fun renameChapter(rawTitle: String) {
        // 只裁掉首尾换行，保留「第 N 章 」末尾的空格占位，改标题后占位仍在
        val title = rawTitle.trim('\n', '\r')
        val current = _chapter.value ?: return
        if (title.isBlank() || title == current.title) return
        val updated = current.copy(title = title, updatedAt = System.currentTimeMillis())
        _chapter.value = updated
        viewModelScope.launch {
            writeMutex.withLock { chapterDao.update(updated) }
        }
    }

    // ---- 章节标题独立编辑 ----

    /** 标题撤销，只作用于标题自己的撤销栈。 */
    fun titleUndo() {
        titleState.undoState.undo()
    }

    /** 标题重做，只作用于标题自己的撤销栈。 */
    fun titleRedo() {
        titleState.undoState.redo()
    }

    /** 把标题输入内容写回章节；空标题回退为原值，避免章节失去名字。 */
    fun commitTitle() {
        // 只去掉首尾换行：末尾的空格是「第 N 章 」的占位，不能被 trim 掉
        val title = titleState.text.toString().trim('\n', '\r')
        val currentTitle = _chapter.value?.title.orEmpty()
        if (title.isBlank()) {
            titleState.edit {
                replace(0, length, currentTitle)
                selection = TextRange(currentTitle.length)
            }
            titleState.undoState.clearHistory()
            return
        }
        titleState.edit {
            replace(0, length, title)
            selection = TextRange(length)
        }
        renameChapter(title)
    }

    // ---- 插入符号栏 ----

    /** 把光标移到指定字符位置，编辑器会自动把该位置滚进视野。 */
    fun jumpToOffset(offset: Int) {
        val target = offset.coerceIn(0, textState.text.length)
        editText { selection = TextRange(target) }
    }

    /** 从取名面板插入一个人名到光标处，有选区时替换选区。 */
    fun insertName(name: String) {
        if (name.isBlank()) return
        val source = textState.text
        val sel = textState.selection
        val start = minOf(sel.start, sel.end).coerceIn(0, source.length)
        val end = maxOf(sel.start, sel.end).coerceIn(0, source.length)
        editText {
            replace(start, end, name)
            selection = TextRange(start + name.length)
        }
    }

    /** 从符号栏插入符号：成对符号把光标放在中间，有选区时包裹选区。 */
    fun insertSymbol(symbol: EditorSymbol) {
        val source = textState.text
        val sel = textState.selection
        val start = minOf(sel.start, sel.end).coerceIn(0, source.length)
        val end = maxOf(sel.start, sel.end).coerceIn(0, source.length)
        val insertion = EditorSymbols.insertionFor(
            symbol = symbol,
            source = source,
            selectionStart = start,
            selectionEnd = end,
        )
        editText {
            replace(start, end, insertion.text)
            selection = TextRange(
                insertion.selectionStart.coerceIn(0, length),
                insertion.selectionEnd.coerceIn(0, length),
            )
        }
    }

    fun saveNow() {
        saveJob?.cancel()
        val snapshot = textState.text.toString()
        if (snapshot == savedSnapshot) return
        viewModelScope.launch { persist(snapshot) }
    }

    /**
     * 按设置整理正文：忽略行内软换行，依据句末标点重新断段，光标停在整理前所在的同一句话。
     */
    fun formatParagraphs(settings: ParagraphFormatSettings): ParagraphFormatOutcome {
        val current = textState.text.toString()
        if (current.isEmpty()) return ParagraphFormatOutcome.Empty
        val caret = textState.selection.end
        val output: ParagraphFormatOutput = ParagraphFormatter.format(
            source = current,
            caret = caret,
            breakMarks = settings.breakMarks,
            indent = settings.indent,
            // 段间空行由显示层插入（跟段首缩进一样删不掉），正文里不再物理写空行。
            blankLine = false,
        )
        if (output.text == current) return ParagraphFormatOutcome.Unchanged
        editText {
            replace(0, length, output.text)
            val target = output.cursor.coerceIn(0, length)
            selection = TextRange(target)
        }
        refreshMatches()
        return ParagraphFormatOutcome.Applied
    }

    // ---- 查找替换 ----

    fun setFindQuery(query: String) {
        _findQuery.value = query
        scheduleMatchRefresh()
    }

    fun setCaseSensitive(caseSensitive: Boolean) {
        _caseSensitive.value = caseSensitive
        scheduleMatchRefresh()
    }

    /**
     * 查找面板开合。
     *
     * 面板没展开时正文里敲字不该付任何全文检索成本，命中列表与当前命中一并清空；
     * 展开时立刻算一次，之后随输入去抖刷新。
     */
    fun setFindPanelVisible(visible: Boolean) {
        if (findPanelVisible == visible) return
        findPanelVisible = visible
        matchJob?.cancel()
        if (visible) {
            refreshMatches()
        } else {
            _matches.value = FindMatches.Empty
            _activeMatchIndex.value = -1
        }
    }

    /** 去抖刷新命中：连打时只按最后一次文本检索一遍。 */
    private fun scheduleMatchRefresh() {
        matchJob?.cancel()
        matchJob = viewModelScope.launch {
            delay(MATCH_REFRESH_DELAY_MS)
            refreshMatches()
        }
    }

    fun refreshMatches() {
        val query = _findQuery.value
        if (query.isEmpty()) {
            _matches.value = FindMatches.Empty
            _activeMatchIndex.value = -1
            return
        }
        val found = FindReplaceEngine.findAll(textState.text, query, _caseSensitive.value)
        _matches.value = found
        val current = _activeMatchIndex.value
        _activeMatchIndex.value = when {
            found.matches.isEmpty() -> -1
            current in found.matches.indices -> current
            else -> -1
        }
    }

    /** 选中的当前命中，供高亮与滚动使用。 */
    fun activeMatch(): FindMatch? {
        val index = _activeMatchIndex.value
        val list = _matches.value.matches
        return if (index in list.indices) list[index] else null
    }

    /** 跳到下一处命中，返回该命中以便界面滚动到可见位置。 */
    fun moveToNextMatch(): FindMatch? {
        val list = _matches.value.matches
        if (list.isEmpty()) return null
        val nextIndex = (_activeMatchIndex.value + 1).coerceIn(0, list.lastIndex)
        return selectMatch(nextIndex)
    }

    /** 跳到上一处命中。 */
    fun moveToPreviousMatch(): FindMatch? {
        val list = _matches.value.matches
        if (list.isEmpty()) return null
        val current = _activeMatchIndex.value
        val previousIndex = if (current <= 0) list.lastIndex else current - 1
        return selectMatch(previousIndex)
    }

    private fun selectMatch(index: Int): FindMatch? {
        val list = _matches.value.matches
        if (index !in list.indices) return null
        val match = list[index]
        editText { selection = TextRange(match.start, match.end) }
        _activeMatchIndex.value = index
        return match
    }

    /** 替换当前选中的命中。 */
    fun replaceCurrent(replacement: String): Boolean {
        val match = activeMatch() ?: return false
        val current = textState.text.toString()
        val (newText, caret) = FindReplaceEngine.replaceOne(current, match, replacement)
        editText {
            replace(0, length, newText)
            selection = TextRange(caret.coerceIn(0, length))
        }
        _activeMatchIndex.value = -1
        refreshMatches()
        return true
    }

    /** 替换全部命中，返回替换处数。 */
    fun replaceAll(replacement: String): Int {
        val query = _findQuery.value
        if (query.isEmpty()) return 0
        val current = textState.text.toString()
        val found = FindReplaceEngine.findAll(current, query, _caseSensitive.value)
        if (found.matches.isEmpty()) return 0
        val replaced = FindReplaceEngine.replaceAll(
            text = current,
            query = query,
            replacement = replacement,
            caseSensitive = _caseSensitive.value,
            matches = found,
        ) ?: return 0
        editText {
            replace(0, length, replaced)
            selection = TextRange(0)
        }
        _activeMatchIndex.value = -1
        refreshMatches()
        return found.count
    }

    // ---- 行级操作 ----

    /** 选中光标所在整行，当前行为空行时不改变选区。 */
    fun selectCurrentLine(): Boolean {
        val current = textState.text.toString()
        val range = LineEditingEngine.currentLineSelection(current, textState.selection.end) ?: return false
        editText { selection = TextRange(range.first, range.last + 1) }
        return true
    }

    /** 删除光标所在整行，光标落到删除位置。 */
    fun deleteCurrentLine(): Boolean {
        val current = textState.text.toString()
        val result = LineEditingEngine.deleteLine(current, textState.selection.end) ?: return false
        editText {
            replace(0, length, result.text)
            selection = TextRange(result.cursor.coerceIn(0, length))
        }
        refreshMatches()
        return true
    }

    /** 整行上移或下移一行，已在首行或末行时返回 false。 */
    fun moveCurrentLine(up: Boolean): Boolean {
        val current = textState.text.toString()
        val result = LineEditingEngine.moveLine(current, textState.selection.end, up) ?: return false
        editText {
            replace(0, length, result.text)
            selection = TextRange(result.cursor.coerceIn(0, length))
        }
        refreshMatches()
        return true
    }

    /** 恢复上次退出时的光标位置。 */
    fun restoreCursor(cursor: Int) {
        val max = textState.text.length
        editText { selection = TextRange(cursor.coerceIn(0, max)) }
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
            val newWordCount = TextMetrics.countWords(text)
            _wordCount.value = newWordCount
            val updated = current.copy(
                content = text,
                wordCount = newWordCount,
                updatedAt = now,
            )
            chapterDao.update(updated)
            _chapter.value = updated
            savedSnapshot = text
            // 统计只累加净增字数：删改不扣减，撤销回退也不产生负数。
            val added = newWordCount - current.wordCount
            if (added > 0) {
                runCatching { writingStatDao.addWords(WritingDay.keyOf(now), added, now) }
            }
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

    private companion object {
        const val WORD_COUNT_DELAY_MS = 250L
        const val AUTO_SAVE_DELAY_MS = 700L
        const val TITLE_SAVE_DELAY_MS = 800L
        const val MATCH_REFRESH_DELAY_MS = 200L
    }
}
