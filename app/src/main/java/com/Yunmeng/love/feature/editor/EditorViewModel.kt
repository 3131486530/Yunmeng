package com.Yunmeng.love.feature.editor

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.dao.WritingStatDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.core.editor.EditorEditTicket
import com.Yunmeng.love.core.editor.EditorSymbol
import com.Yunmeng.love.core.editor.EditorSymbols
import com.Yunmeng.love.core.editor.FindMatch
import com.Yunmeng.love.core.editor.FindMatches
import com.Yunmeng.love.core.editor.FindReplaceEngine
import com.Yunmeng.love.core.editor.ParagraphFormatOutput
import com.Yunmeng.love.core.editor.ParagraphFormatSettings
import com.Yunmeng.love.core.editor.ParagraphFormatter
import com.Yunmeng.love.core.editor.block.ACTIVE_BLOCK_MAX_CHARS
import com.Yunmeng.love.core.editor.block.BLOCK_MAX_CHARS
import com.Yunmeng.love.core.editor.block.BLOCK_MIN_CHARS
import com.Yunmeng.love.core.editor.block.BLOCK_TARGET_CHARS
import com.Yunmeng.love.core.editor.block.BlockDocument
import com.Yunmeng.love.core.editor.block.ChapterBlockRepository
import com.Yunmeng.love.core.stats.WritingDay
import com.Yunmeng.love.core.text.ChapterTitleRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield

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
 * 跨块选区：整章偏移区间 `[start, end)`。
 *
 * 只在块边界上成立——跨块整章拖选不做原生手柄，改成「按块选、整块扩」：
 * 选区两端永远对齐块首尾，界面按块加底色，复制与删除都按整段区间走，
 * 逐字跨块精确定位交给块内的输入框选区，两条路径互不干扰。
 */
data class BlockSelection(val start: Int, val end: Int) {
    val length: Int get() = end - start
}

/** 一次插入超过这个字数就改走分片导入，不再走逐键路径。 */
private const val STREAM_IMPORT_MIN_CHARS = 65_536

/** 分片导入一帧挂进块模型的上限：千万字约二十帧挂完，每帧只让出一次。 */
private const val IMPORT_FRAME_CHARS = 262_144

/**
 * 一次提交里最多在活动块上切几刀。
 *
 * 逐键只需一刀（块刚顶到上限），大段插入走 [adoptSplittedBlocks] 一次整理到位；
 * 这里留几刀只兜零头：段落边界把切点顶得很近时，可能一次没切够。
 */
private const val ACTIVE_SPLIT_ROUNDS = 8

/** 单次复制或剪切选区的字数上限：整章级剪贴板会当场拼出一份完整正文。 */
const val SELECTION_TEXT_LIMIT = 2_000_000

/** 光标在哪一块的哪个位置：块下标 + 块内偏移。 */
data class BlockCursor(val block: Int, val offset: Int) {
    companion object {
        val Start = BlockCursor(0, 0)
    }
}

/**
 * 一次正文改动的撤销单元。
 *
 * 坐标记的是整章偏移而不是某一块的局部偏移：换块、跨块改动之后照样能按原位置回退，
 * 撤销栈因此不再依赖「当前输入框里那份文本的历史」。
 */
private class UndoEntry(
    var start: Int,
    var caretBefore: Int,
    var caretAfter: Int,
) {
    /**
     * 这一条撤销单元删掉的原文。
     *
     * 连续退格会被并进同一条记录，每按一次都要在最左侧加一段：这里按段记下来，
     * 撤销时才倒序拼一次。原来是每键都「新删的一段 + 已经攒下的整段」重拼一遍，
     * 连着删三百字就是三百次越来越长的拷贝，全落在按键那一帧上。
     */
    private var removedTail: String = ""
    private var removedSegments: ArrayList<String>? = null

    /** 这一条撤销单元插入的正文，连续打字时同样只往后追加。 */
    private var insertedHead: String = ""
    private var insertedBuilder: StringBuilder? = null

    /** 两个长度单独记着：合并判定每键都要读，不必为它拼字符串。 */
    var removedLength: Int = 0
        private set

    var insertedLength: Int = 0
        private set

    fun setText(removedText: String, insertedText: String) {
        removedTail = removedText
        insertedHead = insertedText
        removedLength = removedText.length
        insertedLength = insertedText.length
    }

    /** 连续打字：新字接在已有内容右边。 */
    fun appendInserted(text: String) {
        val builder = insertedBuilder
            ?: StringBuilder(insertedHead.length + text.length + 16).also {
                it.append(insertedHead)
                insertedBuilder = it
            }
        builder.append(text)
        insertedLength = builder.length
    }

    /** 连续退格：新删的一段在已有内容左边，先按段收着，撤销时倒序拼回。 */
    fun prependRemoved(text: String) {
        val segments = removedSegments ?: ArrayList<String>(4).also { removedSegments = it }
        segments.add(text)
        removedLength += text.length
    }

    val removed: String
        get() {
            val segments = removedSegments ?: return removedTail
            val builder = StringBuilder(removedLength)
            for (index in segments.lastIndex downTo 0) builder.append(segments[index])
            builder.append(removedTail)
            return builder.toString()
        }

    val inserted: String
        get() = insertedBuilder?.toString() ?: insertedHead
}

/**
 * 一次缓冲提交的结果。
 *
 * [changed] 为 false 表示这次信号里缓冲区其实没变（只是挪了选区，或快照指纹误触发）；
 * [newlineAdded] 表示改动窗口里真的多出了一个换行——章末滚底只认这一件事。
 */
class BufferCommit(val changed: Boolean, val newlineAdded: Boolean) {
    companion object {
        val NoChange = BufferCommit(false, false)
    }
}

/**
 * 写作台章节编辑器。
 *
 * 正文自 5.13.95 起改成「块列表 + 单活输入框」：整章正文由 [BlockDocument] 与 chapter_blocks
 * 承担，界面只为一个块建 [TextFieldState]，光标离开就换到下一块。输入成本只与这一块的长度
 * 有关，与章节总字数无关；撤销、保存、字数统计都沿块模型走，不再需要整章字符串。
 *
 * 单活输入框的缓冲由界面创建（[attachBuffer]），本类只持有引用：符号栏、取名面板这类
 * 程序化插入直接改这块缓冲，改动照常经一次提交进入块模型，只有一条写入路径。
 */
class EditorViewModel(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val writingStatDao: WritingStatDao,
    private val novelId: Long,
    private val chapterId: Long,
) : ViewModel() {

    /**
     * 章节标题状态，独立于正文持有。
     *
     * 标题与正文各自一套状态，撤销栈物理隔离：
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
     * 由块模型增量累加，敲一个字只算一格，UI 只依赖一个 Int，不订阅任何正文。
     */
    val wordCount: StateFlow<Int> = _wordCount.asStateFlow()

    /** 正文块模型：整章不再靠一个 String 持有，一次编辑只重排动过的那一块。 */
    private val document = BlockDocument()
    private val blocks = ChapterBlockRepository(chapterDao)
    private var saveJob: Job? = null
    /** 自动保存的世代号：每来一次改动推进一格，常驻的保存协程据此自己续期。 */
    private var saveTick = 0
    private var loaded = false
    private val writeMutex = Mutex()

    private val _contentLoaded = MutableStateFlow(false)

    /** 正文是否已经整章装完，光标与滚动位置的恢复都以此为准。 */
    val contentLoaded: StateFlow<Boolean> = _contentLoaded.asStateFlow()

    // ---- 块列表与单活输入框 ----

    private val _blockCount = mutableStateOf(0)

    /** 块数量，列表按它铺 item。 */
    val blockCount: State<Int> = _blockCount

    private val _blocksVersion = mutableStateOf(0)

    /** 块结构或块文本被整章改写时加一，列表据此重铺。 */
    val blocksVersion: State<Int> = _blocksVersion

    private val _totalChars = mutableStateOf(0)

    /** 整章字符数：滚动条按字数算滑块长度与落点比例，块长不均也准。 */
    val totalChars: State<Int> = _totalChars

    private val _activeIndex = mutableStateOf(0)

    /** 当前承载输入框的块。 */
    val activeIndex: State<Int> = _activeIndex

    private val _activeSeed = mutableStateOf(0L)

    /** 每次换块加一，输入框按它重建缓冲，把该块文本灌进去。 */
    val activeSeed: State<Long> = _activeSeed

    private val _pendingCaret = mutableStateOf(0)

    /** 新缓冲建立后光标落在块内哪个位置。 */
    val pendingCaret: State<Int> = _pendingCaret

    private val _caret = mutableStateOf(BlockCursor.Start)

    /** 当前光标（块下标 + 块内偏移），退出时按它记位置。 */
    val caret: State<BlockCursor> = _caret

    private val _scrollNonce = mutableStateOf(0)

    /** 要求列表把活动块滚进视野的信号，每加一滚一次。 */
    val scrollNonce: State<Int> = _scrollNonce

    /** 当前单活输入框的缓冲，由界面登记。 */
    private var activeBuffer: TextFieldState? = null

    /** 提交入口重入保护：程序化插入与输入法回调可能同时进来。 */
    private var committing = false

    // ---- 跨块选择 ----

    private val _selection = mutableStateOf<BlockSelection?>(null)

    /** 跨块选区，null 表示没有选择。只在块边界上成立。 */
    val selection: State<BlockSelection?> = _selection

    // ---- 粘贴分片导入 ----

    /** 正在挂片：期间不吃任何编辑、换块与撤销，避免块下标在导入中途被打乱。 */
    private var importing = false

    private var importJob: Job? = null

    private val _importProgress = mutableStateOf<Int?>(null)

    /** 分片导入进度（0..100），null 表示没有在导入。 */
    val importProgress: State<Int?> = _importProgress

    private val undoStack = ArrayList<UndoEntry>()
    private val redoStack = ArrayList<UndoEntry>()

    /**
     * 输入内核交给块模型的交接票据：这次按键改了哪一段，由输入层直接告诉这边。
     *
     * 逐键路径上块模型原本要把整块正文再比一遍才能定位改动点，块长 128 就是每键
     * 上百次字符比较；票据命中时只剩几个字符的核对，与块长无关。
     * 核对不过即当作没有票据，提交仍走原来的整块比对。
     */
    val editTickets: EditorEditTicket = EditorEditTicket()

    /** 上一条撤销记录的落栈时间，用来判断两次连续改动能不能并成一步。 */
    private var lastUndoAt = 0L

    /** 上一次把小说行（章节数、全书字数）与书架对齐的时间，用于节流这类全表统计。 */
    private var novelStatsAt = 0L

    private val _canUndo = MutableStateFlow(false)
    private val _canRedo = MutableStateFlow(false)

    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private var matchJob: Job? = null
    /** 查找刷新的世代号：与 [saveTick] 同理，连打时只推进数字不重建协程。 */
    private var matchTick = 0

    /** 分片并行检索的任务句柄：新一次检索或文本再变时取消上一次。 */
    private var matchCompute: Job? = null

    /** 查找面板是否展开，未展开时正文变化完全不跑全文检索。 */
    private var findPanelVisible = false

    private val _findQuery = MutableStateFlow("")
    private val _caseSensitive = MutableStateFlow(false)
    private val _matches = MutableStateFlow(FindMatches.Empty)
    private val _activeMatchIndex = MutableStateFlow(-1)

    val findQuery: StateFlow<String> = _findQuery.asStateFlow()
    val caseSensitive: StateFlow<Boolean> = _caseSensitive.asStateFlow()
    val matches: StateFlow<FindMatches> = _matches.asStateFlow()
    val activeMatchIndex: StateFlow<Int> = _activeMatchIndex.asStateFlow()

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
                withContext(Dispatchers.IO) { blocks.open(chapterId, document) }
                // 字数直接用块模型累加的结果，打开页面不再对整章扫一遍
                _wordCount.value = document.totalWords
                _blockCount.value = document.blockCount
                _totalChars.value = document.totalChars
                _activeIndex.value = 0
                _pendingCaret.value = 0
                _saveState.value = SaveState.Saved
            } else {
                _saveState.value = SaveState.Idle
            }
            // 撤销栈从空开始：打开章节本身不算一次改动
            undoStack.clear()
            redoStack.clear()
            syncUndoFlags()
            loaded = true
            _contentLoaded.value = true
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

    // ---- 单活输入框的登记与提交 ----

    /** 块 [index] 的输入框建立好了，程序化插入改这块缓冲。 */
    fun attachBuffer(index: Int, state: TextFieldState) {
        if (index == _activeIndex.value) activeBuffer = state
    }

    /** 输入框销毁时清掉引用，避免往已经不在界面上的缓冲里写字符。 */
    fun detachBuffer(state: TextFieldState) {
        if (activeBuffer === state) activeBuffer = null
    }

    /** 块 [index] 的原始文本（含块尾换行）。 */
    fun textOf(index: Int): String = document.textAt(index)

    /**
     * 块 [index] 的稳定标识：列表项身份与只读块渲染成果缓存都用它。
     *
     * 不暴露下标去当身份：切块会往列表中部插一块，插入点之后的下标整体后移，
     * 拿它当身份等于每次切刀都把后半个列表当成新内容重建一遍。
     */
    fun blockUidAt(index: Int): Long = document.uidAt(index)

    /**
     * 某一块正文自己的版本号。
     *
     * 只读块订阅这一份就够了：块内容一变它就变，别的块怎么改都不牵动这一块。
     */
    fun blockRevision(index: Int): Int = document.revisionAt(index)

    /**
     * 块 [index] 的块尾换行是否要被输入框吃掉。
     *
     * 每块各自排版，末尾换行会多排出一行空行；非末块以换行结尾时，
     * 关掉「自动空一行」就必须把这一行交给块间距（即不显示），否则段间会多出一条空行。
     * 开着「自动空一行」时这一行正好就是段间空行，保持原样。
     */
    fun trimsTailNewline(index: Int): Boolean =
        // 只看块尾那一个字符：原来走 textAt 会把整块正文取出来再判断，每键一次整块复制
        index < document.blockCount - 1 && document.endsWithNewline(index)

    /** 块 [index] 在整章里的起始偏移。 */
    fun startOfBlock(index: Int): Int = document.startOf(index)

    /**
     * 块 [index] 的首行是否接着上一段的段落排（本块被硬切在段中间时为真）。
     *
     * 块长收到几十字以后硬切更密，一条长段落会被切成好几块。若后一块照样补段首缩进与
     * 段间空行，读者看到的就是一段话被劈成几段。判据只看前一块末尾那一个字符，
     * 取的是块模型里已经维护的状态，不进按键逐帧路径（详见 BlockDocument.continuesParagraphAt）。
     */
    fun blockContinuesParagraph(index: Int): Boolean = document.continuesParagraphAt(index)

    private val _pendingFocus = mutableStateOf(false)

    /** 本次换块是否要主动要焦点（点块、撤销、跳转命中才要，进页不要）。 */
    val pendingFocus: State<Boolean> = _pendingFocus

    /** 取走一次「要焦点」的请求，取完即清，避免下次重组又弹键盘。 */
    fun consumeFocus(): Boolean {
        val value = _pendingFocus.value
        _pendingFocus.value = false
        return value
    }

    private val _pendingScrollPixels = mutableStateOf(0)

    /** 落位时要补上的块内像素偏移，取一次即清。 */
    val pendingScrollPixels: State<Int> = _pendingScrollPixels

    fun consumeScrollPixels(): Int {
        val value = _pendingScrollPixels.value
        _pendingScrollPixels.value = 0
        return value
    }

    /**
     * 进页落位：光标回到上次的位置，块内的像素偏移由列表补上。
     *
     * 两件事分开做：光标决定落在哪一块，像素偏移决定块内滚到哪一行。
     */
    fun restorePosition(cursor: Int, scroll: Int) {
        if (!loaded) return
        reseatActive(cursor)
        _pendingScrollPixels.value = scroll.coerceAtLeast(0)
        _pendingFocus.value = false
    }

    /** 块 [index] 的稳定标识，界面点块时用它当锚点。 */
    fun posOf(index: Int): Long = document.posOf(index)

    /**
     * 点正文：把单活输入框挪到这一块，光标落在点到的那一个字上。
     *
     * 锚点用块的稳定标识而不是下标：换块前要先把上一块的最新文本收进块模型，
     * 上一块被切开会让它后面的块下标整体平移，拿下标点就会点错块。
     */
    fun activateAt(pos: Long, localOffset: Int) {
        if (!loaded) return
        // 分片导入还在挂块：块下标每帧都在动，此刻换块只会定位到错的地方
        if (importing) return
        // 换块前先把上一块的最新文本收干净，块边界才不会丢字符
        syncActive()
        // 点正文即放弃跨块选区：光标落到这里，选集再留着就和光标位置自相矛盾
        if (_selection.value != null) _selection.value = null
        // 块写超长只在切块时切，按键路径上不切：块边界一动，输入框缓冲里的坐标就和块模型对不上。
        // 具体的切分放在 reseatActive 里，与「按偏移重新定位」是同一步，不必在这里切两遍
        val index = document.indexOfPos(pos)
        if (index < 0) {
            reseatActive(0)
            _pendingFocus.value = true
            return
        }
        val global = document.startOf(index) + localOffset.coerceIn(0, document.textAt(index).length)
        reseatActive(global)
        _pendingFocus.value = true
    }

    /** 块 [index] 拿到焦点：把单活输入框挪过去（已经在它上面就什么都不做）。 */
    fun onBlockFocused(index: Int) {
        if (!loaded) return
        if (index == _activeIndex.value) return
        activateAt(document.posOf(index), 0)
    }

    /**
     * 输入框内容变化（逐键路径）。
     *
     * 直接拿缓冲区视图和块模型比对：原来每按一键要先把整块正文 toString() 一份做快照，
     * 再为块尾换行拼第二份，提交时又整块比一遍——块长 512 时每键白复制上千字符。
     * 现在只有改动窗口那一段（通常一两个字）会取成字符串。
     *
     * [composing] 为真表示输入法还在拼这串字（中文拼音、日文假名这类）：这一刻缓冲里
     * 放的是「pinyin」这种组合串，不是要落到正文里的字。中间态一律不进块模型。
     */
    fun onBufferChanged(
        state: TextFieldState,
        index: Int,
        trimTail: Boolean,
        composing: Boolean = false,
    ): BufferCommit {
        if (state !== activeBuffer || index != _activeIndex.value) return BufferCommit.NoChange
        // 导入期间块文本与光标都由导入协程掌管：那一帧的缓冲只是槽位块快照，
        // 回写会把已经挂上的片冲掉，光标也会被快照的 0 位置拉回块首
        if (importing) return BufferCommit.NoChange
        val buffer = state.text
        // 光标位置没变就不造新对象：逐键路径上这里每键都跑一次，
        // 光标没动的按键（补全回插、输入法改组合串）不该产生一次快照失效
        val caretOffset = state.selection.end.coerceIn(0, buffer.length)
        val currentCaret = _caret.value
        if (currentCaret.block != index || currentCaret.offset != caretOffset) {
            _caret.value = BlockCursor(index, caretOffset)
        }
        // 组合串不落块：打一个汉字，输入法通常要把组合串改上三到八遍（每敲一个字母一遍），
        // 每一次都会让正文流发射，原来每一次都完整走一趟「整块前后缀比对 → 拼新块字符串 →
        // 字数增量 → 树状数组点更新 → 撤销记账 → 自动保存与查找世代号」，
        // 而这些中间态一秒后就被输入法自己换掉，落进块模型再撤销记录里全是噪声。
        // 跳过之后真正落字那一次（组合结束、缓冲里是汉字）照常提交；那时块模型与缓冲的
        // 差异是「整串组合串变成落下的字」，票据必然核对不过，自动退回整块前后缀比对，
        // 所以正确性不依赖这里跳过多少次。要按块模型坐标做事的入口（撤销、重做、替换、
        // 插入符号、切换块、保存）都先走 [syncActive] 冲刷一次，冲刷不看组合标志，
        // 组合中被按下的这些操作照样能把缓冲现状立刻落到块模型上
        if (composing) return BufferCommit.NoChange
        return commitBuffer(index, buffer, trimTail)
    }

    /**
     * 选区自己动了、正文一个字没变：只把自绘光标挪过去。
     *
     * 以前选区变化也走 [onBufferChanged]，等于每移动一次光标都要把整块正文做一遍
     * 最长公共前后缀比对、再确认一遍有没有多出换行、再推一次自动保存与查找刷新。
     * 点一下正文、方向键挪动、输入法调整组合串都会白付这份开销，块越长越明显。
     */
    fun onCaretMoved(state: TextFieldState, index: Int) {
        if (state !== activeBuffer || index != _activeIndex.value) return
        // 导入期间光标由导入协程掌管，这里不能反着改回去
        if (importing) return
        val position = state.selection.end.coerceIn(0, state.text.length)
        val current = _caret.value
        // 位置没变就直接返回：每键少造一个光标对象，也少一次快照失效通知
        if (current.block == index && current.offset == position) return
        _caret.value = BlockCursor(index, position)
    }

    /** 把当前缓冲的最新内容同步进块模型；没有活动缓冲时什么都不做。 */
    private fun syncActive() {
        // 导入期间的块文本由导入协程负责，缓冲这一刻的文本只是槽位块的快照
        if (importing) return
        val state = activeBuffer ?: return
        val index = _activeIndex.value
        commitBuffer(index, state.text, trimsTailNewline(index))
    }

    /**
     * 把整块新文本落进块模型：只改这一块，只有这一块变脏。
     *
     * 逐键路径不做块分裂与合并：块边界一变，输入框缓冲里的坐标就和块模型对不上，
     * 光标会跳位。块写超长留到离开该块后再切（[BlockDocument.splitOversized]）。
     */
    private fun commitBuffer(index: Int, buffer: CharSequence, trimTail: Boolean): BufferCommit {
        if (committing || !loaded) return BufferCommit.NoChange
        if (index < 0 || index >= document.blockCount) return BufferCommit.NoChange
        val old = document.textAt(index)
        // 块尾换行：界面上被吃掉的那一个换行本来就不在缓冲区里，比对时把它从旧正文里摘掉，
        // 提交时也不必再拼回来——它原地留在块模型里。于是「补齐块尾换行」这一步整块拼接整个消失。
        val bufferKeepsTail = buffer.isNotEmpty() && buffer[buffer.length - 1] == '\n'
        val tailTrimmed = trimTail && !bufferKeepsTail &&
            old.isNotEmpty() && old[old.length - 1] == '\n'
        val oldLength = if (tailTrimmed) old.length - 1 else old.length
        val newLength = buffer.length
        // 改动窗口的三端：起点、原文删到的位置、新正文补到的位置
        var prefix: Int
        var removedLength: Int
        var bodyEnd: Int
        // 插入的那一小段：票据命中时直接复用输入层已经截好的那一份
        var inserted: String
        var newlineDelta = 0
        // 输入内核这次按键已经算出了改动区间（它本来就记着框架的变更列表），
        // 这里先核对再直接用：块模型不必再把整块正文扫一遍去找同一个位置。
        // 核对不过就退回下面的整块前后缀比对，正确性不依赖票据命中
        val ticketed = editTickets.consumeIfMatches(old, oldLength, buffer, newLength)
        if (ticketed) {
            prefix = editTickets.start
            removedLength = editTickets.removedLength
            bodyEnd = prefix + editTickets.insertedLength
            inserted = editTickets.insertedText
            if (removedLength == 0 && bodyEnd == prefix) return BufferCommit.NoChange
            // 换行净增量只看这一小段（票据最多几个字符），与块长无关
            var scan = 0
            while (scan < removedLength) {
                if (old[prefix + scan] == '\n') newlineDelta -= 1
                scan++
            }
            scan = 0
            while (scan < editTickets.insertedLength) {
                if (inserted[scan] == '\n') newlineDelta += 1
                scan++
            }
        } else {
            // 最长公共前后缀：一次按键通常只差一个字符，改动区间就是一个点
            val max = minOf(oldLength, newLength)
            var front = 0
            while (front < max && old[front] == buffer[front]) front++
            var suffix = 0
            while (suffix < max - front &&
                old[oldLength - 1 - suffix] == buffer[newLength - 1 - suffix]
            ) {
                suffix++
            }
            prefix = front
            removedLength = oldLength - front - suffix
            bodyEnd = newLength - suffix
            if (removedLength == 0 && bodyEnd == prefix) return BufferCommit.NoChange
            // 改动窗口里的换行净增量：章末滚底靠它判断「是不是真的多了一行」，只数改动段。
            // 删除侧与插入侧并成一次走：两边都从 prefix 起，短的那段先走完再补剩下的一段。
            // 逐键时窗口通常只有一两个字，少一次循环进出，也少一次下标重算
            val removedEnd = prefix + removedLength
            val sharedEnd = minOf(removedEnd, bodyEnd)
            var position = prefix
            while (position < sharedEnd) {
                if (old[position] == '\n') newlineDelta -= 1
                if (buffer[position] == '\n') newlineDelta += 1
                position++
            }
            while (position < removedEnd) {
                if (old[position] == '\n') newlineDelta -= 1
                position++
            }
            while (position < bodyEnd) {
                if (buffer[position] == '\n') newlineDelta += 1
                position++
            }
            // 只有改动窗口这一段取成字符串：块模型与撤销记账都用它。
            // 逐键路径上这段代码每键都跑，先量好长度一次拷进定长数组，
            // 不走 buildString 那层可变缓冲——打字时窗口常常只有一个字符，
            // 那层缓冲的分配与扩容比这次拷贝本身还贵
            val insertedLength = bodyEnd - prefix
            inserted = if (insertedLength <= 0) {
                ""
            } else {
                val chars = CharArray(insertedLength)
                var copied = 0
                while (copied < insertedLength) {
                    chars[copied] = buffer[prefix + copied]
                    copied++
                }
                String(chars)
            }
        }
        val blockStart = document.startOf(index)
        val start = blockStart + prefix
        // 正文一改，跨块选区就作废：选区的整章偏移是旧正文上的坐标，留着会删错地方。
        // 本来没有选区就不写：同值赋值不走下游通知，但仍要过一遍锁与比较，
        // 而打字时绝大多数按键本来就没有选区
        if (_selection.value != null) _selection.value = null
        // 一次性粘进来几十万字：逐键路径会先把整段并进一块再当场切开，
        // 拼接、分裂、撤销各留一份副本，主线程要卡好几秒。改走分片导入，块模型逐帧变长
        if (inserted.length > STREAM_IMPORT_MIN_CHARS) {
            beginStreamImport(start = start, removed = removedLength, text = inserted)
            return BufferCommit(true, newlineDelta > 0)
        }
        committing = true
        try {
            // 块号与块内区间都已知：直接改这一块，不再按整章坐标在树状数组上反查块号
            val applied = document.replaceInBlock(index, prefix, removedLength, inserted)
            if (!applied && !document.replace(start, removedLength, inserted, normalize = false)) {
                // 坐标对不上（整块被外部替换过）：按整块原位替换一次
                val whole = StringBuilder(oldLength + inserted.length)
                    .append(old, 0, prefix)
                    .append(inserted)
                    .append(old, prefix + removedLength, oldLength)
                    .toString()
                document.replace(blockStart, old.length, whole)
            }
        } finally {
            committing = false
        }
        // 撤销记账：插入与删除都记成一次区间替换，撤销即反向替换。
        // 插入时被替换的字符数为零直接复用空串，省掉一次长度为 0 的 substring 分配；
        // 票据命中时那段被删原文它已经截好了，同样不必再切一次
        val removedText = when {
            removedLength <= 0 -> ""
            ticketed -> editTickets.removedText
            else -> old.substring(prefix, prefix + removedLength)
        }
        pushUndo(
            start = start,
            // 撤销后光标落在改动区右侧：删掉的字要重新出现在光标左边，而不是右边
            caretBefore = start + removedLength,
            caretAfter = start + inserted.length,
            removedText = removedText,
            inserted = inserted,
        )
        // 活动块写超上限就地切一刀：逐键路径上不能自动分裂（块边界一动，缓冲坐标就和
        // 块模型对不上），于是连着写一段时块会一路变长，而每键的整块排版、显示变换扫描、
        // 字数比对、光标换算全都按块长走——手感就是越写越沉。这里把上限补回来：
        // 切点挑在光标一侧，缓冲只裁掉切出去的那一截；一次粘进一大段则整体整理到位
        splitOverlongActiveBlock(index, inserted.length, start + inserted.length)
        // 字数只在真的变了才写：逐键路径上这两条 StateFlow 每键都会走一遍，
        // 同值时跳过赋值的锁与通知，正文没变长度的按键（等长替换、删字后补字）尤其多
        val words = document.totalWords
        if (_wordCount.value != words) _wordCount.value = words
        val chars = document.totalChars
        if (_totalChars.value != chars) _totalChars.value = chars
        scheduleAutoSave()
        // 查找面板没展开时正文变化不需要任何全文检索；展开时也去抖
        if (findPanelVisible) scheduleMatchRefresh()
        return BufferCommit(true, newlineDelta > 0)
    }

    /**
     * 活动块写超上限就地切开，把光标所在的那一半留在输入框里。
     *
     * 逐键路径上块不自动分裂：块边界一动，输入框缓冲里的坐标就和块模型对不上，
     * 光标、选区、撤销区间全部要跟着换算。代价是连着写一段时活动块会一路变长，
     * 而每键的整块排版（含显示变换插入缩进与空行后的重排）、整块着色扫描、
     * 块模型前后缀比对、光标插入点换算，全都按块长走——写得越久越沉。
     *
     * 这里把上限补回来：切点永远挑在光标的一侧，切完只把缓冲裁掉切出去的那一截，
     * 另一半当场成为新块，正文一个字都没改，因此撤销栈不用动。
     *
     * 光标停在块尾（连着往后写就是这种情形）时只切左侧，而且切出去的**前半段必须插到
     * 原块前面**：光标所在的正文本来就在后半段里，后半段继续挂在原块上、缓冲裁掉前半段，
     * 光标才停在原地。反过来让前半段留在原块上，缓冲裁掉尾部之后，光标后面那段正文
     * 就会跑到光标前面，屏幕上就是「后面几段重复一遍、前面几段不见了」。
     *
     * 5.13.170 起这一刀不再重灌缓冲：裁完之后先核对缓冲与新块正文是否逐字一致
     * （只差块尾那个被吃掉的换行不算差异），一致就把同一份 [TextFieldState] 原地留着——
     * 缓冲对象、输入法会话、组合态、焦点全都不断，再配合 [BlockDocument.uid] 的稳定身份，
     * 切一刀在实机上就是「列表里多了一条边界」，看不见。原来这里要推进 seed 重灌一代，
     * 那才是切分不能太密的真正原因，因此 5.13.170 先把这一档压到 [BLOCK_MAX_CHARS] 齐平，
     * 5.13.171 再从 128 收到 [ACTIVE_BLOCK_MAX_CHARS] 的 96：每键的整块拷贝、整块扫描、
     * 整块重排与光标插入点换算一起再降四分之一，切刀间隔相应从 128 字缩到 96 字，
     * 而切刀本身已经被上一版做成「列表里多一条边界」，密一点不换手感。
     * 核对不过（代理对边界、顺序键重编号这类少见情形）才退回重灌，行为与旧版一致。
     *
     * 一次粘进一大段则不走这条逐刀路径：几十刀下来每刀都要重算前缀和、改一次缓冲，
     * 不如让块模型一次整理到位，再按插入末尾重新定位光标（见 [adoptSplittedBlocks]）。
     *
     * 阈值用的是活动块自己那一档 [ACTIVE_BLOCK_MAX_CHARS]：历史块排版一次就停在缓存里，
     * 活动块却要每键排一次，它的长度就是每键那次整块排版与着色扫描的量。
     */
    private fun splitOverlongActiveBlock(index: Int, insertedLength: Int = 0, insertEnd: Int = -1) {
        // 只切当前活动块：别的块没有输入框缓冲，也就没有「裁掉切出去那一截」这回事
        if (index != _activeIndex.value) return
        val state = activeBuffer ?: return
        if (index < 0 || index >= document.blockCount) return
        if (insertedLength > ACTIVE_BLOCK_MAX_CHARS && insertEnd >= 0) {
            if (adoptSplittedBlocks(index, insertEnd)) return
        }
        var current = index
        var rounds = 0
        // 裁完缓冲还与块正文逐字一致吗：一致就不用重灌，输入框整代留着
        var bufferSynced = true
        while (rounds < ACTIVE_SPLIT_ROUNDS) {
            val text = document.textAt(current)
            val length = text.length
            // 上限按活动块单独的一档算：切完回落到目标块长附近，每键的整块排版就重新有上界
            if (length <= ACTIVE_BLOCK_MAX_CHARS) break
            val bufferLength = state.text.length
            if (bufferLength <= BLOCK_MIN_CHARS) break
            val caret = state.selection.end.coerceIn(0, bufferLength)
            // 光标右边还够一整段就从右侧切：缓冲只截尾，光标原地不动，画面最稳；
            // 光标已经在块尾就从左侧切，把光标前面那一段切出去
            val fromLeft = bufferLength - caret < BLOCK_MIN_CHARS
            val cut = if (fromLeft) {
                cutBeforeCaret(text, caret)
            } else {
                cutAfterCaret(text, caret, bufferLength)
            }
            if (cut <= 0 || cut >= length) break
            val applied = document.splitActiveAt(current, cut, keepTail = fromLeft)
            if (applied <= 0) break
            if (fromLeft) {
                // 光标所在的后半段继续当活动块：原块下标后移一位，缓冲只裁掉切出去的前半段
                state.edit {
                    replace(0, applied.coerceAtMost(this.length), "")
                    selection = TextRange((caret - applied).coerceIn(0, this.length))
                }
                current += 1
                _activeIndex.value = current
                val moved = state.selection.end
                _caret.value = BlockCursor(current, moved)
                _pendingCaret.value = moved
                // 裁完这一份缓冲就是新块正文的话，整代输入框可以原地留着：
                // 不推进 seed、不补焦点，输入法会话与组合态都不必重来
                bufferSynced = bufferSynced && bufferMatchesBlock(state.text, current)
            } else {
                // 光标左侧原地不动，右侧那截已经是新块：缓冲只把切点之后裁掉
                state.edit {
                    val from = applied.coerceAtMost(this.length)
                    if (from < this.length) replace(from, this.length, "")
                }
                bufferSynced = bufferSynced && bufferMatchesBlock(state.text, current)
            }
            rounds++
        }
        if (rounds == 0) return
        if (!bufferSynced) {
            // 缓冲与块正文对不上：只能按新正文重灌一代，焦点跟着补回来
            _activeSeed.value += 1
            _pendingFocus.value = true
        }
        // 块列表多了一条边界：新块要立刻出现在列表里，它后面各块的下标整体后移一位
        _blockCount.value = document.blockCount
        _blocksVersion.value += 1
    }

    /**
     * 这份缓冲是不是已经就是块 [index] 的正文（块尾那个被显示口径吃掉的换行不算差异）。
     *
     * 切刀裁完缓冲之后用它决定还要不要重灌：一致就说明这一刀只是把正文切成了两块，
     * 输入框里那串字一个字都没变，那么输入框对象、输入法会话、组合态、焦点都可以原地留着，
     * 切分在实机上就退化成「列表里多了一条边界」。核对只有一两百个字符、一档切一次，
     * 比重建一整套输入框（清空缓冲、重新灌文本、再补一次焦点）便宜得多。
     */
    private fun bufferMatchesBlock(buffer: CharSequence, index: Int): Boolean {
        if (index < 0 || index >= document.blockCount) return false
        val text = document.textAt(index)
        val end = if (trimsTailNewline(index) && text.endsWith("\n")) text.length - 1 else text.length
        if (buffer.length != end) return false
        var position = 0
        while (position < end) {
            if (buffer[position] != text[position]) return false
            position++
        }
        return true
    }

    /**
     * 光标在块尾一侧的切点：优先落在最近一个段落边界之后。
     *
     * 切在换行之后，两块各自从新段落开始排，不会在段中间硬切出一行「续接段首」再加缩进；
     * 段落本身长过上限、或者整块压根没有换行，就退回按目标块长硬切，切出去的量仍有上界。
     */
    private fun cutBeforeCaret(text: String, caret: Int): Int {
        val limit = caret.coerceAtMost(text.length)
        val floor = (limit - ACTIVE_BLOCK_MAX_CHARS).coerceAtLeast(BLOCK_MIN_CHARS)
        var scan = limit
        while (scan > floor) {
            if (text[scan - 1] == '\n') return scan
            scan--
        }
        return (limit - BLOCK_TARGET_CHARS).coerceAtLeast(BLOCK_MIN_CHARS)
    }

    /** 光标右侧还有正文时的切点：同样优先落在段落边界之后，否则按目标块长切。 */
    private fun cutAfterCaret(text: String, caret: Int, bufferLength: Int): Int {
        var target = caret + BLOCK_TARGET_CHARS
        if (target > bufferLength) target = bufferLength
        var scan = target
        while (scan > caret + BLOCK_MIN_CHARS && text[scan - 1] != '\n') scan--
        return if (scan > caret + BLOCK_MIN_CHARS) scan else target
    }

    /**
     * 大段插入之后：块模型一次切到目标块长，再按插入末尾重新定位活动块与光标。
     *
     * 返回 false 表示块本来就没超限、什么都没动（那就照旧走逐刀路径）。
     */
    private fun adoptSplittedBlocks(index: Int, insertEnd: Int): Boolean {
        if (!document.splitOversizedAt(index)) return false
        val offset = insertEnd.coerceIn(0, document.totalChars)
        val at = document.indexOf(offset)
        val length = document.textAt(at).length
        val local = (offset - document.startOf(at)).coerceIn(0, length)
        _activeIndex.value = at
        _pendingCaret.value = local
        _caret.value = BlockCursor(at, local)
        // 缓冲换一代重灌：旧缓冲里还是粘贴进来的整段原文，与新块边界已经对不上
        _activeSeed.value += 1
        _pendingFocus.value = true
        _scrollNonce.value += 1
        _blockCount.value = document.blockCount
        _blocksVersion.value += 1
        return true
    }

    // ---- 跨块选择与整段操作 ----

    /**
     * 长按某一块：建立跨块选区。
     *
     * 没有选区时选中这一整块；已有选区时把这一块并进去（按块边界取并集），
     * 于是连续长按几块就能一次选中一大段，不必靠拖动手柄跨越几千个块。
     */
    fun selectBlock(pos: Long) {
        if (!loaded || importing) return
        syncActive()
        val index = document.indexOfPos(pos)
        if (index < 0) return
        val start = document.startOf(index)
        val end = start + document.textAt(index).length
        val current = _selection.value
        _selection.value = if (current == null) {
            BlockSelection(start, end)
        } else {
            BlockSelection(minOf(current.start, start), maxOf(current.end, end))
        }
    }

    /** 选中整章：千万字也只落一条区间，此刻不复制任何正文。 */
    fun selectWholeChapter() {
        if (!loaded || importing) return
        syncActive()
        val total = document.totalChars
        _selection.value = if (total <= 0) null else BlockSelection(0, total)
    }

    /** 清掉选区，正文不动。 */
    fun clearSelection() {
        _selection.value = null
    }

    /** 选区覆盖了几块，界面提示用。 */
    fun selectedBlockCount(): Int {
        val sel = _selection.value ?: return 0
        if (sel.length <= 0) return 0
        val first = document.indexOf(sel.start.coerceIn(0, document.totalChars))
        val last = document.indexOf((sel.end - 1).coerceIn(0, document.totalChars))
        return (last - first + 1).coerceAtLeast(0)
    }

    /** 块 [index] 是否整块落在选区内：界面据此给整块加底色。 */
    fun isBlockSelected(index: Int): Boolean {
        val sel = _selection.value ?: return false
        val start = document.startOf(index)
        val end = start + document.textAt(index).length
        return end > start && start >= sel.start && end <= sel.end
    }

    /**
     * 选区文本：超过单次上限返回 null。
     *
     * 整章级选区复制会当场拼出一份完整正文，和「日常编辑不拼整章」这条边界冲突，
     * 所以单次复制留个上限，超了就提示缩小范围，而不是把内存顶爆。
     */
    fun selectionText(): String? {
        val sel = _selection.value ?: return null
        if (sel.length <= 0 || sel.length > SELECTION_TEXT_LIMIT) return null
        val start = sel.start.coerceIn(0, document.totalChars)
        val end = sel.end.coerceIn(start, document.totalChars)
        if (end <= start) return null
        return document.region(start, end)
    }

    /** 选区是否大到不能一次复制或剪切。 */
    fun selectionTooLong(): Boolean = (_selection.value?.length ?: 0) > SELECTION_TEXT_LIMIT

    /**
     * 删除选区整段正文，返回删掉的字数，-1 表示没有选区或模型没跟上。
     *
     * 不进撤销栈：一条撤销记录要为剪掉的整段留一份反向文本，千万字级直接爆内存。
     */
    fun deleteSelection(): Int {
        // 先把缓冲收干净再读选区：缓冲若真带来改动，整章坐标会平移，旧区间就删偏了
        syncActive()
        val sel = _selection.value ?: return -1
        if (sel.length <= 0) return -1
        val start = sel.start.coerceIn(0, document.totalChars)
        val end = sel.end.coerceIn(start, document.totalChars)
        _selection.value = null
        if (end <= start) return -1
        if (!document.replace(start, end - start, "")) {
            document.splitOversized()
            return -1
        }
        undoStack.clear()
        redoStack.clear()
        syncUndoFlags()
        finishDocumentEdit(start)
        return end - start
    }

    // ---- 粘贴分片导入 ----

    /**
     * 一次性插入超长正文（粘贴整章、导入大段素材）的分片导入。
     *
     * 先把插入点对齐到块边界、拿到右侧槽位块，再在协程里按块长切片：
     * 每帧把一批新块挂到槽位之前，帧末统一重算前缀和、刷新块数与字数。
     * 原有块的正文顺序一个字节都没动，写到哪就在哪，界面能看着文字一段段长出来，
     * 主线程每帧只做一次 O(块数) 的重算。
     */
    private fun beginStreamImport(start: Int, removed: Int, text: String) {
        importJob?.cancel()
        committing = true
        val cleared = try {
            removed <= 0 || document.replace(start, removed, "", normalize = false)
        } finally {
            committing = false
        }
        if (!cleared) {
            // 旧内容没删干净：坐标和块模型对不上，退回整章路径，宁可卡一下也不能写乱正文
            if (document.replace(start, removed, text)) {
                finishDocumentEdit(start + text.length)
            }
            return
        }
        val right = document.openSplice(start)
        if (right < 0) {
            // 块模型还没装载：退回整块原位替换，宁可卡一下也不能丢字
            if (document.replace(start, 0, text)) finishDocumentEdit(start + text.length)
            return
        }
        importing = true
        _selection.value = null
        // 这一笔不进撤销栈：一条反向记录要背着整段原文
        undoStack.clear()
        redoStack.clear()
        syncUndoFlags()
        _importProgress.value = 0
        _activeIndex.value = right.coerceIn(0, (document.blockCount - 1).coerceAtLeast(0))
        _pendingCaret.value = 0
        _caret.value = BlockCursor(_activeIndex.value, 0)
        _blockCount.value = document.blockCount
        _totalChars.value = document.totalChars
        _wordCount.value = document.totalWords
        // 立刻换一代缓冲：粘贴进来的那一大段还留在旧输入框里，不换掉会与块模型对不上
        _activeSeed.value += 1
        _blocksVersion.value += 1
        importJob = viewModelScope.launch {
            var cursor = 0
            var slot = right
            var frameIndex = 0
            val total = text.length
            try {
                while (cursor < total) {
                    var frameChars = 0
                    while (cursor < total && frameChars < IMPORT_FRAME_CHARS) {
                        val end = pieceEnd(text, cursor)
                        if (end <= cursor) {
                            cursor = total
                            break
                        }
                        val piece = text.substring(cursor, end)
                        val at = document.insertPiece(slot, piece)
                        if (at < 0) {
                            cursor = total
                            break
                        }
                        slot = at + 1
                        frameChars += piece.length
                        cursor = end
                    }
                    document.recomputeNow()
                    // 槽位块下标随插入整体后移，活动块跟着走，缓冲与块文本始终一致；
                    // 已经插到章尾时槽位不再对应任何块，光标落在最后一块的末尾
                    val frameBlocks = document.blockCount
                    val atEnd = slot >= frameBlocks
                    val active = if (atEnd) (frameBlocks - 1).coerceAtLeast(0) else slot
                    val caret = if (atEnd) document.textAt(active).length else 0
                    _activeIndex.value = active
                    _pendingCaret.value = caret
                    _caret.value = BlockCursor(active, caret)
                    _activeSeed.value += 1
                    _blockCount.value = frameBlocks
                    _totalChars.value = document.totalChars
                    _wordCount.value = document.totalWords
                    _blocksVersion.value += 1
                    _scrollNonce.value += 1
                    _importProgress.value = ((cursor.toLong() * 100L) / total).toInt().coerceIn(0, 100)
                    // 边导边存：几百万字要导好几秒，中途被杀进程也只丢最后这一小段
                    if (frameIndex % 8 == 0) scheduleAutoSave()
                    frameIndex++
                    yield()
                }
            } finally {
                importing = false
                _importProgress.value = null
                // 光标落到插入内容的末尾：槽位块的开头就是这一段的结束；
                // 插到章尾时槽位已经在最后一块之后，直接落整章末尾
                val tail = if (slot >= document.blockCount) {
                    document.totalChars
                } else {
                    document.startOf(slot)
                }
                reseatActive(tail)
                scheduleAutoSave()
            }
        }
    }

    /** 从 [from] 起切一片：约一块长，优先切在换行之后，绝不切开代理对。 */
    private fun pieceEnd(text: String, from: Int): Int {
        val limit = from + BLOCK_TARGET_CHARS
        if (limit >= text.length) return text.length
        val floor = from + BLOCK_MIN_CHARS
        var scan = limit
        while (scan > floor && text[scan] != '\n') scan--
        var end = if (scan > floor) scan + 1 else limit
        if (end < text.length && Character.isLowSurrogate(text[end])) end++
        return end.coerceAtMost(text.length)
    }

    // ---- 撤销重做 ----

    private fun pushUndo(
        start: Int,
        caretBefore: Int,
        caretAfter: Int,
        removedText: String,
        inserted: String,
    ) {
        val now = System.currentTimeMillis()
        val last = undoStack.lastOrNull()
        // 连着敲字并成一步撤销：撤销不会一个字一个字往回蹦。
        // 攒到上限就另起一条，撤销粒度也正好落在一句话到一段话的量级。
        // 这里是逐键路径，连打时九成以上的按键都并进上一条：能并就地并，
        // 不再先造一个撤销单元的壳、再清一次空的 redo 栈、再把两个没变的标志写一遍
        val merged = last != null &&
            now - lastUndoAt <= UNDO_MERGE_MS &&
            last.insertedLength + last.removedLength < UNDO_MERGE_MAX_CHARS &&
            mergeInto(
                last = last,
                start = start,
                caretAfter = caretAfter,
                removedText = removedText,
                inserted = inserted,
            )
        if (merged) {
            lastUndoAt = now
            return
        }
        undoStack.add(
            UndoEntry(
                start = start,
                caretBefore = caretBefore,
                caretAfter = caretAfter,
            ).apply { setText(removedText, inserted) },
        )
        if (undoStack.size > UNDO_LIMIT) undoStack.removeAt(0)
        lastUndoAt = now
        // 新起一条才需要作废重做栈与刷新两个标志：并进上一条时两者都没变
        if (redoStack.isNotEmpty()) redoStack.clear()
        syncUndoFlags()
    }

    /**
     * 把这一次改动并进上一次的撤销记录，就地扩展栈顶那一条。
     *
     * 只并纯插入与纯删除两类，且改动点必须紧挨着上一次：打一句话是一步撤销，
     * 连着按几次退格也是一步撤销。整块粘贴、替换这种大改动各自独立成步。
     *
     * 合并就地做、只往后追加（退格是最左侧加一段），不再每键新建一条记录，
     * 也不必把已经攒下的那一段重拼一遍——原来是 O(累计长度) 的拷贝落在每个按键上。
     */
    private fun mergeInto(
        last: UndoEntry,
        start: Int,
        caretAfter: Int,
        removedText: String,
        inserted: String,
    ): Boolean {
        // 纯插入：接着上一次的末尾继续往后长
        if (last.removedLength == 0 && removedText.isEmpty() &&
            start == last.start + last.insertedLength
        ) {
            last.appendInserted(inserted)
            last.caretAfter = caretAfter
            return true
        }
        // 连续退格：删除点一路往回退
        if (last.insertedLength == 0 && inserted.isEmpty() &&
            start + removedText.length == last.start
        ) {
            last.prependRemoved(removedText)
            last.start = start
            last.caretBefore = start + last.removedLength
            last.caretAfter = caretAfter
            return true
        }
        return false
    }

    private fun syncUndoFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun undo() {
        if (importing) return
        if (undoStack.isEmpty()) return
        syncActive()
        val entry = undoStack.removeAt(undoStack.lastIndex)
        redoStack.add(entry)
        applyUndoEntry(entry, reverse = true)
        syncUndoFlags()
    }

    fun redo() {
        if (importing) return
        if (redoStack.isEmpty()) return
        syncActive()
        val entry = redoStack.removeAt(redoStack.lastIndex)
        undoStack.add(entry)
        applyUndoEntry(entry, reverse = false)
        syncUndoFlags()
    }

    /** 按撤销单元反向替换正文，并把单活输入框挪到改动处。 */
    private fun applyUndoEntry(entry: UndoEntry, reverse: Boolean) {
        // 合并过的记录要现拼一次字符串，这里只取一次，避免 reverse 两边各拼一遍
        val entryRemoved = entry.removed
        val entryInserted = entry.inserted
        val removed = if (reverse) entryInserted else entryRemoved
        val inserted = if (reverse) entryRemoved else entryInserted
        val caret = if (reverse) entry.caretBefore else entry.caretAfter
        if (!document.replace(entry.start, removed.length, inserted)) {
            // 块模型彻底跟不上：按当前可见文本整章重建，避免撤销把正文写丢
            document.reset(captureText())
        }
        finishDocumentEdit(caret)
    }

    /**
     * 整章范围改写之后的统一收尾：字数、块数、块版本、单活输入框位置一次对齐。
     *
     * 整理段落、替换全部、撤销重做这类整章级改动都走这里，改动本身直接落在块模型上，
     * 不再有一份「整章文本」需要和模型互相同步。
     */
    private fun finishDocumentEdit(globalCaret: Int) {
        _wordCount.value = document.totalWords
        // 整章级改动后旧选区的坐标已不可信，统一作废，避免按旧区间复制/删除
        _selection.value = null
        // 超长块的切分放在 reseatActive 里做：那里切完会按偏移重新定位，
        // 块下标不会因为前面块被切开而错位。整章级改动可能写长任意一块，这里要求全章扫一遍
        reseatActive(globalCaret, fullScan = true)
        scheduleAutoSave()
        if (findPanelVisible) scheduleMatchRefresh()
    }

    /** 把单活输入框挪到整章偏移 [globalCaret] 处，并按该块最新文本重建缓冲。 */
    private fun reseatActive(globalCaret: Int, fullScan: Boolean = false) {
        val total = document.totalChars
        val target = globalCaret.coerceIn(0, total)
        // 离开一块时把写超长的块切回目标块长。切分只挪块边界、不改一个字的正文，
        // 但要放在定位之前：前面的块被切开后，目标块的下标会整体平移
        if (fullScan) {
            // 整章级收尾（整理段落、替换全部、撤销重做、删选区）：哪一块都可能被写长
            document.splitOversized(except = -1)
        } else {
            // 常规换块：逐键编辑只可能把刚离开的那一块写长，只看它一块就够，
            // 不必每次点一下别的块都把全章块长扫一遍
            document.splitOversizedAt(_activeIndex.value)
        }
        val index = document.indexOf(target)
        val text = document.textAt(index)
        _activeIndex.value = index
        _pendingCaret.value = (target - document.startOf(index)).coerceIn(0, text.length)
        _activeSeed.value += 1
        _caret.value = BlockCursor(index, _pendingCaret.value)
        _scrollNonce.value += 1
        // 换块这一步不走按键路径，正好一次把块数、块版本对齐：
        // 撤销、跨块合并、整章改写都可能在不改块数的情况下换掉别的块的文本，
        // 版本不加，列表里那些块会继续显示旧文本
        _blockCount.value = document.blockCount
        _totalChars.value = document.totalChars
        _blocksVersion.value += 1
        _pendingFocus.value = true
    }

    /** 整章可见文本：只给导出、复制全部、退出回传这类一次性场景用。 */
    fun captureText(): String {
        syncActive()
        return document.snapshotText()
    }

    /**
     * 导出：在主线程拍一份块文本引用，再在 IO 线程写出去。
     *
     * 块模型只在主线程被读写，导出线程只碰这份引用；不拼整章字符串，
     * 千万字章节导出也不额外占一整份正文的内存。
     */
    suspend fun exportBlocks(write: (List<String>) -> Unit) {
        // 导入中途块数每帧都在变，此时导出只会拿到半章
        if (importing) return
        syncActive()
        val texts = ArrayList<String>(document.blockCount)
        for (index in 0 until document.blockCount) texts.add(document.textAt(index))
        withContext(Dispatchers.IO) { write(texts) }
    }

    /** 第 [index] 块在整章里的起始偏移：滚动条按字数定位要用。 */
    fun charStartOf(index: Int): Int = document.startOf(index)

    /** 整章进度（0..1）落在第几块上：点按或拖动滚动条时按它定位。 */
    fun blockIndexAtFraction(fraction: Float): Int {
        if (document.blockCount == 0) return 0
        val target = (document.totalChars * fraction.coerceIn(0f, 1f)).toInt()
        return document.indexOf(target.coerceIn(0, (document.totalChars - 1).coerceAtLeast(0)))
    }

    /** 当前光标在整章里的偏移，退出时按它记位置。 */
    fun globalCursor(): Int {
        val cursor = _caret.value
        return document.startOf(cursor.block) + cursor.offset
    }

    // ---- 插入符号与人名 ----

    /** 把单活输入框挪到指定字符位置，列表会自动把该块滚进视野。 */
    fun jumpToOffset(offset: Int) {
        if (!loaded) return
        syncActive()
        reseatActive(offset)
    }

    /** 从取名面板插入一个人名到光标处，有选区时替换选区。 */
    fun insertName(name: String) {
        if (name.isBlank()) return
        val state = activeBuffer ?: return
        val sel = state.selection
        val length = state.text.length
        val start = minOf(sel.start, sel.end).coerceIn(0, length)
        val end = maxOf(sel.start, sel.end).coerceIn(0, length)
        state.edit {
            replace(start, end, name)
            selection = TextRange(start + name.length)
        }
    }

    /** 从符号栏插入符号：成对符号把光标放在中间，有选区时包裹选区。 */
    fun insertSymbol(symbol: EditorSymbol) {
        if (importing) return
        val state = activeBuffer ?: return
        val source = state.text
        val sel = state.selection
        val start = minOf(sel.start, sel.end).coerceIn(0, source.length)
        val end = maxOf(sel.start, sel.end).coerceIn(0, source.length)
        val insertion = EditorSymbols.insertionFor(
            symbol = symbol,
            source = source,
            selectionStart = start,
            selectionEnd = end,
        )
        state.edit {
            replace(start, end, insertion.text)
            selection = TextRange(
                insertion.selectionStart.coerceIn(0, length),
                insertion.selectionEnd.coerceIn(0, length),
            )
        }
    }

    fun saveNow() {
        saveJob?.cancel()
        syncActive()
        // 一次性动作（退出编辑器、手动保存）：统计不等节流，当场与书架对齐
        viewModelScope.launch { persist(forceStats = true) }
    }

    /**
     * 按设置整理正文：忽略行内软换行，依据句末标点重新断段，光标停在整理前所在的同一句话。
     *
     * 千万字级别不整章拼串：按 [FORMAT_CHUNK_CHARS] 分片整理，片尾在段边界处切开
     * （[ParagraphFormatter.findSafeCut]），整理完立刻换进块模型，峰值内存只与片长有关。
     */
    fun formatParagraphs(settings: ParagraphFormatSettings): ParagraphFormatOutcome {
        // 分片导入还在往块模型里挂正文，此刻整章整理会与导入协程抢同一份块
        if (importing) return ParagraphFormatOutcome.Empty
        syncActive()
        if (document.totalChars == 0) return ParagraphFormatOutcome.Empty
        val caret = globalCursor()
        var position = 0
        var newCaret = caret
        var changed = false
        while (position < document.totalChars) {
            val total = document.totalChars
            val hardEnd = minOf(position + FORMAT_CHUNK_CHARS, total)
            val lookEnd = minOf(hardEnd + FORMAT_LOOKAHEAD_CHARS, total)
            val slice = document.region(position, lookEnd)
            if (slice.isEmpty()) break
            // 片尾切在段边界上：同一段被拆到两片会各自整理，拼接处凭空多出一次断行
            val cut = if (lookEnd >= total) {
                slice.length
            } else {
                ParagraphFormatter.findSafeCut(slice, FORMAT_CHUNK_MIN_CHARS, hardEnd - position, settings.breakMarks)
            }
            val piece = if (cut >= slice.length) slice else slice.substring(0, cut)
            val localCaret = if (caret in position..(position + piece.length)) caret - position else -1
            val output: ParagraphFormatOutput = ParagraphFormatter.format(
                source = piece,
                caret = if (localCaret >= 0) localCaret else 0,
                breakMarks = settings.breakMarks,
                indent = settings.indent,
                // 段间空行由显示层插入（跟段首缩进一样删不掉），正文里不再物理写空行。
                blankLine = false,
            )
            // 非首片补一个分隔换行：片首的软换行被整理吞掉，不补两片会粘成一段
            val prefix = if (position > 0) "\n" else ""
            val target = prefix + output.text
            if (target != piece) {
                if (!document.replace(position, piece.length, target, normalize = false)) {
                    // 块模型与原文对不上：退回整章一次整理，保证结果一致
                    return formatParagraphsWhole(settings)
                }
                changed = true
                if (localCaret >= 0) newCaret = position + prefix.length + output.cursor
            }
            position += target.length
        }
        if (!changed) return ParagraphFormatOutcome.Unchanged
        undoStack.clear()
        redoStack.clear()
        syncUndoFlags()
        finishDocumentEdit(newCaret)
        return ParagraphFormatOutcome.Applied
    }

    /** 分片整理的保底路径：整章一次整理，只在块模型与原文对不上时走。 */
    private fun formatParagraphsWhole(settings: ParagraphFormatSettings): ParagraphFormatOutcome {
        val current = document.snapshotText()
        if (current.isEmpty()) return ParagraphFormatOutcome.Empty
        val output = ParagraphFormatter.format(
            source = current,
            caret = globalCursor(),
            breakMarks = settings.breakMarks,
            indent = settings.indent,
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
        // 正在后台检索的那一次也要停：关掉面板后它的结果没人要，还会白扫一遍整章
        matchCompute?.cancel()
        if (visible) {
            refreshMatches()
        } else {
            _matches.value = FindMatches.Empty
            _activeMatchIndex.value = -1
        }
    }

    /** 去抖刷新命中：连打时只按最后一次文本检索一遍。 */
    private fun scheduleMatchRefresh() {
        // 查询词为空时整章检索是个空操作：面板刚开、或用户把输入框清空，都不该为此推世代号、
        // 起协程再等 200ms 空跑一遍。命中表在这里就地清掉，与 refreshMatches 的空查询分支一致。
        if (_findQuery.value.isEmpty()) {
            matchCompute?.cancel()
            if (_matches.value.matches.isNotEmpty()) _matches.value = FindMatches.Empty
            if (_activeMatchIndex.value != -1) _activeMatchIndex.value = -1
            return
        }
        // 与自动保存同一套做法：不每键 cancel + 新建协程，常驻一发按世代号续期
        matchTick += 1
        if (matchJob?.isActive == true) return
        matchJob = viewModelScope.launch {
            var seen = matchTick
            while (true) {
                delay(MATCH_REFRESH_DELAY_MS)
                if (seen != matchTick) {
                    seen = matchTick
                    continue
                }
                break
            }
            refreshMatches()
        }
    }

    /**
     * 刷新命中列表。
     *
     * 千万字级别不拼整章字符串：正文按 [FIND_CHUNK_CHARS] 切片，片与片之间留出
     * `query.length - 1` 的重叠区（跨片的命中不会漏），各片在后台线程并行检索。
     * 主线程只负责拍片与收结果，输入法不受影响。
     */
    fun refreshMatches() {
        val query = _findQuery.value
        if (query.isEmpty()) {
            matchCompute?.cancel()
            _matches.value = FindMatches.Empty
            _activeMatchIndex.value = -1
            return
        }
        val caseSensitive = _caseSensitive.value
        matchCompute?.cancel()
        matchCompute = viewModelScope.launch {
            val found = computeMatches(query, caseSensitive)
            _matches.value = found
            val current = _activeMatchIndex.value
            _activeMatchIndex.value = if (current in found.matches.indices) current else -1
        }
    }

    /** 分片并行检索整章：片只读主线程拍好的拷贝，后台线程互不干扰。 */
    private suspend fun computeMatches(query: String, caseSensitive: Boolean): FindMatches {
        val total = document.totalChars
        if (query.isEmpty() || total < query.length) return FindMatches.Empty
        // 主线程只把块正文的引用抄一份：块正文是不可变 String，抄引用只与块数有关
        // （七八万块也就一份指针数组），与字数无关。以前在主线程用 document.region()
        // 逐片拼字符串，千万字章刷新一次要在这条线程上拷十几兆字符，
        // 查找面板开着连续打字就跟着一顿一顿。切片本身交给后台，主线程连这片拷贝都不做。
        val blockCount = document.blockCount
        val parts = ArrayList<String>(blockCount)
        for (index in 0 until blockCount) parts.add(document.textAt(index))
        val overlap = (query.length - 1).coerceAtMost(FIND_OVERLAP_MAX)
        return withContext(Dispatchers.Default) {
            val chunks = splitFindChunks(parts, total, overlap)
            // 并发片数限死：千万字章刷新一次就是几十片，若每片各起一个协程，
            // Dispatchers.Default 的线程会被检索全部占满，连打时的排版与提交要排队等它们的
            // 时间片，实机表现就是「查找面板开着打字发涩」。留一半核给界面侧
            val permits = Semaphore(
                FIND_MAX_PARALLEL.coerceIn(1, chunks.size.coerceAtLeast(1)),
            )
            val results = chunks.map { chunk ->
                async {
                    permits.withPermit {
                        val hits = FindReplaceEngine.findInChunk(
                            text = chunk.text,
                            query = query,
                            caseSensitive = caseSensitive,
                            base = chunk.base,
                        )
                        // 片间重叠区只算一次：每片只负责起点落在本片范围内的命中
                        if (chunk.limit >= chunk.base + chunk.text.length) {
                            hits
                        } else {
                            hits.filter { it.start < chunk.limit }
                        }
                    }
                }
            }.awaitAll()
            val matches = ArrayList<FindMatch>()
            for (hits in results) {
                for (hit in hits) {
                    if (matches.size >= FindReplaceEngine.MAX_MATCHES) break
                    matches += hit
                }
                if (matches.size >= FindReplaceEngine.MAX_MATCHES) break
            }
            FindMatches(matches, matches.size >= FindReplaceEngine.MAX_MATCHES)
        }
    }

    /**
     * 把整章正文切成检索片，片尾再带 [overlap] 个字符，跨片的命中不会漏。
     *
     * 片内文本用块正文的引用拼成，不碰块模型，后台线程跑也安全；
     * 每片记下自己的整章起点与「本片负责的终点」，重叠区只算一次。
     */
    private fun splitFindChunks(parts: List<String>, total: Int, overlap: Int): List<FindChunk> {
        if (parts.isEmpty()) return emptyList()
        val chunks = ArrayList<FindChunk>(total / FIND_CHUNK_CHARS + 2)
        var partIndex = 0
        var partStart = 0
        var base = 0
        while (base < total) {
            val limit = minOf(base + FIND_CHUNK_CHARS, total)
            val scanEnd = minOf(limit + overlap, total)
            // 定位本片起点落在哪一块，跳过整块都在起点之前的块
            while (partIndex < parts.size && partStart + parts[partIndex].length <= base) {
                partStart += parts[partIndex].length
                partIndex++
            }
            val builder = StringBuilder(scanEnd - base)
            var index = partIndex
            var from = (base - partStart).coerceAtLeast(0)
            while (index < parts.size && base + builder.length < scanEnd) {
                val part = parts[index]
                val startInPart = from.coerceIn(0, part.length)
                val take = minOf(part.length - startInPart, scanEnd - (base + builder.length))
                if (take <= 0) {
                    // 空块、或这一块已经取完：跳过它继续。这里不能 break，否则这一片会被截短，
                    // 片尾那几个字的命中就漏了
                    index++
                    from = 0
                    continue
                }
                builder.append(part, startInPart, startInPart + take)
                index++
                from = 0
            }
            chunks.add(FindChunk(base, limit, builder.toString()))
            base = limit
        }
        return chunks
    }

    /** 一个检索片：正文、整章起点、本片负责的终点（不含）。 */
    private class FindChunk(val base: Int, val limit: Int, val text: String)

    /** 同步分片扫描整章，替换全部先拿它算命中表，不拼整章字符串。 */
    private fun scanMatches(query: String, caseSensitive: Boolean): FindMatches {
        val total = document.totalChars
        if (query.isEmpty() || total < query.length) return FindMatches.Empty
        val overlap = (query.length - 1).coerceAtMost(FIND_OVERLAP_MAX)
        val matches = ArrayList<FindMatch>()
        var truncated = false
        var start = 0
        while (start < total) {
            val end = minOf(start + FIND_CHUNK_CHARS, total)
            val scanEnd = minOf(end + overlap, total)
            val piece = document.region(start, scanEnd)
            val hits = FindReplaceEngine.findInChunk(piece, query, caseSensitive, start)
            for (hit in hits) {
                // 片间重叠区只算一次：每片只负责起点落在本片范围内的命中
                if (scanEnd > end && hit.start >= end) break
                matches += hit
                if (matches.size >= FindReplaceEngine.MAX_MATCHES) {
                    truncated = true
                    break
                }
            }
            if (truncated) break
            start = end
        }
        return FindMatches(matches, truncated)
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
        // 命中可能跨块，光标落到命中开头所在的那一块，高亮由显示变换按命中区间画
        jumpToOffset(match.start)
        _activeMatchIndex.value = index
        return match
    }

    /**
     * 程序化整章改写：一次换掉正文并把块模型对齐。
     *
     * 整理段落、替换全部这类操作本来就是整章级改写，直接重建块比逐块比对更省。
     */
    private fun replaceWholeText(text: String, caret: Int) {
        document.reset(text)
        // 整章换过一遍，旧选区上的整章坐标全部作废
        _selection.value = null
        undoStack.clear()
        redoStack.clear()
        syncUndoFlags()
        finishDocumentEdit(caret)
    }

    /** 替换当前选中的命中：只改命中所在的一两块，不再整章重建。 */
    fun replaceCurrent(replacement: String): Boolean {
        val match = activeMatch() ?: return false
        syncActive()
        if (!document.replace(match.start, match.end - match.start, replacement)) return false
        undoStack.clear()
        redoStack.clear()
        syncUndoFlags()
        _activeMatchIndex.value = -1
        finishDocumentEdit(match.start + replacement.length)
        refreshMatches()
        return true
    }

    /**
     * 替换全部命中，返回替换处数。
     *
     * 千万字级别不拼整章字符串、也不整章重建：命中按块分组，一块里的命中从后往前
     * 一次改完（后面的先改，前面的块内坐标不受影响），只脏受影响的块。
     * 命中跨块属于极少数情况，才退回整章改写。
     */
    fun replaceAll(replacement: String): Int {
        if (importing) return 0
        val query = _findQuery.value
        if (query.isEmpty()) return 0
        syncActive()
        val caseSensitive = _caseSensitive.value
        val found = scanMatches(query, caseSensitive)
        if (found.matches.isEmpty()) return 0
        var crossBlock = false
        for (match in found.matches) {
            val index = document.indexOf(match.start)
            if (match.end > document.startOf(index) + document.textAt(index).length) {
                crossBlock = true
                break
            }
        }
        if (crossBlock) {
            val replaced = FindReplaceEngine.replaceAll(
                text = document.snapshotText(),
                query = query,
                replacement = replacement,
                caseSensitive = caseSensitive,
                matches = found,
            ) ?: return 0
            replaceWholeText(replaced, 0)
            _activeMatchIndex.value = -1
            refreshMatches()
            return found.count
        }
        val edits = ArrayList<Pair<Int, String>>()
        var cursor = 0
        while (cursor < found.matches.size) {
            val index = document.indexOf(found.matches[cursor].start)
            val blockStart = document.startOf(index)
            var last = cursor
            while (last < found.matches.size && document.indexOf(found.matches[last].start) == index) {
                last++
            }
            val builder = StringBuilder(document.textAt(index))
            for (position in last - 1 downTo cursor) {
                val match = found.matches[position]
                builder.replace(match.start - blockStart, match.end - blockStart, replacement)
            }
            edits += index to builder.toString()
            cursor = last
        }
        if (document.rewriteBlocks(edits) == 0) return 0
        undoStack.clear()
        redoStack.clear()
        syncUndoFlags()
        _activeMatchIndex.value = -1
        finishDocumentEdit(0)
        refreshMatches()
        return found.count
    }

    // ---- 行级操作 ----

    /** 光标所在行的区间 `[行首, 行尾)`，行尾含换行符；空文档返回 0..0。 */
    private fun currentLine(): IntArray = document.lineBounds(globalCursor())

    /** 行级操作的共用出口：正文已按块改好，收尾与其它编辑路径一致。 */
    private fun finishLineEdit(globalCaret: Int) {
        undoStack.clear()
        redoStack.clear()
        syncUndoFlags()
        finishDocumentEdit(globalCaret)
        refreshMatches()
    }

    /** 选中光标所在整行：整行落在当前块内就给输入框设选区，跨块时退化为把光标挪到行首。 */
    fun selectCurrentLine(): Boolean {
        syncActive()
        val bounds = currentLine()
        val start = bounds[0]
        val end = bounds[1]
        if (end <= start || document.region(start, end).isBlank()) return false
        val index = document.indexOf(start)
        val state = activeBuffer
        if (state != null && index == _activeIndex.value) {
            // 块内坐标：整行两端减掉块起点，末尾换行在缓冲里可能已被吃掉，按缓冲长度收口
            val blockStart = document.startOf(index)
            val localStart = (start - blockStart).coerceIn(0, state.text.length)
            val localEnd = (end - blockStart).coerceIn(localStart, state.text.length)
            state.edit { selection = TextRange(localStart, localEnd) }
            _caret.value = BlockCursor(index, localEnd)
            return true
        }
        jumpToOffset(start)
        return true
    }

    /** 删除光标所在整行，光标落到删除位置。 */
    fun deleteCurrentLine(): Boolean {
        syncActive()
        val bounds = currentLine()
        val start = bounds[0]
        val end = bounds[1]
        if (end <= start || document.region(start, end).isBlank()) return false
        if (!document.replace(start, end - start, "")) return false
        finishLineEdit(start)
        return true
    }

    /** 整行上移或下移一行，已在首行或末行时返回 false。 */
    fun moveCurrentLine(up: Boolean): Boolean {
        syncActive()
        val caret = globalCursor()
        val bounds = currentLine()
        val start = bounds[0]
        val end = bounds[1]
        if (end <= start) return false
        val current = document.region(start, end)
        if (current.isBlank()) return false
        val offsetInLine = caret - start
        if (up) {
            if (start == 0) return false
            val previousBounds = document.lineBounds(start - 1)
            val previousStart = previousBounds[0]
            val previous = document.region(previousStart, start)
            // 末行没有行尾换行：交换时给当前行补一个，正文结尾不带换行的形态保持不变
            val merged = if (current.endsWith("\n")) {
                current + previous
            } else {
                current + "\n" + previous.dropLast(1)
            }
            if (!document.replace(previousStart, end - previousStart, merged)) return false
            finishLineEdit(previousStart + offsetInLine)
            return true
        }
        if (end >= document.totalChars) return false
        val nextBounds = document.lineBounds(end)
        val nextEnd = nextBounds[1]
        val nextLine = document.region(end, nextEnd)
        val nextHasBreak = nextLine.endsWith("\n")
        // 下一行是末行时它没有行尾换行，交换后要补一个，光标随之多偏移一位
        val merged = if (nextHasBreak) {
            nextLine + current
        } else {
            nextLine + "\n" + current.dropLast(1)
        }
        if (!document.replace(start, nextEnd - start, merged)) return false
        val shift = nextLine.length + if (nextHasBreak) 0 else 1
        finishLineEdit(start + shift + offsetInLine)
        return true
    }

    /** 恢复上次退出时的光标位置。 */
    fun restoreCursor(cursor: Int) {
        if (!loaded) return
        reseatActive(cursor)
    }

    // ---- 目录侧滑栏：作品信息、章节列表与手动排序 ----

    /** 侧滑目录顶部要显示的作品名与统计，直接读元信息表，不经过正文。 */
    val novel: StateFlow<NovelEntity?> = novelDao.observeById(novelId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    /**
     * 拖动排序期间对外的顺序覆盖。
     *
     * 落库要把整批 position 先写进负数临时区再写 0..n（绕开唯一索引），Room 的查询流在每一次
     * UPDATE 之后都会重新发射一版：那些「一半负数、一半旧值」的中间顺序会被逐帧推到侧滑栏上，
     * 表现出来就是列表边拖边抖、松手后又抽一下。这里在落库前先把目标顺序钉住，写完整对齐后
     * 再放开，对外只看到一次重排。
     */
    private val pendingOrderIds = MutableStateFlow<List<Long>?>(null)

    /** 侧滑目录里的章节列表：与创作台同源的查询，顺序即 position；排序进行中按目标顺序输出。 */
    val chapters: StateFlow<List<ChapterEntity>> =
        combine(chapterDao.observeByNovel(novelId), pendingOrderIds) { list, order ->
            if (order == null) {
                list
            } else {
                val byId = list.associateBy { it.id }
                val pinned = order.mapNotNull { byId[it] }
                // 排序之外新冒出来的章节（并发新增、从回收站恢复）补在后面，不能因为钉顺序丢行
                pinned + list.filter { it.id !in order }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    /**
     * 长按拖动后的落位：把第 fromIndex 章移动到 toIndex。
     *
     * 位置列有 `(novel_id, position)` 唯一索引，整批重排分两段写：
     * 先全部落到负数临时区，再落到 0..n，中途不会撞上还被占用的序号。
     * 只有拖动结束时写一次，拖动过程中不动数据库，避免列表边拖边闪。
     *
     * 位置落定后再按新顺序校正标题里的「第 N 章」序号：调换的是序号数字，
     * 不是章节正文，所以第 1 章挪到第 3 位就改叫「第 3 章」，正文原样留在自己身上。
     */
    fun moveChapter(fromIndex: Int, toIndex: Int) {
        val list = chapters.value
        if (fromIndex == toIndex) return
        if (fromIndex !in list.indices || toIndex !in list.indices) return
        val ordered = ArrayList<ChapterEntity>(list.size)
        ordered += list
        val moved = ordered.removeAt(fromIndex)
        ordered.add(toIndex, moved)
        val ids = ordered.map { it.id }
        val titles = ordered.map { it.title }
        viewModelScope.launch {
            // 先把目标顺序钉住，中间那些半负半正的落库快照就不会漏到界面上
            pendingOrderIds.value = ids
            val now = System.currentTimeMillis()
            var renamedCurrentTitle: String? = null
            try {
                writeMutex.withLock {
                    ids.forEachIndexed { index, id ->
                        chapterDao.updatePosition(id, ORDER_TEMP_BASE - index)
                    }
                    ids.forEachIndexed { index, id ->
                        chapterDao.updatePosition(id, index)
                    }
                    // 只改标题序号这一列：走 updateTitle，不整行 update，正文快照列不会被空串覆盖
                    ids.forEachIndexed { index, id ->
                        val renamed = ChapterTitleRule.renumberTitle(titles[index], index + 1)
                        if (renamed != null) {
                            chapterDao.updateTitle(id, renamed, now)
                            if (id == chapterId) renamedCurrentTitle = renamed
                        }
                    }
                }
                // 正在编辑的这一章若被改了序号，编辑器里的标题要跟着走，否则下次提交标题会把旧序号写回去
                renamedCurrentTitle?.let { applyRenamedTitle(it, now) }
                // 章节顺序/序号变了：结构性变动，统计不等节流，当场对齐
                refreshNovelStats(now, force = true)
            } finally {
                // 等到数据库里真的排成目标顺序再放开覆盖：直接放开有可能读到写入途中的旧快照。
                // 顺序对不上（并发删章等）时最多等 1.5 秒，超时也放开，不能让目录卡在覆盖态。
                withTimeoutOrNull(1_500L) {
                    chapterDao.observeByNovel(novelId).first { current ->
                        current.map { it.id } == ids
                    }
                }
                pendingOrderIds.value = null
            }
        }
    }

    /** 标题被外部改写（拖动排序后序号跟着位置变）时，同步章节元信息与编辑器里的标题状态。 */
    private fun applyRenamedTitle(title: String, now: Long) {
        _chapter.value = _chapter.value?.copy(title = title, updatedAt = now)
        if (titleState.text.toString() != title) {
            titleState.edit {
                replace(0, length, title)
                selection = TextRange(title.length)
            }
        }
        titleState.undoState.clearHistory()
    }

    /**
     * 目录里删除章节：与创作台一致，移入回收站而不是物理删除。
     *
     * 删完回调一次，由页面决定是切到别的章节还是新建一章，ViewModel 不碰导航。
     */
    fun deleteChapter(targetId: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            val current = chapterDao.findMetaIncludingDeleted(targetId)
            if (current == null || current.deletedAt != 0L) {
                onDeleted()
                return@launch
            }
            val now = System.currentTimeMillis()
            chapterDao.markDeleted(targetId, chapterDao.minPosition(novelId) - 1, now)
            // 删章直接改变章节数与全书字数：不等节流，当场对齐
            refreshNovelStats(now, force = true)
            onDeleted()
        }
    }

    // ---- 新建章节与标题 ----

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

    // ---- 保存 ----

    private fun scheduleAutoSave() {
        if (!document.hasDirty) {
            saveJob?.cancel()
            _saveState.value = SaveState.Saved
            return
        }
        // 逐键路径上这里每键都过一遍：值没变就不写，省掉一次锁与比较
        if (_saveState.value != SaveState.Pending) _saveState.value = SaveState.Pending
        // 每敲一个字都 cancel 一次旧任务再新建一个协程，是纯分配开销：一秒十次输入就是
        // 十个协程对象加上十次取消。这里改成一发常驻协程按世代号自己续期，
        // 打字期间只把世代号推进一格，停手 AUTO_SAVE_DELAY_MS 之后才真落盘
        saveTick += 1
        if (saveJob?.isActive == true) return
        saveJob = viewModelScope.launch {
            var seen = saveTick
            while (true) {
                delay(AUTO_SAVE_DELAY_MS)
                // 这段时间又敲了字：重新计时，语义仍是「停手 700ms 后落盘」
                if (seen != saveTick) {
                    seen = saveTick
                    continue
                }
                if (!document.hasDirty) break
                val before = saveTick
                persist()
                // 落盘期间没有新改动就收工：写失败留下的脏块不在后台死循环重试，
                // 等下一次真改动再触发，与 5.13.146 之前的行为一致
                if (before == saveTick) break
                // 落盘期间又敲了字：记下新的世代号，下一轮继续等
                seen = saveTick
            }
        }
    }

    private suspend fun persist(forceStats: Boolean = false) {
        // 保存一旦开始就不许被下一次自动保存取消：脏块已经取走，中途取消会把这批改动丢掉
        withContext(NonCancellable) {
            persistLocked(forceStats)
        }
    }

    /**
     * 保存正文：只写脏块，章节行只补字数与时间。
     *
     * 一次输入通常只脏一到两块，写库成本与章节总字数无关；块模型就是正文的唯一真相，
     * 这里不再有「整章文本 vs 模型」的核对，也就不会因为核对失败把改动整章重写一遍。
     */
    private suspend fun persistLocked(forceStats: Boolean = false) {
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
            // 落盘这件事整段放后台：以前只有「写脏块」那一笔在 IO 线程上，
            // 章节行的字数回写、写作日程累加、小说行对齐都留在主线程上同步跑。
            // 自动保存每 700ms 触发一次，打字正连着的那几帧就正好和按键抢同一条线程——
            // 一次是几次 SQL：查小说行、数一遍该书的章节数、再求一遍全书字数，
            // 章节攒到几十上百本时单是这几步就要几毫秒，实机上就是「连着打突然一顿」。
            // 现在主线程只剩块模型收发一批与界面状态两步，与数据库无关
            withContext(Dispatchers.IO) {
                blocks.persist(chapterId, batch)
                // 正文已经按块写好，章节行只补字数与时间，不再回写整章 content
                chapterDao.updateWordCount(chapterId, newWordCount, now)
                // 统计只累加净增字数：删改不扣减，撤销回退也不产生负数。
                val added = newWordCount - current.wordCount
                if (added > 0) {
                    runCatching { writingStatDao.addWords(WritingDay.keyOf(now), added, now) }
                }
                refreshNovelStats(now, forceStats)
            }
            // 写库期间又被改过的块重新标脏，下一轮自动保存接着写
            val pending = document.applyBatch(batch)
            _wordCount.value = newWordCount
            _chapter.value = current.copy(wordCount = newWordCount, updatedAt = now)
            _saveState.value = SaveState.Saved
            if (pending) scheduleAutoSave()
        }
    }

    /**
     * 小说行（章节数、全书字数）与书架对齐。
     *
     * 这三笔查询原来是每次自动保存都走一遍，可它们对齐的两个数在打字期间基本不动：
     * 章节数只在新章、删章、合并时变，全书字数每次只差刚敲的那几个字。
     * 现在按时间节流，自动保存时最多几秒对齐一次；退出编辑器、手动保存这类
     * 一次性动作仍强制对齐，书架上的数字不会留在旧值
     */
    private suspend fun refreshNovelStats(now: Long, force: Boolean) {
        if (!force && now - novelStatsAt < NOVEL_STATS_MIN_INTERVAL_MS) return
        novelStatsAt = now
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
        const val AUTO_SAVE_DELAY_MS = 700L
        const val TITLE_SAVE_DELAY_MS = 800L

        /**
         * 正文改动后重新检索的等待时长。
         *
         * 查找面板开着连打时，每个字都推进一次世代号：等待太短就等于一边打字一边
         * 整章重排检索，后台把核心吃满，实机表现是打字发涩。放长到 400ms 以后，
         * 打字过程基本只在停手或换气时才真正重扫一次
         */
        const val MATCH_REFRESH_DELAY_MS = 400L

        /** 撤销栈上限：一次写作会话里够用，也不让内存随按键无限涨。 */
        const val UNDO_LIMIT = 400

        /** 两次改动间隔在这以内才并成一步撤销：续写手速内算同一句话。 */
        const val UNDO_MERGE_MS = 600L

        /**
         * 小说行统计（章节数、全书字数）的最短对齐间隔。
         *
         * 这两笔是「数一遍该书的所有章节」和「把全书字数求和」，成本随本书章节数增长，
         * 而打字期间它们几乎不动。自动保存每 700ms 跑一次，按这个间隔最多几秒对齐一次，
         * 退出编辑器或手动保存时仍强制对齐
         */
        const val NOVEL_STATS_MIN_INTERVAL_MS = 3_000L

        /**
         * 一条撤销记录最多攒这么多字。
         *
         * 合并在按键路径上：每敲一个字都要把这条记录里的正文重新拼一遍，
         * 不设上限时越写越慢，而且一次撤销会把一整段几百字全吞掉。
         */
        const val UNDO_MERGE_MAX_CHARS = 512

        /**
         * 分片查找的单片字数：片多于一个时后台并行，主线程只负责拍片与收结果。
         *
         * 千万字章按 256K 切片是四十片，每片一次协程调度与结果合并，片开销占比偏高；
         * 放大到 512K 后片数减半，单核扫一片仍然只有毫秒级，总时长反而更短。
         */
        const val FIND_CHUNK_CHARS = 524_288

        /**
         * 分片查找的最大同时片数：只用一半核心，剩下的留给界面线程。
         *
         * 以前每片各起一个协程，几十片会把 Dispatchers.Default 的线程全占住，
         * 连打时的排版和提交只能排队等检索让出时间片
         */
        val FIND_MAX_PARALLEL = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

        /** 片间重叠上限：查询词很长时最多留这么多字符的重叠，跨片命中不漏。 */
        const val FIND_OVERLAP_MAX = 16_384

        /**
         * 拖动排序的临时位置区基准：先整批挪到比任何真实序号都小的负值，
         * 再整批落到 0..n，绕开 (novel_id, position) 唯一索引。
         */
        const val ORDER_TEMP_BASE = -1_000_000

        /** 分片整理的单片字数：一片整理完立刻换进块模型，峰值内存只与片长有关。 */
        const val FORMAT_CHUNK_CHARS = 65_536

        /** 分片整理的切点搜索起点：切点太靠前等于这一片白跑一次排版。 */
        const val FORMAT_CHUNK_MIN_CHARS = 8_192

        /** 分片整理向前多看这么多字用来找段边界，保证同一段不被拆到两片。 */
        const val FORMAT_LOOKAHEAD_CHARS = 4_096
    }
}
