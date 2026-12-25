package com.Yunmeng.love.feature.editor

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
     * 大章节是分批装进 [textState] 的，装的过程中光标会被反复置零、滚动范围也在变，
     * 光标与滚动位置的恢复必须等这一项为 true 再做，否则恢复出来的位置会被后续批次冲掉。
     */
    val contentLoaded: StateFlow<Boolean> = _contentLoaded.asStateFlow()

    /**
     * 把章节正文分批装进 [textState]。
     *
     * 单字段 BasicTextField 一次性装入整章时，第一次显示变换与整篇排版都压在同一帧里，
     * 四五千字实测最长帧六百多毫秒，万字直接进不了界面。这里先只装第一小批让首屏立刻出字，
     * 剩余部分按批追加，批与批之间让出一帧给绘制，单帧工作量被摊平，用户看到的是文字快速补齐，
     * 而不是整页黑着卡住。
     *
     * 追加用「从上一批末尾替换到当前末尾」的局部插入，不是每次整篇重写，变更粒度与真实输入一致。
     * 分批期间 loaded 仍为 false，自动保存、字数统计、查找刷新都不会跑。
     */
    private suspend fun streamChapterContent(content: String) {
        if (content.length <= STREAM_FIRST_BATCH_CHARS) {
            textState.edit {
                replace(0, length, content)
                selection = TextRange(0)
            }
            return
        }
        var applied = 0
        var batchIndex = 0
        var firstBatch = true
        while (applied < content.length) {
            // 每追加一批都会让整篇重新排版一次，批数越多总排版量越大：k 批大约要排 k/2 遍全文。
            // 5.5.35 是「首批 220 + 每批 3000」的匀速小步，万字要排四到五遍全文，进页定位被拖到一秒上下。
            // 这里只切三刀：首批先出字、第二批铺满首屏以下、剩下的直接补齐，
            // 整篇只排约一遍半，既不把万字压在单帧里，也不再一排就是好几遍。
            val batchSize = when (batchIndex) {
                0 -> STREAM_FIRST_BATCH_CHARS
                1 -> STREAM_BATCH_CHARS
                else -> content.length
            }
            val end = minOf(content.length, applied + batchSize)
            val from = applied
            val chunk = content.substring(from, end)
            // firstBatch 在 edit 块里读取，先落成局部不可变值
            val resetSelection = firstBatch
            firstBatch = false
            textState.edit {
                replace(from, length, chunk)
                // 只有首批要显式把光标放回开头；后续批次是往末尾追加，光标本来就在 0，
                // 每批都写一遍只是让光标层与滚动状态多一次无谓重算
                if (resetSelection) selection = TextRange(0)
            }
            applied = end
            batchIndex++
            if (applied < content.length) {
                // 让出主线程一帧，排版与绘制才有机会把这一批画出来
                delay(STREAM_BATCH_INTERVAL_MS)
            }
        }
    }

    init {
        viewModelScope.launch {
            val chapter = chapterDao.findById(chapterId)
            if (chapter != null) {
                _chapter.value = chapter
                _wordCount.value = chapter.wordCount
                savedSnapshot = chapter.content
                // 标题排版成本极低，先落标题，进页面时顶栏不会空着等正文
                titleState.edit {
                    replace(0, length, chapter.title)
                    selection = TextRange(chapter.title.length)
                }
                titleState.undoState.clearHistory()
                streamChapterContent(chapter.content)
                // 初始化写入不应进入撤销历史，否则第一次撤销会清空整章
                // 分批写入会留下多条历史，这里一并清掉
                textState.undoState.clearHistory()
                // 分批期间正文变化不参与下游逻辑，装完之后把基准对齐到全文，
                // 否则第一次用户输入会拿 null 当上一次正文去判断换行是不是新插入的
                lastObservedText = chapter.content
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

    private fun observeTextChanges() {
        viewModelScope.launch {
            // 只盯正文文本本身。原来把光标位置一起包进 Pair，点击定位、方向键移动光标都会
            // 命中一次通知，进而跑一整套自动保存与查找刷新，长章节里光点一下都发涩；
            // 这里按文本内容去重，光标位置在处理时才读当前值。
            snapshotFlow { textState.text.toString() }
                .drop(1)
                .collect { text ->
                    if (!loaded) return@collect
                    // 内容与上一轮相同说明只是光标或选区变了，不必重跑下游逻辑
                    if (text == lastObservedText) return@collect
                    val caret = textState.selection.end
                    val previous = lastObservedText
                    lastObservedText = text
                    // 成对符号回车跳出兜底：输入法不一定走 InputTransformation，
                    // 这里直接在文本落地后校验一次，命中就把多出来的换行删掉
                    if (repairBracketExit(previous, text, caret)) return@collect
                    scheduleAutoSave(text)
                    scheduleWordCount(text)
                    // 查找面板没展开时正文变化不需要任何全文检索；
                    // 展开时也去抖，避免每敲一个字都重跑一遍 findAll。
                    if (findPanelVisible) scheduleMatchRefresh()
                }
        }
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
        textState.edit {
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
        textState.edit {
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
            blankLine = settings.blankLine,
        )
        if (output.text == current) return ParagraphFormatOutcome.Unchanged
        textState.edit {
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
        textState.edit { selection = TextRange(match.start, match.end) }
        _activeMatchIndex.value = index
        return match
    }

    /** 替换当前选中的命中。 */
    fun replaceCurrent(replacement: String): Boolean {
        val match = activeMatch() ?: return false
        val current = textState.text.toString()
        val (newText, caret) = FindReplaceEngine.replaceOne(current, match, replacement)
        textState.edit {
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
        textState.edit {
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
        textState.edit { selection = TextRange(range.first, range.last + 1) }
        return true
    }

    /** 删除光标所在整行，光标落到删除位置。 */
    fun deleteCurrentLine(): Boolean {
        val current = textState.text.toString()
        val result = LineEditingEngine.deleteLine(current, textState.selection.end) ?: return false
        textState.edit {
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
        textState.edit {
            replace(0, length, result.text)
            selection = TextRange(result.cursor.coerceIn(0, length))
        }
        refreshMatches()
        return true
    }

    /** 恢复上次退出时的光标位置。 */
    fun restoreCursor(cursor: Int) {
        val max = textState.text.length
        textState.edit { selection = TextRange(cursor.coerceIn(0, max)) }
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
        /**
         * 首批先装这么多字。
         *
         * 这一批要付字体首次加载、行布局类加载、句首放大可变字号行内分段的全部一次性成本，
         * 实测 400 字时最长帧仍有 262ms，所以不给它加码：首批只出大半屏字，先把一次性成本吃掉。
         */
        const val STREAM_FIRST_BATCH_CHARS = 400
        /** 第二批（以及之后唯一一批）追加的字数。 */
        const val STREAM_BATCH_CHARS = 3000
        /**
         * 批与批之间让出的时间。
         *
         * 一批文字的排版本身就要十几到几十毫秒，同帧塞进去等于没摊平，
         * 这里固定让出一帧，保证每批都真的落地上屏。
         */
        const val STREAM_BATCH_INTERVAL_MS = 16L
    }
}
