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
import com.Yunmeng.love.core.editor.block.BlockDocument
import com.Yunmeng.love.core.editor.block.ChapterBlockRepository
import com.Yunmeng.love.core.editor.block.ReconcileOutcome
import com.Yunmeng.love.core.stats.WritingDay
import com.Yunmeng.love.core.text.ChapterTitleRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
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
     * 正文改成块模型之后，字数由块模型增量累加，敲一个字只算一格，UI 只依赖一个 Int。
     */
    val wordCount: StateFlow<Int> = _wordCount.asStateFlow()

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

    /** 正文块模型：整章不再靠一个 String 持有，一次编辑只重排动过的那一块。 */
    private val document = BlockDocument()
    private val blocks = ChapterBlockRepository(chapterDao)
    private var saveJob: Job? = null
    private var resyncJob: Job? = null
    private var loaded = false
    private val writeMutex = Mutex()

    /** 程序化整章改写期间挡住增量比对，避免同一次改动被当成一次超大编辑去重建。 */
    private var suppressReconcile = false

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
                _chapter.value = chapter
                _wordCount.value = chapter.wordCount
                // 标题排版成本极低，先落标题，进页面时顶栏不会空着等正文
                titleState.edit {
                    replace(0, length, chapter.title)
                    selection = TextRange(chapter.title.length)
                }
                titleState.undoState.clearHistory()
                // 正文按块取：旧章节第一次打开会在这里一次性切片入库，之后只读块
                val content = withContext(Dispatchers.IO) { blocks.open(chapterId, document) }
                loadChapterContent(content)
                // 初始化写入不应进入撤销历史，否则第一次撤销会清空整章
                textState.undoState.clearHistory()
                // 字数直接用块模型累加的结果，打开页面不再对整章扫一遍
                _wordCount.value = document.totalWords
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
            // 只盯正文长度与光标位置，不再每次通知都把整章复制成一个 String。
            // 千万字章节里 toString() 一次就是几十兆、几十毫秒，逐键复制正是最大的卡顿来源。
            snapshotFlow { textState.text.length to textState.selection.end }
                .drop(1)
                .collect { (_, caret) ->
                    // 快照通知可能在某次编辑块还没关的时候就送到，这时再去改文本就是嵌套编辑。
                    // Dispatchers.Main（非 immediate）会重新派发一次，把处理挪到当前编辑块之后。
                    withContext(Dispatchers.Main) { handleTextChanged(caret) }
                }
        }
    }

    /**
     * 正文变化处理：把改动落进块模型，只有动过的块变脏。
     *
     * 拿整章文本与块模型比对会退化成一次「光标附近窗口内的比对」，
     * 成本与章节总字数无关；万一改动超出窗口（撤销、输入法整段改写、超大粘贴），
     * 等输入停下再整章重建一次块。
     */
    private fun handleTextChanged(caret: Int) {
        if (!loaded || suppressReconcile) return
        val caretAt = caret.coerceIn(0, textState.text.length)
        when (document.reconcileFrom(textState.text, caretAt)) {
            ReconcileOutcome.Unchanged -> Unit
            ReconcileOutcome.Patched -> {
                _wordCount.value = document.totalWords
                repairBracketExit(caretAt)
                scheduleAutoSave()
                // 查找面板没展开时正文变化不需要任何全文检索；
                // 展开时也去抖，避免每敲一个字都重跑一遍 findAll。
                if (findPanelVisible) scheduleMatchRefresh()
            }
            ReconcileOutcome.Resync -> scheduleResync()
        }
    }

    /**
     * 成对符号回车跳出的兜底修复。
     *
     * 光标左边是这次编辑新插入的换行、光标右侧同一行内有闭符号、左侧有对应开符号时，
     * 说明用户想在括号里换行却只想跳到闭符号右侧：删掉换行、光标落到闭符号右边，
     * 光标与闭符号之间隔着正文也算命中。只认本次编辑刚插入的那个换行，
     * 避免撤销、光标移动时把用户原有换行吞掉。
     */
    private fun repairBracketExit(caret: Int) {
        if (document.lastInsertedText != "\n") return
        val newlineIndex = caret - 1
        if (newlineIndex < 0 || newlineIndex >= textState.text.length) return
        val source = textState.text
        val closeIndex = EditorBracketRule.exitCloseIndex(source, newlineIndex)
        if (closeIndex < caret) return
        editText {
            replace(newlineIndex, caret, "")
            selection = TextRange(closeIndex.coerceIn(0, length))
        }
        // 界面上这次改动直接同步进块模型，省掉一次整章重建
        document.replace(newlineIndex, 1, "")
    }

    private fun scheduleAutoSave() {
        if (!document.hasDirty) {
            saveJob?.cancel()
            _saveState.value = SaveState.Saved
            return
        }
        _saveState.value = SaveState.Pending
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(AUTO_SAVE_DELAY_MS)
            persist()
        }
    }

    /**
     * 块模型跟不上这次编辑时的兜底：等输入停下，整章取一次文本重建块。
     *
     * 只有撤销、输入法整段改写、超大粘贴这类整章级改动会走到这里，常规输入不会。
     */
    private fun scheduleResync() {
        if (resyncJob?.isActive == true) return
        _saveState.value = SaveState.Pending
        resyncJob = viewModelScope.launch {
            delay(RESYNC_DELAY_MS)
            val text = textState.text.toString()
            document.reset(text)
            _wordCount.value = document.totalWords
            persist()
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
        val now = System.currentTimeMillis()
        _chapter.value = current.copy(title = title, updatedAt = now)
        viewModelScope.launch {
            // 只写标题列：正文已按块保存，整行 update 会用空 content 覆盖掉快照列
            writeMutex.withLock { chapterDao.updateTitle(chapterId, title, now) }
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
        viewModelScope.launch {
            // 退出、手动保存时整章核对一次：撤销、输入法直改这类没被增量捕获的改动在这里补齐
            val text = textState.text.toString()
            if (!document.matches(text)) {
                document.reset(text)
                _wordCount.value = document.totalWords
            }
            persist()
        }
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
        replaceWholeText(output.text, output.cursor)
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

    /**
     * 程序化整章改写：一次性换掉正文并把块模型对齐。
     *
     * 整理段落、替换全部这类操作本来就是整章级改写，直接重建块比逐块比对更省，
     * 也免去撤销回去时块模型与正文长歪。
     */
    private fun replaceWholeText(text: String, caret: Int) {
        suppressReconcile = true
        try {
            editText {
                replace(0, length, text)
                selection = TextRange(caret.coerceIn(0, length))
            }
            document.reset(text)
            _wordCount.value = document.totalWords
        } finally {
            suppressReconcile = false
        }
        scheduleAutoSave()
    }

    /** 替换当前选中的命中。 */
    fun replaceCurrent(replacement: String): Boolean {
        val match = activeMatch() ?: return false
        val current = textState.text.toString()
        val (newText, caret) = FindReplaceEngine.replaceOne(current, match, replacement)
        replaceWholeText(newText, caret)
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
        replaceWholeText(replaced, 0)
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
        replaceWholeText(result.text, result.cursor)
        refreshMatches()
        return true
    }

    /** 整行上移或下移一行，已在首行或末行时返回 false。 */
    fun moveCurrentLine(up: Boolean): Boolean {
        val current = textState.text.toString()
        val result = LineEditingEngine.moveLine(current, textState.selection.end, up) ?: return false
        replaceWholeText(result.text, result.cursor)
        refreshMatches()
        return true
    }

    /** 恢复上次退出时的光标位置。 */
    fun restoreCursor(cursor: Int) {
        val max = textState.text.length
        editText { selection = TextRange(cursor.coerceIn(0, max)) }
    }

    private suspend fun persist() {
        // 保存一旦开始就不许被下一次自动保存取消：脏块已经取走，中途取消会把这批改动丢掉
        withContext(NonCancellable) {
            persistLocked()
        }
    }

    /**
     * 保存正文：只写脏块，章节行只补字数与时间。
     *
     * 块化之前这里每次自动保存都比较并回写整章 content，千万字章节等于每按几下键
     * 就写几十兆；现在一次输入通常只脏一到两块，写库成本与章节总字数无关。
     */
    private suspend fun persistLocked() {
        writeMutex.withLock {
            val current = _chapter.value ?: return
            if (!document.loaded || !document.hasDirty) {
                _saveState.value = SaveState.Saved
                return
            }
            _saveState.value = SaveState.Saving
            val now = System.currentTimeMillis()
            val newWordCount = document.totalWords
            val batch = document.takeBatch()
            // 只把动过的块写回块表：常规输入一到两块，单次写库成本与章节总字数无关
            withContext(Dispatchers.IO) { blocks.persist(chapterId, batch) }
            // 写库期间又被改过的块重新标脏，下一轮自动保存接着写
            val pending = document.applyBatch(batch)
            _wordCount.value = newWordCount
            // 正文已经按块写好，章节行只补字数与时间，不再回写整章 content
            chapterDao.updateWordCount(chapterId, newWordCount, now)
            _chapter.value = current.copy(wordCount = newWordCount, updatedAt = now)
            // 统计只累加净增字数：删改不扣减，撤销回退也不产生负数。
            val added = newWordCount - current.wordCount
            if (added > 0) {
                runCatching { writingStatDao.addWords(WritingDay.keyOf(now), added, now) }
            }
            refreshNovelStats(now)
            _saveState.value = SaveState.Saved
            if (pending) scheduleAutoSave()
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
        /** 块模型跟不上改动时，等输入停下这么久再整章重建，避开连续输入。 */
        const val RESYNC_DELAY_MS = 450L
        const val AUTO_SAVE_DELAY_MS = 700L
        const val TITLE_SAVE_DELAY_MS = 800L
        const val MATCH_REFRESH_DELAY_MS = 200L
    }
}
