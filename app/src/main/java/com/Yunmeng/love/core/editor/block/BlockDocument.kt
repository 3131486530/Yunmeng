package com.Yunmeng.love.core.editor.block

import androidx.compose.runtime.mutableIntStateOf
import com.Yunmeng.love.core.database.entity.ChapterBlockEntity
import com.Yunmeng.love.core.text.TextMetrics

/**
 * 目标块长：一块约一到两屏，块内改动只重排这一块。
 *
 * 这个数字直接决定每一次按键的成本上界：显示变换（逐段插入缩进与空行）、
 * 整块排版、块内字数统计、块模型局部替换，全都是「与当前块长度成正比」的活。
 * 5.13.144 之前取 4096、上限 8192，实际输入时活动块会长到八千字，
 * 一次按键就要对八千字扫一遍变换再重排一遍，这是打字发涩的主因。
 * 5.13.144 收到 1024 后同样的活少了四分之三；5.13.145 再收到 512：
 * 前缀和改成树状数组后，块数翻倍不再带来每次按键的额外开销，而一次按键要走的
 * 排版与变换字数又少一半，长章连续输入的手感差别就出在这一半上。
 * 5.13.147 再收到 256：活动块就是那个唯一的输入框，Compose 每按键都要把它的全文
 * 重新排版一次，块长减半等于每帧排版字数减半；块数翻到四万也只是一次树状数组点更新。
 * 5.13.148 再收到 128：逐键路径上剩下的几笔活仍与块长成正比——显示变换要整块扫一遍找段首、
 * 光标图层要按插入点表做一次换算、块模型要算一次前后缀差，减半就是把这几笔一起砍半。
 * 块数随之到七八万，代价只落在旧章首次装载切块那一次，因此同步把整章切块改成一遍重建。
 * 5.13.158 再收到 96：逐键路径上还在跟块长成正比的几笔活——显示变换整块扫一遍找段首、
 * 只读块着色、树状数组点更新之后那一串坐标换算——一起再砍四分之一。块被硬切在段中间时
 * 后一块首行不能当新段首排（见 [BlockDocument.continuesParagraphAt]），
 * 所以这一版必须连同「续接段首」一起落地，否则切得越碎、越容易在段中凭空多出缩进与空行。
 * 5.13.159 再收到 80：块长收窄到这里，剩下的逐键成本几乎全是「与块长成正比」的那几笔——
 * 一次整块排版（含显示变换插入缩进与空行后的重排）、一次整块着色扫描、一次块模型前后缀差。
 * 每收一档就按比例再砍一次；本版同时把「续接段首」的订阅从版本号改成派生值，
 * 让活动块标脏不再牵连下一块重组，两笔一起落在按键那一帧上。
 * 5.13.165 再收到 64：这条线的收益一直是线性的——每键真正逃不掉的只有「一次整块排版」，
 * 而排版量就是块长。装旧章时按 64 切，块数按比例多四分之一，代价只落在装载那一次。
 * 同时把「正在写的这一块」单独卡在更小的一档（见 [ACTIVE_BLOCK_MAX_CHARS]）：
 * 历史块只在滚动时排版一次，活动块却是每按一键排一次，两者本就不该用同一个上限。
 *
 * 5.13.169 给块补上内存内的稳定标识 [DocumentBlock.uid]：切块是往列表中部插一块，
 * 下标身份会让插入点之后的所有块一起改换门庭（列表项重建、渲染成果错位重算），
 * 而写作过程中每两三百字就要切一刀。身份改挂 uid 后，切刀只影响真正动到的那几块。
 */
const val BLOCK_TARGET_CHARS = 64

/** 单块上限，超过就分裂，保证一次排版、一次保存的成本有上界。 */
const val BLOCK_MAX_CHARS = 128

/** 块短于这个字数且相邻块装得下就合并，避免逐字编辑把正文碎成几千块。 */
const val BLOCK_MIN_CHARS = 32

/**
 * 活动块（正在写的那一块）单独的切分上限。
 *
 * 历史块只在滚进视野时排版一次，块长只要不失控就行；活动块是每按一键排一次，
 * 它的长度直接就是按键那一帧的排版量与着色扫描量。所以在 [BLOCK_MAX_CHARS] 之上再卡一档，
 * 写满这么多字就把光标一侧切出去，活动块常年停在目标块长上下，每键的那次整块活始终是小块。
 *
 * 5.13.170 把这一档从 256 收到 128。原来不敢收，是因为切刀时输入框缓冲要按新块正文
 * 重灌一代（seed 推进、焦点补回来），组合态与输入法会话都会断一次，切得越密手感越糟；
 * 现在切刀改成「缓冲本来就对齐就原地留着」（见 [splitActiveAt] 的 keepTail 与
 * EditorViewModel.splitOverlongActiveBlock），切一次只是列表里多一条边界，
 * 输入框对象、输入法会话、组合态、焦点全都不动，于是把这一档压到与 [BLOCK_MAX_CHARS]
 * 齐平，每键那次整块排版与着色扫描的量大体减半，而切刀频率翻倍换来的成本
 * 只是插入点右侧的一次前缀和局部重建。
 *
 * 5.13.171 再从 128 收到 96。上一版把这一档与 [BLOCK_MAX_CHARS] 齐平，图的是「一次改到底」；
 * 但历史块的上限管的是内存与保存批大小，活动块的上限管的却是**每一键**的工作量——
 * 每一键都要把这一整块正文拷一份快照、从段首扫到段尾算插入点、为每个段首在缓冲里插一次缩进、
 * 再把整块重排一遍、换算出插入点坐标。这些活全是按块长线性长的，写得越久块越接近上限，
 * 手感就越沉，而用户真正在写的时候（尤其章末连续打字、长段落不回车的网文写法）
 * 活动块长期贴着上限跑。96 比 128 少四分之一：每键的整块拷贝、整块扫描、整块重排、
 * 着色扫描、光标插入点换算一起降约四分之一，切刀间隔从 128 字缩到 96 字。
 *
 * 敢在 128 的基础上继续往下收，是因为 5.13.170 已经把「切一刀要重灌输入框」这件事消掉了：
 * 裁完缓冲只要与新块正文逐字一致就原地留着同一份 [TextFieldState]，不推进 seed、不补焦点，
 * 输入法会话与组合态都不断，再加上 [DocumentBlock.uid] 的稳定身份，切一刀在实机上就是
 * 「列表里多了一条边界」。切刀本身的成本只有插入点右侧的一次前缀和局部重建
 * （章末写作时接近常数级），远小于它换来的每键增益。
 *
 * 只影响「正在写的那块」，不改变装载旧章时的切块粒度，因此不会把整章块数再顶高一档。
 */
const val ACTIVE_BLOCK_MAX_CHARS = 96

/**
 * 一次整章切块要切的块数超过这个值就走整章重建。
 *
 * 逐块切是在列表中部插入，ArrayList 每插一次都要搬后半段，几千块一起切时总搬运量是平方级；
 * 换成建好新列表再一次换进去，成本才是线性的。
 */
private const val BULK_SPLIT_MIN_BLOCKS = 32

/**
 * 块间顺序键的间隔：块间插入取中点，插到没有空隙时整章重编号。
 *
 * 间隔从 4096 提到 1<<20 再到 1<<24：同一处反复分裂会不断对半压缩空隙，间隔小的时候
 * 十几次就耗尽，触发一次整章重编号（所有块标脏、下次保存全量写库）。
 * 块长收到 512 后分裂次数更多，间隔再放大一档，让这种整章代价在实际写作里基本不再发生。
 */
const val BLOCK_POS_STEP = 1L shl 24

/**
 * 编辑点两侧参与比对的字符数。
 *
 * 一次按键只改动光标附近几十个字符，拿光标前后各这么长的窗口去比对整章文本，
 * 足够定位改动区间，成本与章节总字数无关。
 */
private const val RECONCILE_WINDOW = 4096

/**
 * 正文里的一个块。id 为 0 表示还没落库。
 *
 * [revision] 是这一块正文自己的版本号。界面上每个只读块只订阅自己这一份，
 * 于是「敲一个字」只让真正变过的那一块重组，屏幕上其余几十块不再跟着重算样式、
 * 重新排版——以前它们订阅的是整章共用的一个版本号，别处的改动会全部牵连进来。
 *
 * 版本号跟着脏集合一起推进（见 [BlockDocument.markDirty]）：块正文一变就必然标脏，
 * 否则那一次改动会丢在保存之外，所以「走 markDirty」就是「正文换过了」的完备信号。
 */
class DocumentBlock(
    var id: Long,
    var pos: Long,
    var text: String,
    var wordCount: Int,
) {
    /**
     * 本块在内存里的稳定标识：只在本章装载期间有效，落库主键与顺序键都不参与。
     *
     * 列表项身份与只读块渲染成果的缓存键都挂在它上面，不能再用块下标：
     * 活动块写满 [ACTIVE_BLOCK_MAX_CHARS] 就要在光标那一侧切一刀，切出来的新块是插进
     * 列表中部的，插入点之后每一块的下标都会整体后移一位。拿下标当身份就等于
     * 「每切一刀，插入点之后的块全部换了个人」——列表项被当成新项重建，
     * 渲染成果缓存也按错位的下标取到邻居那一份再逐字比对失败，一屏十几块一起重扫重排。
     *
     * 不跟 [id] 走：新块落库前 id 一直是 0，同一章里会有成百上千个 0；
     * 也不跟 [pos] 走：顺序键空隙耗尽会整章重编号，文本一个字没动而所有 pos 都换了。
     * 这里要的只是「这一块在内存里还是不是同一块」，自增发号就够了。
     */
    val uid: Long = nextUid()

    /**
     * 本块正文自己的版本号。
     *
     * 刻意用普通 Int，而不是每块挂一个快照状态：千万字章按 80 字一块约十二三万块，
     * 每块一个 `MutableIntState` 就是十几万个快照对象，装载时要一个个分配、常驻又要一直
     * 占着内存。推进集中到全章共用的一个版本信号上，
     * 界面侧按块把版本号派生出来（见 [BlockDocument.revisionAt]），重组粒度一点没变。
     */
    var revision: Int = 0
        internal set

    /**
     * 上一次标脏时本块是否以换行结尾。
     *
     * 后一块「首行是不是接着上一段排」只取决于前一块末尾有没有换行：按段切分时前块以换行
     * 结尾，后块当然是新段首；块被切在段中间（见 [BlockDocument.cutInside] 的硬切）时前块
     * 末尾不是换行，后块首行就得接着上一段排，不能再补一次段首缩进与空行。
     *
     * 留一份上次的末位状态，标脏时一比对就知道这个「续接」关系有没有翻过来——只有翻转
     * （段末换行被删掉并段、或在段中敲出换行分段）才需要让后一块重取一次，逐键打字时它
     * 一直不变，后块一次都不会被牵连。
     */
    internal var tailNewline: Boolean = text.isNotEmpty() && text[text.length - 1] == '\n'

    companion object {

        /**
         * 块标识发号器：进程内单调自增，一块一号、永不复用。
         *
         * 用 Long 而不是 Int：千万字章按几十字一块是十几万块，来回切章、撤销重做、
         * 反复装载会持续发号，Int 在长期使用后仍有回绕可能，而回绕一次就等于两块撞号，
         * 列表项的 key 重复会直接抛异常。Long 到不了头。
         */
        private val uidSeed = java.util.concurrent.atomic.AtomicLong(0L)

        private fun nextUid(): Long = uidSeed.incrementAndGet()
    }
}

/**
 * 一次落库要写的块与要删的块。
 *
 * 在主线程拍成不可变快照后交给后台写：后台读到的正文与主线程后续编辑互不影响，
 * 写库期间又被改过的块会在 [BlockDocument.applyBatch] 里重新标脏，下一轮再写。
 */
class BlockBatch(
    val writes: List<BlockWrite>,
    val deletedIds: List<Long>,
    val fullReplace: Boolean,
)

/** 一块要写库的正文快照。[id] 为 0 表示新块，落库后由 [assignedId] 带回真实主键。 */
class BlockWrite(val block: DocumentBlock, val id: Long, val text: String, val wordCount: Int) {
    var assignedId: Long = 0L
}

/** 一次正文变化与块模型比对的结果。 */
enum class ReconcileOutcome {
    /** 正文没变，只是光标或选区动了。 */
    Unchanged,

    /** 已经在块模型里完成局部替换，只脏了一两块。 */
    Patched,

    /** 改动范围超出光标窗口，块模型跟不上，需要等输入停下后整章重建。 */
    Resync,
}

/**
 * 章节正文的块模型。
 *
 * 只做「整章正文 ↔ 块列表」的镜像与增量维护：把一次编辑落成一两块的局部替换，
 * 并按块长做分裂与合并。真正的读写交给 [ChapterBlockRepository]，界面刷新交给 ViewModel。
 */
class BlockDocument {

    private val blocks = ArrayList<DocumentBlock>()

    /**
     * 块长的树状数组（Fenwick，1-based）：第 i 块之前各块长度之和就是第 i 块的起点。
     *
     * 原来存的是各块起点的前缀和数组，单块长度一变就得把它后面每一块的起点逐个平移，
     * 一次按键 O(块数)：块长收到 512 后，千万字章有近两万块，等于每敲一个字写两万次数组，
     * 这是打字路径上唯一还跟块数成正比的活。改成树状数组后，改动只落一次点更新，
     * 其后各块的起点按前缀和自然平移，每键成本从 O(块数) 降到 O(log 块数)。
     */
    private var lengthTree = IntArray(64)

    /**
     * 全章共用的「块版本推进」信号。
     *
     * 界面要按块隔离重组，就必须有一个能订阅的版本来源；但不需要每块一个——
     * 全章共用这一个即可：读它的地方都在派生状态里，取到的仍是本块自己的版本号，
     * 别的块推进时派生层重算一次、值没变就不往下通知，实际重组的还是那一块。
     * 一次按键只写这一个状态，替换掉原来「每块各写一次自己那份状态」。
     */
    private val revisionSignal = mutableIntStateOf(0)

    private val dirty = LinkedHashSet<DocumentBlock>()
    private val deletedIds = ArrayList<Long>()
    private var fullReplace = false

    /**
     * 标脏这一块，并推进它自己的内容版本号。
     *
     * 块正文的每一处改写都会走到这里：内容改了却没标脏就会丢字，所以这条路是完备的。
     * 版本号同时是界面重组信号，见 [DocumentBlock.revision]。
     */
    private fun markDirty(block: DocumentBlock) {
        dirty.add(block)
        block.revision++
        // 有一块的版本变了：推进共用信号，界面里按块派生出来的版本号才会跟着重算
        revisionSignal.intValue++
        // 本块末尾的换行有没有翻过来：翻了就说明它与后一块的段落关系变了
        val tail = block.text.isNotEmpty() && block.text[block.text.length - 1] == '\n'
        if (tail == block.tailNewline) return
        block.tailNewline = tail
        // 后一块的「首行是否续接本段」跟着变了，得让它自己重取一次，否则并段之后
        // 后一块会一直带着一个早就不该有的段首缩进与空行，直到别的原因让它重组。
        // 不标脏：后块正文一个字都没动，不能进保存集合，只推进它的界面版本号。
        // 按稳定标识取块号：这条只在换行翻转时走，逐键路径上一次都不会碰。
        // 取不到（还没进列表、正在重编号）就到此为止，绝不能按 -1 反推出第 0 块
        val at = indexOfPos(block.pos)
        if (at < 0) return
        val next = blocks.getOrNull(at + 1) ?: return
        next.revision++
        revisionSignal.intValue++
    }

    /**
     * 跨块接缝数：相邻两块首尾能接成一个拉丁词时，总字数要把多算的那一个扣掉。
     *
     * 逐键路径只改一块，接缝最多影响左右两条，因此这里单独记一份总数，
     * 局部替换时按前后差值增量修正，不必再为一次按键重算整章。
     */
    private var stitchCount = 0

    /** 整章字符数与字数，随块增量维护，界面直接读这两个值，不必再扫全文。 */
    var totalChars = 0
        private set

    var totalWords = 0
        private set

    /** 是否已经从库里读过块：没读过时不做增量维护。 */
    var loaded = false
        private set

    /** 这次编辑插进来的文本，只留很短的片段，用于判断换行是不是刚敲的。 */
    var lastInsertedText: String? = null
        private set

    /**
     * 块内替换用的草稿缓冲，逐键路径上反复复用同一份。
     *
     * 一次按键改的只是块内一两个字符，但块文本是不可变字符串，拼出新的一块总要在某个
     * 可变缓冲里走一遍：原来每键都新建一个 StringBuilder，连同它内部的字符数组一起，
     * 一秒十键就是十份这种活不过一帧的对象。留一块在这里反复清空使用，容量只增不减；
     * 落账只取 toString() 的结果（那一步自己复制一份新数组），缓冲随即可以再用。
     * 只有块内替换走这一块，整章级拼接各自新建，互不干扰。
     */
    private val editScratch = StringBuilder(256)

    val blockCount: Int get() = blocks.size

    /** 是否有改动还没落库。 */
    val hasDirty: Boolean get() = dirty.isNotEmpty() || deletedIds.isNotEmpty() || fullReplace

    /** 块列表，供界面按块渲染使用。 */
    fun blockAt(index: Int): DocumentBlock? = blocks.getOrNull(index)

    /** 第 [index] 块的纯文本，越界返回空串。 */
    fun textAt(index: Int): String = blocks.getOrNull(index)?.text.orEmpty()

    /** 某一块正文自己的版本号，越界返回 0。只读订阅它就不会被别处的改动牵连。 */
    fun revisionAt(index: Int): Int {
        // 先碰一下共用推进信号：调用方是在派生状态里求值的，这一行建立快照依赖，
        // 之后任何一块版本推进都会让派生重算一次，取到的仍是本块自己的版本号
        revisionSignal.intValue
        return blocks.getOrNull(index)?.revision ?: 0
    }

    /**
     * 第 [index] 块是否以换行结尾。
     *
     * 判断「块尾换行」原来要把整块正文取出来再取最后一个字符，等于每敲一个字复制上千字；
     * 这里直接看块里存的字符串末位，不复制。
     */
    fun endsWithNewline(index: Int): Boolean {
        val text = blocks.getOrNull(index)?.text ?: return false
        return text.isNotEmpty() && text[text.length - 1] == '\n'
    }

    /**
     * 第 [index] 块的首行是否接着上一块的段落排（本块被切在段中间时为真）。
     *
     * 块按段切分时首行当然是新段首，但块超长又找不到换行时会被硬切一刀，切出来的后一块
     * 首行仍在上一段中间：还按段首排，就会凭空多出一个段首缩进和一行段间空行，
     * 一整段正文被切成两截、后一截顶着缩进另起一段的样子。
     *
     * 判据只有一条，不额外存字段：前一块末尾是不是换行。逐键输入时前块末尾的换行几乎
     * 不变，这条判断只在块首渲染时读一次，不进按键路径。
     */
    fun continuesParagraphAt(index: Int): Boolean {
        if (index <= 0 || index >= blocks.size) return false
        return !endsWithNewline(index - 1)
    }

    /**
     * 第 [index] 块的稳定标识，越界返回 -1。
     *
     * 只读一次数组取一个 Long，给列表项当 key、给渲染成果缓存当键用。
     * 越界不抛：列表项在块数刚缩小的那一帧仍可能按旧下标取一次，返回 -1 会让它
     * 与任何真实块都不同号，最多让那一项多重组一次，不会撞到别的块的成果。
     */
    fun uidAt(index: Int): Long = blocks.getOrNull(index)?.uid ?: -1L

    /** 第 [index] 块在整章里的起始偏移，越界按最近的边界返回。 */
    fun startOf(index: Int): Int {
        if (blocks.isEmpty()) return 0
        return prefixLengths(index.coerceIn(0, blocks.lastIndex))
    }

    /** 树状数组容量按块数翻倍扩，块数上万也只有很少几次重建。 */
    private fun ensureTreeSize(count: Int) {
        if (lengthTree.size > count) return
        var capacity = if (lengthTree.size <= 1) 64 else lengthTree.size
        while (capacity <= count) capacity = capacity shl 1
        lengthTree = IntArray(capacity)
    }

    /** 第 [count] 块之前各块的长度合计，也就是第 count 块的起点。 */
    private fun prefixLengths(count: Int): Int {
        var index = count.coerceIn(0, blocks.size)
        var sum = 0
        while (index > 0) {
            sum += lengthTree[index]
            index -= index and (-index)
        }
        return sum
    }

    /** 第 [index] 块长度变化 [delta]：只写一次点，其后各块的起点自然跟着平移。 */
    private fun addLength(index: Int, delta: Int) {
        if (delta == 0 || index < 0) return
        var cursor = index + 1
        val size = blocks.size
        while (cursor <= size) {
            lengthTree[cursor] += delta
            cursor += cursor and (-cursor)
        }
    }

    /**
     * 第 [index] 块的稳定标识。
     *
     * 块下标会因为分裂、合并而整体平移，点块落位不能拿下标当锚点，
     * 否则上一块刚写完被切开，点到的就是隔壁那一块。
     */
    fun posOf(index: Int): Long = blocks.getOrNull(index)?.pos ?: -1L

    /** 稳定标识对应的当前块下标，找不到返回 -1。 */
    fun indexOfPos(pos: Long): Int {
        if (pos < 0L) return -1
        for (index in blocks.indices) {
            if (blocks[index].pos == pos) return index
        }
        return -1
    }

    /** 整章坐标 [offset] 落在哪一块上。 */
    fun indexOf(offset: Int): Int {
        if (blocks.isEmpty()) return 0
        return indexOfOffset(offset.coerceIn(0, totalChars))
    }

    /**
     * 取整章坐标区间 `[start, end)` 的正文。
     *
     * 只用于符号插入、选区包裹这类小范围读写：按块拼接，绝不整章拼串。
     */
    fun region(start: Int, end: Int): String {
        val from = start.coerceIn(0, totalChars)
        val to = end.coerceIn(from, totalChars)
        if (from == to) return ""
        val builder = StringBuilder(to - from)
        var index = indexOfOffset(from)
        var cursor = from
        var blockStart = prefixLengths(index)
        while (cursor < to && index < blocks.size) {
            val text = blocks[index].text
            val localFrom = cursor - blockStart
            val localTo = minOf(text.length, to - blockStart)
            builder.append(text, localFrom, localTo)
            cursor = blockStart + localTo
            index++
            blockStart += text.length
        }
        return builder.toString()
    }

    /**
     * 整章偏移 [offset] 所在行的区间 `[行首, 行尾)`，行尾含换行符。
     *
     * 只顺着块边界扫这一行，行级操作（选整行、删整行、行上移下移）因此不再需要整章字符串，
     * 千万字章节里点一次行操作的成本只与这一行有关。偏移等于总长时按最后一行处理。
     */
    fun lineBounds(offset: Int): IntArray {
        if (blocks.isEmpty()) return intArrayOf(0, 0)
        val pos = offset.coerceIn(0, totalChars)
        // 行首：从光标所在块往前找最近的换行，找不到就翻到前一块继续
        var start = pos
        var index = indexOfOffset(pos)
        var blockStart = prefixLengths(index)
        while (true) {
            val text = blocks[index].text
            val local = (start - blockStart).coerceIn(0, text.length)
            val newline = if (local <= 0) -1 else text.lastIndexOf('\n', local - 1)
            if (newline >= 0) {
                start = blockStart + newline + 1
                break
            }
            if (index == 0) {
                start = 0
                break
            }
            index--
            blockStart -= blocks[index].text.length
            start = blockStart + blocks[index].text.length
        }
        // 行尾：从光标所在块往后找第一个换行（含），找不到就翻到后一块继续
        var end = pos
        index = indexOfOffset(pos)
        blockStart = prefixLengths(index)
        while (true) {
            val text = blocks[index].text
            val local = (end - blockStart).coerceIn(0, text.length)
            val newline = text.indexOf('\n', local)
            if (newline >= 0) {
                end = blockStart + newline + 1
                break
            }
            if (index == blocks.lastIndex) {
                end = totalChars
                break
            }
            blockStart += text.length
            index++
            end = blockStart
        }
        return intArrayOf(start, end)
    }

    /** 从库里的块装载，正文与字数都按库里存的来。 */
    fun load(entities: List<ChapterBlockEntity>) {
        blocks.clear()
        dirty.clear()
        deletedIds.clear()
        fullReplace = false
        lastInsertedText = null
        entities.forEach { entity ->
            // 老数据可能没写字数：只在明显对不上时补算一次
            val words = if (entity.wordCount > 0 || entity.text.isEmpty()) {
                entity.wordCount
            } else {
                TextMetrics.countWords(entity.text)
            }
            blocks.add(DocumentBlock(entity.id, entity.pos, entity.text, words))
        }
        recompute()
        loaded = true
        // 老数据是按更大的块长切出来的（5.13.143 及以前目标 4096、上限 8192，5.13.145 目标 512）：
        // 装载后直接把超上限的块就地切开，打开旧章节第一次打字就享受到小块的好处，
        // 不必等到离开那块时才补切。切开的块标脏，下一次自动保存顺手落库。
        if (blocks.any { it.text.length > BLOCK_MAX_CHARS }) splitOversized()
    }

    /**
     * 整章重建：切片后全部落库，旧的块一次性删掉。
     *
     * 只用于旧章节首次切片、整理段落、替换全部这类整章改写，常规输入走 [replace]。
     */
    fun reset(text: String) {
        val oldIds = blocks.map { it.id }.filter { it > 0L }
        blocks.clear()
        dirty.clear()
        deletedIds.clear()
        deletedIds.addAll(oldIds)
        fullReplace = true
        lastInsertedText = null
        var pos = BLOCK_POS_STEP
        var start = 0
        while (start < text.length) {
            val end = cutAt(text, start)
            val piece = text.substring(start, end)
            val block = DocumentBlock(0L, pos, piece, TextMetrics.countWords(piece))
            blocks.add(block)
            markDirty(block)
            pos += BLOCK_POS_STEP
            start = end
        }
        if (blocks.isEmpty()) {
            // 空章也留一个空块，编辑器与保存路径都不必处理 null 态
            val block = DocumentBlock(0L, BLOCK_POS_STEP, "", 0)
            blocks.add(block)
            markDirty(block)
        }
        recompute()
        loaded = true
    }

    /**
     * 把文档里 `[start, start + removed)` 换成 [inserted]，只重排受影响的块。
     *
     * 返回 false 表示坐标越界、模型没跟上，调用方应改为整章重建。
     *
     * [normalize] 为 false 时不做分裂与合并：逐键编辑时块边界必须保持不动，
     * 否则输入把块写超长就会当场被切开，正在输入的缓冲与块文本对不上，光标会跳位。
     * 逐键路径改为在离开该块时再统一分裂（见 [splitOversized]）。
     */
    fun replace(start: Int, removed: Int, inserted: CharSequence, normalize: Boolean = true): Boolean {
        if (!loaded) return false
        if (start < 0 || removed < 0 || start + removed > totalChars) return false
        if (blocks.isEmpty()) {
            val text = inserted.toString()
            if (text.isEmpty()) return false
            val block = DocumentBlock(0L, BLOCK_POS_STEP, text, TextMetrics.countWords(text))
            blocks.add(block)
            markDirty(block)
            lastInsertedText = if (inserted.length <= 8) text else null
            recompute()
            return true
        }
        val first = indexOfOffset(start)
        val tail = start + removed
        val firstStart = prefixLengths(first)
        var last = first
        var lastStart = firstStart
        while (last < blocks.lastIndex && lastStart + blocks[last].text.length < tail) {
            lastStart += blocks[last].text.length
            last++
        }
        val localStart = (start - firstStart).coerceIn(0, blocks[first].text.length)
        val localEnd = (tail - lastStart).coerceIn(0, blocks[last].text.length)
        val head = blocks[first].text
        val tailText = blocks[last].text
        val builder = StringBuilder(localStart + inserted.length + tailText.length - localEnd)
        builder.append(head, 0, localStart)
        builder.append(inserted)
        builder.append(tailText, localEnd, tailText.length)
        val merged = builder.toString()
        // 单块改动 + 不做归一：逐键输入的绝大多数情况就是这条。块列表结构没变，
        // 前缀和只需把改动块之后各块的起点整体平移一个增量，块数上万也只有一次数组写回。
        // 这里绝不调 recompute()：那是整章前缀和重算，单章一千万字时块数上万，
        // 每敲一个字重扫一遍上万块，是打字发涩的第二个主因。
        if (last == first && !normalize) {
            val block = blocks[first]
            val previous = blocks.getOrNull(first - 1)
            val next = blocks.getOrNull(first + 1)
            val beforeStitch = stitchOf(previous, block) + stitchOf(block, next)
            val oldLength = block.text.length
            val oldWords = block.wordCount
            block.text = merged
            // 字数只按改动窗口增量修正：每键整块重扫一次是纯多余扫描
            block.wordCount = oldWords + TextMetrics.wordDelta(head, localStart, localEnd - localStart, inserted)
            markDirty(block)
            val afterStitch = stitchOf(previous, block) + stitchOf(block, next)
            stitchCount += afterStitch - beforeStitch
            totalWords += block.wordCount - oldWords - (afterStitch - beforeStitch)
            val delta = merged.length - oldLength
            if (delta != 0) {
                totalChars += delta
                // 长度落在树状数组上：只需一次点更新，其后各块起点按前缀和自动平移。
                // 原来是按块数逐个平移起点数组，块数上万时每键就是上万次写。
                addLength(first, delta)
            }
            lastInsertedText = if (inserted.length <= 8) inserted.toString() else null
            return true
        }
        for (index in last downTo first + 1) {
            val removedBlock = blocks.removeAt(index)
            dirty.remove(removedBlock)
            if (removedBlock.id > 0L) deletedIds.add(removedBlock.id)
        }
        val block = blocks[first]
        block.text = merged
        block.wordCount = TextMetrics.countWords(merged)
        markDirty(block)
        if (normalize) normalizeAt(first)
        lastInsertedText = if (inserted.length <= 8) inserted.toString() else null
        recompute()
        return true
    }

    /**
     * 只改一个块内部的一小段：块号已知时直接落地，不再按整章坐标反查块号。
     *
     * 逐键提交明确知道自己改的是活动块（`index`），走 [replace] 还要在树状数组上做一次
     * 「整章偏移 → 块号」的二分查找；单章一千万字时块数上万，这一下纯属白付。
     * 改动落账与 [replace] 的单块分支完全一致：字数按改动窗口增量修正，
     * 长度变化只做一次树状数组点更新，绝不触发整章前缀和重算。
     *
     * 返回 false 表示块号或块内区间越界，调用方退回 [replace]。
     */
    fun replaceInBlock(index: Int, localStart: Int, removed: Int, inserted: CharSequence): Boolean {
        if (!loaded) return false
        if (index < 0 || index >= blocks.size) return false
        val block = blocks[index]
        val text = block.text
        if (localStart < 0 || removed < 0 || localStart + removed > text.length) return false
        // 复用草稿缓冲：清长度不清容量，容量不够时一次扩到位，不再每键新建一个
        val builder = editScratch
        builder.setLength(0)
        val mergedCapacity = text.length + inserted.length - removed
        if (builder.capacity() < mergedCapacity) builder.ensureCapacity(mergedCapacity)
        builder.append(text, 0, localStart)
        builder.append(inserted)
        builder.append(text, localStart + removed, text.length)
        val merged = builder.toString()
        val previous = blocks.getOrNull(index - 1)
        val next = blocks.getOrNull(index + 1)
        // 接缝只在「本块第一个字」或「本块最后一个字」被改动时才可能变：在块中间打字，
        // 前一块末尾与本块开头、本块末尾与后一块开头都还是原来的字，两个接缝都还是原值。
        // 以前每键无条件算四遍 stitchOf 再相减，等于白读四次字符、白做两轮加法
        val touchesHead = localStart == 0
        val touchesTail = localStart + removed == text.length
        val stitchMayChange = touchesHead || touchesTail
        val beforeStitch = if (stitchMayChange) {
            stitchOf(previous, block) + stitchOf(block, next)
        } else {
            0
        }
        val oldLength = text.length
        val oldWords = block.wordCount
        block.text = merged
        block.wordCount = oldWords + TextMetrics.wordDelta(text, localStart, removed, inserted)
        markDirty(block)
        val wordDelta = block.wordCount - oldWords
        if (stitchMayChange) {
            val afterStitch = stitchOf(previous, block) + stitchOf(block, next)
            stitchCount += afterStitch - beforeStitch
            totalWords += wordDelta - (afterStitch - beforeStitch)
        } else {
            // 接缝没动：总字数就是本块字数的增量，不必再和接缝差做一次抵扣
            totalWords += wordDelta
        }
        val delta = merged.length - oldLength
        if (delta != 0) {
            totalChars += delta
            addLength(index, delta)
        }
        lastInsertedText = if (inserted.length <= 8) inserted.toString() else null
        return true
    }

    /**
     * 拿整章文本与块模型比对，把改动落成局部替换。
     *
     * 只比光标前后各一个窗口：左侧按同一偏移比对、右侧按长度差平移比对，
     * 得到改动区间后再交给 [replace]。改动顶到窗口边缘说明这次编辑超出一个窗口
     * （撤销、输入法整段改写、超大粘贴），返回 [ReconcileOutcome.Resync] 由调用方重建。
     */
    fun reconcileFrom(source: CharSequence, caret: Int): ReconcileOutcome {
        if (!loaded) return ReconcileOutcome.Resync
        val length = source.length
        if (blocks.isEmpty()) {
            if (length == 0) return ReconcileOutcome.Unchanged
            reset(source.toString())
            return ReconcileOutcome.Patched
        }
        val delta = length - totalChars
        val caretAt = caret.coerceIn(0, length)
        val windowStart = (caretAt - RECONCILE_WINDOW).coerceAtLeast(0)
        val windowEnd = (caretAt + RECONCILE_WINDOW).coerceAtMost(length)
        val docEnd = (windowEnd - delta).coerceIn(0, totalChars)
        if (docEnd < windowStart) return ReconcileOutcome.Resync
        val curLen = windowEnd - windowStart
        val docLen = docEnd - windowStart
        val limit = minOf(curLen, docLen)
        var prefix = 0
        while (prefix < limit && source[windowStart + prefix] == charAt(windowStart + prefix)) prefix++
        var suffix = 0
        val maxSuffix = limit - prefix
        while (suffix < maxSuffix && source[windowEnd - 1 - suffix] == charAt(docEnd - 1 - suffix)) suffix++
        val changeStart = windowStart + prefix
        val changeCurEnd = windowEnd - suffix
        val changeDocEnd = docEnd - suffix
        val leftClipped = windowStart > 0 && changeStart == windowStart
        val rightClipped = windowEnd < length && changeCurEnd == windowEnd
        if (leftClipped || rightClipped) return ReconcileOutcome.Resync
        if (changeStart == changeCurEnd && changeStart == changeDocEnd) return ReconcileOutcome.Unchanged
        val removed = changeDocEnd - changeStart
        if (removed < 0) return ReconcileOutcome.Resync
        val inserted = source.subSequence(changeStart, changeCurEnd)
        return if (replace(changeStart, removed, inserted)) {
            ReconcileOutcome.Patched
        } else {
            ReconcileOutcome.Resync
        }
    }

    /** 整章正文拼回一个 String，只给导出、复制全部、退出回传这类一次性场景用。 */
    fun snapshotText(): String {
        if (totalChars == 0) return ""
        val builder = StringBuilder(totalChars)
        blocks.forEach { builder.append(it.text) }
        return builder.toString()
    }

    /**
     * 批量整块改写：一次换掉多块正文，只重算一次前缀和。
     *
     * 替换全部用：命中已经按块分组、块内坐标算好，这里只负责落地与标脏，
     * 不动块边界（写超长的块交给 [splitOversized]）。返回实际改动的块数。
     */
    fun rewriteBlocks(edits: List<Pair<Int, String>>): Int {
        if (!loaded) return 0
        var changed = 0
        edits.forEach { edit ->
            val block = blocks.getOrNull(edit.first) ?: return@forEach
            val text = edit.second
            if (block.text == text) return@forEach
            block.text = text
            block.wordCount = TextMetrics.countWords(text)
            markDirty(block)
            changed++
        }
        if (changed > 0) recompute()
        return changed
    }

    /** 整章文本是否与块模型完全一致，用于保存前核对有没有漏掉的改动。 */
    fun matches(text: String): Boolean {
        if (text.length != totalChars) return false
        var offset = 0
        blocks.forEach { block ->
            val blockText = block.text
            if (!text.regionMatches(offset, blockText, 0, blockText.length)) return false
            offset += blockText.length
        }
        return true
    }

    /** 把当前脏块与待删块拍成一份快照，调用后模型不再持有这些改动。 */
    fun takeBatch(): BlockBatch {
        val writes = ArrayList<BlockWrite>(dirty.size)
        dirty.forEach { writes.add(BlockWrite(it, it.id, it.text, it.wordCount)) }
        dirty.clear()
        val batch = BlockBatch(writes, ArrayList(deletedIds), fullReplace)
        deletedIds.clear()
        fullReplace = false
        return batch
    }

    /**
     * 落库回填：新块拿到真实主键；写库期间又被改过的块重新标脏。
     *
     * @return 是否还有改动需要下一轮保存
     */
    fun applyBatch(batch: BlockBatch): Boolean {
        var pending = false
        batch.writes.forEach { write ->
            if (write.id == 0L && write.assignedId > 0L) write.block.id = write.assignedId
            if (write.block.text !== write.text && blocks.contains(write.block)) {
                markDirty(write.block)
                pending = true
            }
        }
        return pending
    }

    /** 单个字符，越界返回 \u0000，供比对逻辑使用。 */
    private fun charAt(offset: Int): Char {
        if (offset < 0 || offset >= totalChars) return '\u0000'
        val index = indexOfOffset(offset)
        return blocks[index].text[offset - startOf(index)]
    }

    /**
     * 在整章偏移 [offset] 处开一个插入槽：把该偏移所在的块一分为二，返回槽位右侧块的下标。
     *
     * 超大粘贴先用它把插入点对齐到块边界，之后每一片正文各自成块插到返回下标之前，
     * 分帧进行。返回下标那块的内容此时还没动过，等于「插入点右侧的原有正文」。
     * 返回 -1 表示块模型还没装载。
     */
    fun openSplice(offset: Int): Int {
        if (!loaded) return -1
        val target = offset.coerceIn(0, totalChars)
        if (blocks.isEmpty()) {
            // 空文档：先摆一个空块当槽位，不标脏，等真插进片来才写库
            blocks.add(DocumentBlock(0L, BLOCK_POS_STEP, "", 0))
            recompute()
            return 0
        }
        val index = indexOfOffset(target)
        val text = blocks[index].text
        val local = (target - startOf(index)).coerceIn(0, text.length)
        if (local <= 0) return index
        if (local >= text.length) {
            if (index < blocks.lastIndex) return index + 1
            // 插入点在章末：造一个空块当右侧槽位，新片统一插在它前面
            val created = DocumentBlock(0L, nextPosAfter(index), "", 0)
            blocks.add(created)
            markDirty(created)
            recompute()
            return blocks.lastIndex
        }
        val head = text.substring(0, local)
        val tail = text.substring(local)
        val block = blocks[index]
        block.text = head
        block.wordCount = TextMetrics.countWords(head)
        markDirty(block)
        val created = DocumentBlock(0L, nextPosAfter(index), tail, TextMetrics.countWords(tail))
        blocks.add(index + 1, created)
        markDirty(created)
        recompute()
        return index + 1
    }

    /**
     * 在 [index] 之前塞入一块新正文，返回新块下标。
     *
     * 只加块、不动前缀和：一批片插完由调用方调 [recomputeNow] 统一对齐一次，
     * 分帧导入每帧只算一次，成本与这一帧进了多少片无关。
     */
    fun insertPiece(index: Int, text: String): Int {
        if (!loaded || text.isEmpty()) return -1
        val at = index.coerceIn(0, blocks.size)
        val pos = when {
            blocks.isEmpty() -> BLOCK_POS_STEP
            at == 0 -> {
                val first = blocks.first().pos
                if (first > 1L) {
                    first / 2
                } else {
                    renumber()
                    (blocks.first().pos / 2).coerceAtLeast(1L)
                }
            }
            at >= blocks.size -> {
                val last = blocks.last().pos
                val candidate = last + BLOCK_POS_STEP
                if (candidate > last) {
                    candidate
                } else {
                    renumber()
                    blocks.last().pos + BLOCK_POS_STEP
                }
            }
            else -> nextPosAfter(at - 1)
        }
        val block = DocumentBlock(0L, pos, text, TextMetrics.countWords(text))
        blocks.add(at, block)
        markDirty(block)
        return at
    }

    /** 按当前块列表把前缀和、总字数、总字数重算一次：分帧插入只在帧末调它。 */
    fun recomputeNow() {
        if (loaded) recompute()
    }

    /** [index] 之后的顺序键：空隙用尽时整章重编号。 */
    private fun nextPosAfter(index: Int): Long {
        val safe = index.coerceIn(0, blocks.lastIndex)
        val base = blocks[safe].pos
        if (safe >= blocks.lastIndex) return base + BLOCK_POS_STEP
        var pos = (base + blocks[safe + 1].pos) / 2
        if (pos <= base) {
            renumber()
            val left = blocks[safe].pos
            pos = (left + blocks[safe + 1].pos) / 2
            if (pos <= left) pos = left + 1
        }
        return pos
    }

    /**
     * 把 [index] 块整块并进前一块，[index] 必须大于 0。
     *
     * 只给「块首退格」用：光标在第一块的开头再退一格，语义上就是跨块合并，
     * 这里直接改块模型，界面随后按新块边界重铺，不做整章重建。
     */
    fun joinWithPrevious(index: Int): Boolean {
        if (!loaded) return false
        if (index <= 0 || index > blocks.lastIndex) return false
        val left = blocks[index - 1]
        val right = blocks[index]
        val merged = left.text + right.text
        left.text = merged
        left.wordCount = TextMetrics.countWords(merged)
        dirty.remove(right)
        if (right.id > 0L) deletedIds.add(right.id)
        // 先把被吞掉的那一块摘出去再标脏左块：标脏会顺着顺序键去找「后一块」，
        // 摘除之后它才是真正紧挨左块、需要重取「首行是否续接」的那一块
        blocks.removeAt(index)
        markDirty(left)
        recompute()
        return true
    }

    /**
     * 只检查 [index] 这一块要不要切，返回是否真的切开了。
     *
     * 逐键编辑只有一个块会长大：就是正在输入的那一块。光标离开它时只需要看这一块，
     * 不必把全章块长扫一遍——十万字章的块数已上到四万，每次点一下别的块就白扫四万次
     * 是能感觉到的顿一下。调用方切完要按偏移重新定位，前面块被切开后下标会整体平移。
     */
    fun splitOversizedAt(index: Int): Boolean {
        if (!loaded) return false
        if (index < 0 || index >= blocks.size) return false
        if (blocks[index].text.length <= BLOCK_MAX_CHARS) return false
        var cursor = index
        var splitted = false
        while (cursor < blocks.size && blocks[cursor].text.length > BLOCK_MAX_CHARS) {
            val next = split(cursor)
            // 切不开（无可切点）就停手，避免死循环
            if (next == cursor) break
            splitted = true
            cursor = next
        }
        if (splitted) recompute()
        return splitted
    }

    /**
     * 在 [index] 这一块的 [localCut] 处切一刀，返回实际切点。
     *
     * 与 [split] 只有一处不同：切点由调用方给，不由 [cutInside] 按块长自己算。
     * 逐键编辑期间块不自动分裂（块边界一动，输入框缓冲的坐标就和块模型对不上），
     * 于是连着写一段时活动块会一路变长，而每键的排版、显示变换扫描、字数比对、光标换算
     * 全都按块长走——手感就是越写越沉。这里让调用方在光标一侧挑一个切点切一刀，
     * 再把缓冲裁到光标所在的那一半：正文一个字都没改，只在块列表里多了一条边界，
     * 撤销栈也不受影响。
     *
     * [keepTail] 决定哪一半继续挂在 [index] 上：
     * - 为 false 时前半段留在原块、后半段成为紧邻的新块（光标在块中间、右侧还有正文时用）；
     * - 为 true 时后半段留在原块、前半段独立成一块并插在原块**之前**，原块下标因此后移一位。
     *   光标停在块尾时只能走这一条：光标所在的正文就在后半段里，若让前半段继续当活动块，
     *   输入框缓冲裁掉尾部之后，光标后面那段正文会跑到光标前面去，正文顺序就乱了。
     *
     * 切不开（切点在两端、或落点切开代理对之后落到边界）返回 -1，调用方当作没切。
     */
    fun splitActiveAt(index: Int, localCut: Int, keepTail: Boolean = false): Int {
        if (!loaded) return -1
        if (index < 0 || index >= blocks.size) return -1
        val block = blocks[index]
        val text = block.text
        if (text.length <= BLOCK_MIN_CHARS) return -1
        // 绝不切开代理对：切点落在低位代理上就往后挪一格
        var cut = localCut
        if (cut in 1 until text.length && Character.isLowSurrogate(text[cut])) cut++
        if (cut <= 0 || cut >= text.length) return -1
        val head = text.substring(0, cut)
        val tail = text.substring(cut)
        // 切点处的接缝：跨词切开时两块会把同一个词各数一次，总字数要扣掉多算的那一次。
        // 这一笔只跟切点处那两个字有关，与块数、块长都无关，因此切刀后不必整章重扫字数
        val stitchDelta = if (TextMetrics.continuesToken(head[head.length - 1], tail[0])) 1 else 0
        if (keepTail) {
            // 光标所在的后半段留在原块上，前半段独立成块插到原块之前：
            // 原块的下标因此后移一位，顺序键由 insertPiece 取前一块与本块的中点，
            // 块正文一个字都没改，只是列表里多了一条边界
            block.text = tail
            block.wordCount = TextMetrics.countWords(tail)
            markDirty(block)
            insertPiece(index, head)
            // 正文一个字没变，只是列表里多了一条边界：插入点左侧的树值与各块起点
            // 一个都没动，只把插入点右侧那段前缀和重建一遍就够了。
            // 树要扩容量时局部重建没有旧值可用（扩容是换新数组），退回整章重算
            if (!reindexAfterInsert(index, stitchDelta)) recompute()
            return cut
        }
        block.text = head
        block.wordCount = TextMetrics.countWords(head)
        markDirty(block)
        // 顺序键取原块与后一块的中点，空隙用尽时由 nextPosAfter 整章重编号
        val created = DocumentBlock(0L, nextPosAfter(index), tail, TextMetrics.countWords(tail))
        blocks.add(index + 1, created)
        markDirty(created)
        // 中间插了一块：插入点之后各块的起点整体后移一位，前缀和只在那一侧重来一遍。
        // 成本从整章块数降到插入点之后的块数——写作通常就发生在章末，
        // 章中间改稿时退化成接近整章，仍与原来同阶，不会更差
        if (!reindexAfterInsert(index + 1, stitchDelta)) recompute()
        return cut
    }

    /**
     * 把除 [except] 以外的超长块切回目标块长。
     *
     * 逐键编辑期间关闭了 [replace] 的自动分裂，块会一路写长；等光标离开该块或
     * 保存、整理时再切，切换点不在按键路径上，输入框缓冲不会因此中断。
     *
     * 这条是整章级入口：装载旧章、整章改写、删除选区失配这类低频路径才用它。
     * 常规换块走 [splitOversizedAt]，只看离开的那一块。
     */
    fun splitOversized(except: Int = -1) {
        if (blocks.isEmpty()) return
        var oversized = 0
        for (index in blocks.indices) {
            if (index != except && blocks[index].text.length > BLOCK_MAX_CHARS) oversized++
        }
        // 一块都不超上限就直接走人：每次换块都会走这里，
        // 块数上万时白跑一遍整章前缀和没有必要
        if (oversized == 0) return
        // 超长块一多就走整章重建。逐块 split() 是在列表中部插入，ArrayList 每插一次都要搬
        // 后半段，旧章首次打开时几千块一起切，总搬运量是平方级的，主线程要卡住几百毫秒。
        if (oversized > BULK_SPLIT_MIN_BLOCKS) {
            rebuildSplitting(except)
            return
        }
        var index = 0
        var splitted = false
        while (index < blocks.size) {
            val block = blocks[index]
            if (index != except && block.text.length > BLOCK_MAX_CHARS) {
                val next = split(index)
                if (next != index) {
                    splitted = true
                    continue
                }
            }
            index++
        }
        if (splitted) recompute()
    }

    /**
     * 整章一遍重建：超长块就地切成多块，顺序键按间隔重排。
     *
     * 结果与逐块 [split] 一致（同一套 [cutInside] 切点、首段沿用原块的 id、后续段算新块），
     * 只是把「在列表中部插入」换成「一次性建好新列表再换进去」，总成本从块数的平方降到线性。
     */
    private fun rebuildSplitting(except: Int) {
        val source = ArrayList(blocks)
        val rebuilt = ArrayList<DocumentBlock>(source.size + source.size / 2)
        var pos = BLOCK_POS_STEP
        source.forEachIndexed { index, block ->
            var rest = block.text
            var firstPiece = true
            while (true) {
                // 被 exclude 的那一块、以及已经在块长上界以内的，整块原样留下
                var cut = if (index == except || rest.length <= BLOCK_MAX_CHARS) 0 else cutInside(rest)
                // 切不开（无可切点）就整块留着，交给下一次编辑继续长
                if (cut <= 0 || cut >= rest.length) cut = 0
                val piece = if (cut > 0) rest.substring(0, cut) else rest
                rest = if (cut > 0) rest.substring(cut) else ""
                val target = if (firstPiece) {
                    block.text = piece
                    block.wordCount = TextMetrics.countWords(piece)
                    block
                } else {
                    DocumentBlock(0L, pos, piece, TextMetrics.countWords(piece)).also { markDirty(it) }
                }
                target.pos = pos
                markDirty(target)
                rebuilt.add(target)
                pos += BLOCK_POS_STEP
                firstPiece = false
                if (rest.isEmpty()) return@forEachIndexed
            }
        }
        blocks.clear()
        blocks.addAll(rebuilt)
        recompute()
    }

    /** 该偏移落在哪一块上；偏移等于总长时返回最后一块。 */
    private fun indexOfOffset(offset: Int): Int {
        var low = 0
        var high = blocks.lastIndex
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (prefixLengths(mid) <= offset) low = mid else high = mid - 1
        }
        return low
    }

    /** 超长块按目标块长分裂，过短的块并进后一块。 */
    private fun normalizeAt(index: Int) {
        var cursor = index.coerceIn(0, blocks.lastIndex)
        while (blocks[cursor].text.length > BLOCK_MAX_CHARS) {
            val next = split(cursor)
            // 切不开（无可切点）就停手，避免死循环
            if (next == cursor) break
            cursor = next
        }
        if (blocks[cursor].text.length < BLOCK_MIN_CHARS && cursor < blocks.lastIndex) {
            val right = blocks[cursor + 1]
            if (blocks[cursor].text.length + right.text.length <= BLOCK_MAX_CHARS) {
                val left = blocks[cursor]
                left.text = left.text + right.text
                left.wordCount = TextMetrics.countWords(left.text)
                blocks.removeAt(cursor + 1)
                dirty.remove(right)
                if (right.id > 0L) deletedIds.add(right.id)
                // 摘除后块再标脏：标脏要顺着顺序键找「后一块」，这时找到的才是新的邻居
                markDirty(left)
            }
        }
    }

    /** 把 [index] 处的块一分为二，返回后一块的下标。 */
    private fun split(index: Int): Int {
        val block = blocks[index]
        val text = block.text
        val end = cutInside(text)
        if (end <= 0 || end >= text.length) return index
        val head = text.substring(0, end)
        val tail = text.substring(end)
        block.text = head
        block.wordCount = TextMetrics.countWords(head)
        markDirty(block)
        var pos = block.pos + BLOCK_POS_STEP
        val nextPos = if (index < blocks.lastIndex) blocks[index + 1].pos else block.pos + BLOCK_POS_STEP * 2
        if (pos >= nextPos) {
            renumber()
            pos = block.pos + BLOCK_POS_STEP
        }
        val created = DocumentBlock(0L, pos, tail, TextMetrics.countWords(tail))
        blocks.add(index + 1, created)
        markDirty(created)
        return index + 1
    }

    /** 顺序键空隙用尽时整章按间隔重编号，之后块间插入又留出空间。 */
    private fun renumber() {
        blocks.forEachIndexed { index, block ->
            block.pos = (index + 1) * BLOCK_POS_STEP
            markDirty(block)
        }
    }

    /** 在本块里取切点：优先落在换行之后，找不到就硬切，绝不切开代理对。 */
    private fun cutInside(text: String): Int {
        if (text.length <= BLOCK_TARGET_CHARS) return text.length
        var scan = BLOCK_TARGET_CHARS
        while (scan > BLOCK_MIN_CHARS && text[scan] != '\n') scan--
        var end = if (scan > BLOCK_MIN_CHARS) scan + 1 else BLOCK_TARGET_CHARS
        if (end < text.length && Character.isLowSurrogate(text[end])) end++
        return end.coerceAtMost(text.length)
    }

    /** 在整章文本的 [start] 之后取一个块的结束位置，口径与 [cutInside] 一致。 */
    private fun cutAt(text: String, start: Int): Int {
        val limit = start + BLOCK_TARGET_CHARS
        if (limit >= text.length) return text.length
        var scan = limit
        while (scan > start + BLOCK_MIN_CHARS && text[scan] != '\n') scan--
        var end = if (scan > start + BLOCK_MIN_CHARS) scan + 1 else limit
        if (end < text.length && Character.isLowSurrogate(text[end])) end++
        return end.coerceAtMost(text.length)
    }

    /**
     * 相邻两块之间的接缝：左块末字与右块首字能接成同一个拉丁词时返回 1，否则 0。
     *
     * 单词被块边界切开会被两块各数一次，总字数要把这里多算的那一次扣掉。
     */
    private fun stitchOf(left: DocumentBlock?, right: DocumentBlock?): Int {
        if (left == null || right == null) return 0
        val tail = left.text
        val head = right.text
        if (tail.isEmpty() || head.isEmpty()) return 0
        return if (TextMetrics.continuesToken(tail[tail.length - 1], head[0])) 1 else 0
    }

    /**
     * 块列表中部多了一块之后，只把 [at] 及其右侧的块长前缀和重新叠一遍。
     *
     * 这一笔专门给切刀用：切开一块时正文一个字都没改，只是列表里多了一条边界，
     * 于是插入点左侧的树值、左侧各块的起点全都不受影响——树状数组的第 i 项覆盖的是
     * 它前面那一段区间，只有插入点右侧那些项的下标挪了位、覆盖范围跟着变了。
     * 把右侧的项按新块长重填、再自底向上叠一遍就等价于整章 [recompute]，
     * 成本从整章块数降到插入点之后的块数。章末连着写时插入点就在末尾，这一步几乎是常数。
     *
     * [stitchDelta] 是切点处新增的接缝数（0 或 1）：切点在词中间时两块各把这个词数了一次，
     * 接缝计数加一正好抵掉，总字数因此一个字都不用改。
     *
     * 返回 false 表示树容量不够、必须扩容。扩容是换一个新数组（旧值留在老数组里），
     * 局部重建没有旧值可依，这种情况交给调用方走整章 [recompute]。
     */
    private fun reindexAfterInsert(at: Int, stitchDelta: Int): Boolean {
        val count = blocks.size
        // 容量刚好等于块数时下一块就要扩容，先让出去，别在这里做半截
        if (lengthTree.size <= count) return false
        val inserted = (at + 1).coerceIn(1, count)
        // 右侧各项的下标整体后移了一位、覆盖范围跟着变，初值按新块长重填；
        // 左侧各项的覆盖范围没变，值原样留着
        var node = inserted
        while (node <= count) {
            lengthTree[node] = blocks[node - 1].text.length
            node++
        }
        // 再把子树叠进父项。父项在插入点左侧时，它本来就含着这些子树，不能再加一遍；
        // 只往插入点右侧的父项上叠，就与整章重建得到同一棵前缀树
        node = 1
        while (node <= count) {
            val parent = node + (node and (-node))
            if (parent <= count && parent > at) lengthTree[parent] += lengthTree[node]
            node++
        }
        stitchCount += stitchDelta
        totalChars = prefixLengths(count)
        return true
    }

    /** 重算块起点、总字符数与总字数；跨块拼接的单词扣掉重复计入的那一次。 */
    private fun recompute() {
        // 整章级重建才走这里（装载、分裂、合并、整段改写），块数上万也就一次
        ensureTreeSize(blocks.size)
        lengthTree.fill(0)
        var words = 0
        var stitch = 0
        for (index in blocks.indices) {
            val block = blocks[index]
            lengthTree[index + 1] = block.text.length
            words += block.wordCount
            if (index > 0) {
                val previous = blocks[index - 1].text
                val current = block.text
                if (previous.isNotEmpty() && current.isNotEmpty() &&
                    TextMetrics.continuesToken(previous[previous.length - 1], current[0])
                ) {
                    stitch++
                }
            }
        }
        // 树状数组自底向上一次叠好，比逐块点更新少一个 log
        for (index in 1..blocks.size) {
            val parent = index + (index and (-index))
            if (parent <= blocks.size) lengthTree[parent] += lengthTree[index]
        }
        stitchCount = stitch
        totalChars = prefixLengths(blocks.size)
        totalWords = words - stitch
    }
}
