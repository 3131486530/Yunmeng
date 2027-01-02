package com.Yunmeng.love.core.editor

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle

/** 自动空一行在显示层补的换行符：与正文换行一样只占一行，正文里不写这个字符。 */
private const val BLANK_LINE_TEXT = "\n"

/**
 * 编辑部排版与查找高亮的显示层变换。
 *
 * 全部通过 [OutputTransformation] 在渲染管线里完成，正文本身不写缩进空格、不写空行，
 * 因此字数统计、保存内容、撤销历史都不受排版设置影响，随时开关都能立即还原。
 *
 * - 首行缩进：在段落首行前插入全角空格，只存在于显示文本里，正文不含这些字符，
 *   因此退格删不掉、字数统计也不算，改设置立即还原。
 * - 自动空一行：段落之间在显示层补一个换行，段落之间因此空出一行；
 *   一样只存在于显示文本里，正文不多写任何字符，关掉立即还原。
 * - 查找高亮：按源坐标换算到显示坐标后加背景色，当前命中使用更醒目的颜色。
 */
/**
 * 可增长的 Int 数组，用来替代 ArrayList&lt;Int&gt; 与 ArrayList&lt;IntRange&gt;。
 *
 * 显示层变换在每次输入都会重跑一遍，原来用列表收集段落位置、句首与对话区间，
 * 长篇密集标点的正文每按键要装箱上千个对象，是长文输入发涩的次要来源。
 * 这里用平坦数组收集，读取时按下标取，扫描过程中不产生装箱对象。
 */
private class IntList(initialCapacity: Int = 16) {

    private var buffer = IntArray(if (initialCapacity < 1) 1 else initialCapacity)

    var size: Int = 0
        private set

    fun add(value: Int) {
        if (size == buffer.size) {
            buffer = buffer.copyOf(buffer.size * 2)
        }
        buffer[size] = value
        size++
    }

    operator fun get(index: Int): Int = buffer[index]

    fun toArray(): IntArray = if (size == buffer.size) buffer else buffer.copyOf(size)
}

/**
 * 段落插入点收集器：插入位置、该位置是否额外补一个空行，以及插入后的显示文本增量。
 *
 * 缩进与空行落在同一个插入位置上，位置表与标记表等长，编辑器据此一次 replace 补完。
 */
private class LayoutPoints(initialCapacity: Int = 32) {

    private val positions = IntList(initialCapacity)
    private val gaps = IntList(initialCapacity)

    /** 与 [positions] 等长：该插入点自身新增的字符数。 */
    private val lengths = IntList(initialCapacity)

    /** 所有插入点在显示文本里新增的字符总数。 */
    var insertedLength: Int = 0
        private set

    fun add(position: Int, gap: Boolean, insertLength: Int) {
        positions.add(position)
        gaps.add(if (gap) 1 else 0)
        lengths.add(insertLength)
        insertedLength += insertLength
    }

    fun positionArray(): IntArray = positions.toArray()

    fun gapArray(): BooleanArray = BooleanArray(gaps.size) { gaps[it] != 0 }

    fun lengthArray(): IntArray = lengths.toArray()
}

/**
 * 显示层排版计划：段首缩进的位置表，以及源坐标到显示坐标的换算。
 *
 * 编辑器把这些位置就地插入显示缓冲区，阅读页用同一份计划把整章文本渲染成
 * 带缩进的显示文本，两边排版规则只有这一份实现。
 */
class EditorDisplayLayout internal constructor(
    val sourceLength: Int,
    /** 插入位置（升序）：每个位置插入「可选空行 + 段首缩进」。 */
    private val positions: IntArray,
    /** 与 [positions] 等长，标记该位置插入的是空行（true）还是段首缩进（false）。 */
    private val gapFlags: BooleanArray,
    /** 与 [positions] 等长，各插入点新增的字符数。 */
    private val pointLengths: IntArray,
    /** 每处插入的段首缩进文本，可为空串。 */
    val indentText: String,
    /** 显示文本总长度。 */
    val displayLength: Int,
) {

    /**
     * 每处插入只有两种文本：自动空一行开启时先补一个换行再接段首缩进，否则只有段首缩进。
     *
     * 两份文本各只建一次，插入点共享引用，长篇几千段也不必为每一段新建字符串。
     */
    private val gapText: String = BLANK_LINE_TEXT

    private val indentLength: Int = indentText.length

    /** 前 i 个插入位置累计插入的显示字符数，换算显示坐标时直接查表。 */
    private val prefixLengths: IntArray = IntArray(positions.size + 1).also { prefix ->
        for (index in positions.indices) {
            prefix[index + 1] = prefix[index] + pointLengths[index]
        }
    }

    /** 插入点的数量。 */
    val insertCount: Int get() = positions.size

    /** 第 index 个插入点在源文本里的位置。 */
    fun sourcePosition(index: Int): Int = positions[index]

    /** 第 index 个插入点要插入的文本。 */
    fun insertText(index: Int): String = if (gapFlags[index]) gapText else indentText

    /** 源坐标换算到显示坐标：越过的每一处插入（空行与缩进）都要计入。 */
    fun map(position: Int): Int {
        val clamped = position.coerceIn(0, sourceLength)
        return clamped + prefixLengths[countBefore(clamped)]
    }

    /**
     * 源坐标换算成「光标」的显示坐标，与 [map] 只差一处：
     * 正好压在光标这个位置上的自动空一行不计入，段首缩进仍然计入。
     *
     * 空行是插在段落起点之前那个换行之前（见 appendPoint），因此点击上一段末尾时，
     * 光标的源坐标正好等于那个空行的插入点。若按 [map] 计入，光标会被顶到空行那一行上，
     * 看起来就是「点段末，光标跳到空一行」；而不计入时换算结果正好是上一段行尾。
     * 回车后的新段落起点上只有缩进没有空行，光标必须落在缩进右侧、正文首字之前，
     * 所以缩进照旧计入。
     */
    fun caretMap(position: Int): Int {
        val clamped = position.coerceIn(0, sourceLength)
        // start：位置严格小于 clamped 的插入点数量；end：位置小于等于 clamped 的数量
        val end = countBefore(clamped)
        val start = if (clamped <= 0) 0 else countBefore(clamped - 1)
        var offset = clamped + prefixLengths[start]
        for (index in start until end) {
            if (!gapFlags[index]) offset += pointLengths[index]
        }
        return offset
    }

    /** 按计划把正文渲染成显示文本，阅读页（只读、没有输入缓冲区）用它。 */
    fun render(source: CharSequence): String {
        if (positions.isEmpty()) return source.toString()
        val builder = StringBuilder(displayLength)
        var cursor = 0
        for (index in positions.indices) {
            val position = positions[index]
            if (position > cursor) builder.append(source, cursor, position)
            builder.append(if (gapFlags[index]) gapText else indentText)
            cursor = position
        }
        if (cursor < sourceLength) builder.append(source, cursor, sourceLength)
        return builder.toString()
    }

    /**
     * 位置自身及其之前的插入点数量（含自身插入：光标停在段首时落在缩进右侧）。
     *
     * 注意：插入点数组在 `\r\n` 与空段落混排的场景下并非严格升序
     * （空行要插在 `\r` 之前，可以落在前一个插入点左侧），
     * 所以坐标换算只能走这里的二分查找，不能改成按顺序推进的游标。
     */
    private fun countBefore(position: Int): Int {
        var low = 0
        var high = positions.size - 1
        var count = 0
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (positions[middle] <= position) {
                count = middle + 1
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return count
    }
}

/**
 * [EditorDisplayTransformation.styledDisplay] 的成果：一份可直接交给文本组件渲染的着色正文，
 * 以及这份正文对应的插入点表（只读块点击定位要拿它把显示坐标反查回源坐标）。
 */
class StyledDisplay(
    val text: AnnotatedString,
    val layout: EditorDisplayLayout,
)

/**
 * 活动块最近一帧显示布局的缓存。
 *
 * 显示变换在测量阶段已经把整块正文扫了一遍、建好插入点表；光标图层要的是同一份
 * 「源坐标 → 显示坐标」换算，若它自己再调一次 [EditorDisplayTransformation.displayLayoutOf]，
 * 同一段正文每按一个键就要被扫两遍、两套坐标数组各建一次。这里把变换算出的那份留下，
 * 光标图层按「正文内容 + 缩进设置」核对后直接复用，只做一次二分换算。
 *
 * 只留一份：活动块一次只有一块，留多份只是白占内存。命中不了（换块后第一帧、
 * 缩进设置刚改）就返回 null，由调用方照旧自己算一遍，正确性不依赖缓存。
 */
class EditorDisplayLayoutCache {

    private var source: CharSequence? = null
    private var indentChars = 0
    private var blankLine = false
    private var continues = false
    private var layout: EditorDisplayLayout? = null

    fun put(
        source: CharSequence,
        indentChars: Int,
        blankLine: Boolean,
        continuesParagraph: Boolean,
        layout: EditorDisplayLayout,
    ) {
        this.source = source
        this.indentChars = indentChars
        this.blankLine = blankLine
        this.continues = continuesParagraph
        this.layout = layout
    }

    /** 正文与排版设置都与缓存一致时返回那份布局，否则返回 null。 */
    fun layoutFor(
        source: CharSequence,
        indentChars: Int,
        blankLine: Boolean,
        continuesParagraph: Boolean = false,
    ): EditorDisplayLayout? {
        val cached = layout ?: return null
        if (this.indentChars != indentChars || this.blankLine != blankLine) return null
        // 续接标记也是排版输入之一：它一变，块首的缩进与空行就跟着变，旧布局不能再用
        if (this.continues != continuesParagraph) return null
        val stored = this.source ?: return null
        if (stored.length != source.length) return null
        var index = 0
        while (index < stored.length) {
            if (stored[index] != source[index]) return null
            index++
        }
        return cached
    }
}

/**
 * 只读块渲染成果缓存：正文与样式都没变的块，滚回来不必再扫一遍、再着一次色。
 *
 * 只读块的成果（着好色的显示文本 + 插入点表）由 [EditorDisplayTransformation.styledDisplay]
 * 现算：整块扫一遍找插入点，再按句首与对话逐段上色，最后拼出一份 [AnnotatedString]。
 * 这份成果只取决于「本块正文 + 显示设置」，与滚动位置、列表复用、相邻块改动都无关；
 * 但块项离开视野后组合被销毁、remember 随之作废，滚回来又要从头算一遍，
 * 查找面板开关、切块后再回到前一块同样会整屏重算。块越多、越常上下翻，重复越明显。
 *
 * 这里按块的稳定标识 [BlockDocument.uid] 留一份成果，键是「块版本 + 正文指纹 + 显示变换实例」：
 * - 块版本变了说明正文改过，重新算；
 * - 正文 hash 与长度再核一遍，防止有改写路径没推进版本号时读到旧成果；
 * - 显示变换按设置 remember，设置一改就是另一个实例，引用不等即全部重算。
 *
 * 查找高亮不进这份缓存：命中区间随查询词与当前命中变，进缓存只会不停失效。调用方在
 * 有命中时绕过缓存直接现算。
 */
class EditorRenderCache(private val capacity: Int = 64) {

    private class Slot {
        var transformation: EditorDisplayTransformation? = null
        var revision = -1
        var textHash = 0
        var textLength = -1
        var display: StyledDisplay? = null
        var stamp = 0L
    }

    /**
     * 块标识 → 该块最近一次的渲染成果，同一块只留一份。
     *
     * 键从块下标换成稳定标识：活动块写满上限会在光标一侧切一刀，新块插进列表中部，
     * 插入点之后每一块的下标都整体后移一位。拿下标当键，切完这一刀缓存就整体错位——
     * 第 i 项取到的是原来第 i 项的成果，版本号/正文指纹对不上必然落空，
     * 于是切开之后那一帧，一屏十几块全部重扫样式、重拼着色正文，滚动位置也跟着跳。
     * 每两三百字就切一刀，这一下顿挫是写作时最容易察觉到的那一类。
     * 换成 uid 后，切刀只让新块与真正改过的那一块失效，其余块原样命中。
     */
    private val slots = HashMap<Long, Slot>(capacity * 2)

    /** 使用次序：只用来在缓存满时挑出最久没用过的那一份。 */
    private var stamp = 0L

    /** 取这一块的渲染成果：命中就直接复用，否则现算一份留下。只在不涉及查找高亮时调用。 */
    fun styledFor(
        blockUid: Long,
        revision: Int,
        text: String,
        transformation: EditorDisplayTransformation,
    ): StyledDisplay {
        // String 的 hash 由字符串自己记住，重复取只是读一个字段，不重新扫正文
        val hash = text.hashCode()
        val length = text.length
        val hit = slots[blockUid]
        if (hit != null && hit.transformation === transformation &&
            hit.revision == revision && hit.textHash == hash && hit.textLength == length
        ) {
            hit.stamp = ++stamp
            return hit.display!!
        }
        val display = transformation.styledDisplay(text)
        val slot = hit ?: Slot().also { slots[blockUid] = it }
        slot.transformation = transformation
        slot.revision = revision
        slot.textHash = hash
        slot.textLength = length
        slot.display = display
        slot.stamp = ++stamp
        if (slots.size > capacity) evictOldest()
        return display
    }

    /** 满了丢一份最久没用的：一屏十几二十块，留 64 份足够来回翻看。 */
    private fun evictOldest() {
        var oldestKey = 0L
        var oldestStamp = Long.MAX_VALUE
        for ((key, slot) in slots) {
            if (slot.stamp < oldestStamp) {
                oldestStamp = slot.stamp
                oldestKey = key
            }
        }
        slots.remove(oldestKey)
    }
}

class EditorDisplayTransformation(
    private val firstLineIndentChars: Int = 0,
    /** 自动空一行：段落之间由显示层多渲染一个空行，正文不写空行字符。 */
    private val autoBlankLine: Boolean = false,
    private val matches: List<FindMatch> = emptyList(),
    private val activeMatch: FindMatch? = null,
    private val matchColor: Color = Color.Unspecified,
    private val activeMatchColor: Color = Color.Unspecified,
    private val sentenceLeadStyle: SpanStyle? = null,
    private val dialogueHighlight: Boolean = false,
    private val dialogueColor: Color = Color.Unspecified,
    /**
     * 专注模式的当前段落范围。
     *
     * 这里收的是「取值函数」而不是取好的值：传值的话调用方必须在组合阶段读那个状态，
     * 正文每敲一个字都会让整个活动块的组合作用域作废重来——重建本对象、
     * 重新组合输入框的全部参数、再带着新对象重测一遍。而段落范围只有下面的
     * [transformOutput]（测量阶段）才用得到，改成函数以后组合阶段一次都不碰，
     * 读取发生在测量阶段，值没变就不会引起任何额外测量。
     */
    private val focusRangeOf: (() -> ParagraphRange?)? = null,
    private val dimColor: Color = Color.Unspecified,
    /** 算出这一帧的插入点表后顺手留给光标图层复用，省掉同一段正文的第二次整块扫描。 */
    private val layoutCache: EditorDisplayLayoutCache? = null,
    /**
     * 本块首行是否接着上一块的段落排（本块被切在段中间时为真）。
     *
     * 块按段切分时首行当然是新段首；可块超长又找不到换行时会被硬切一刀，切出来的后一块
     * 首行仍在上一段中间。这时若还按段首处理，显示层就会在块的第一个字前面补一个缩进、
     * 上面再补一行空行，一整段正文被切成两截、后一截顶着缩进另起一段的样子。
     * 续接时同时不认「首字是句首」：它在原文里明明接着上一段最后一个字。
     */
    private val continuesParagraph: Boolean = false,
) : OutputTransformation {

    override fun TextFieldBuffer.transformOutput() {
        // 排版与样式全都关闭时（无段首缩进、无自动空一行、无句首强调、无对话高亮、
        // 无专注淡化、没有查找命中），显示文本与源文本逐字相同：这时连正文快照都不必取，
        // 直接返回。以前无论开没开这些功能，每按一键都要先复制一份整段正文，
        // 纯写字（关掉全部排版装饰）的用户等于白付一次全块拷贝。
        val hasLayoutWork = firstLineIndentChars > 0 || autoBlankLine
        // 与正文无关、只取决于样式设置的那几项先算：纯写字且装饰全关时，一步都不必往下走
        val hasStaticStyleWork = sentenceLeadStyle != null ||
            (dialogueHighlight && dialogueColor.isSpecified) ||
            matches.isNotEmpty()
        // 专注淡化要按当前段落范围判断，范围只有这一层读得到
        val dimWanted = dimColor.isSpecified && focusRangeOf != null
        if (!hasLayoutWork && !hasStaticStyleWork && !dimWanted) return
        val focusRange = if (dimWanted) focusRangeOf?.invoke() else null
        // 段落范围要是空（整块都是当前段落），淡化这一项就是不存在的活，
        // 不必为它取正文快照、扫一遍插入点
        if (!hasLayoutWork && !hasStaticStyleWork &&
            (focusRange == null || focusRange.isEmpty)
        ) {
            return
        }

        // 必须先取不可变快照：asCharSequence() 是缓冲区实时视图，下面 replace() 插入缩进后
        // 长度会随之变化，若继续持有视图，句首/对话判定拿到的就是插入后的显示坐标，
        // 再经 map() 换算会二次叠加缩进偏移，表现为放大与着色整体后移若干字。
        val source: CharSequence = asCharSequence().toString()
        val sourceLength = source.length
        if (sourceLength == 0) {
            // 空章节同样要看到段首缩进：正文一个字都没有时也把缩进渲染出来。
            // 但续接上一段的空块不是新段落，补缩进只会多出一个空行缩进
            if (firstLineIndentChars > 0 && !continuesParagraph) {
                replace(0, 0, INDENT_CHAR.toString().repeat(firstLineIndentChars))
            }
            return
        }

        // 排版插入点与句首/对话判定都只看字符本身，原来各扫一遍全文（长章节每按键两遍），
        // 这里合并成一次遍历：排版必须扫到全文，句首与对话顺路收集，结果与分别扫描逐项一致。
        val leadStyle = sentenceLeadStyle
        val needDialogue = dialogueHighlight && dialogueColor.isSpecified
        val scan = scanLayoutAndStyles(
            source = source,
            indentChars = firstLineIndentChars,
            autoBlankLine = autoBlankLine,
            collectLeads = leadStyle != null,
            collectDialogue = needDialogue,
            startsMidParagraph = continuesParagraph,
        )
        val layout = scan.layout
        // 这一份插入点表同时留给光标图层：同一段正文不必再被扫一遍、再建一套坐标数组
        layoutCache?.put(source, firstLineIndentChars, autoBlankLine, continuesParagraph, layout)

        // 倒序逐点插入「空行 + 缩进」，每一处都是明确的局部插入，不做整篇一次性替换：
        // 整篇 replace(0, length, ...) 会被框架记为「全文一段变动」，显示坐标与源坐标的映射随之退化，
        // 点击正文定位、长按选词、选区拖动全部错乱（点击后光标不动、长按直接全选）。
        // 光标在源文本里的坐标必须在插入之前取：replace 之后缓冲区里已经是显示坐标了。
        // 这里不再改写 selection：空行已经插在段落起点左侧（见 appendPoint），
        // 光标按框架默认换算就落在空行下面、缩进之前，回车当场就能看到新段落与空行；
        // 反而不能把光标推到缩进右侧——那样退格删的是插进去的缩进（正文一个字都没少），
        // 段首退格就并不到上一段末尾了。
        for (insertIndex in layout.insertCount - 1 downTo 0) {
            val position = layout.sourcePosition(insertIndex)
            replace(position, position, layout.insertText(insertIndex))
        }

        fun map(position: Int): Int = layout.map(position)

        // 句首强调：每个句子的第一个字按传入样式强调（默认只加字重、不改字号），
        // 先于对话高亮与专注模式淡化应用，
        // 因此非当前段落的句首仍会被淡化，不会抢走专注模式的视觉焦点。
        if (leadStyle != null) {
            var leadApplied = 0
            // 句首必然是单字，收集结果直接是源下标，省掉区间对象装箱
            val leadPositions = scan.sentenceLeads
            for (leadPosition in leadPositions) {
                if (leadApplied >= MAX_SENTENCE_LEADS) break
                val leadStart = map(leadPosition)
                val leadEnd = map(leadPosition + 1)
                if (leadEnd > leadStart) {
                    addStyle(leadStyle, leadStart, leadEnd)
                    leadApplied++
                }
            }
        }

        // 专注模式：只把当前段落以外的文字颜色压暗，字号、字宽、行高一律不动，
        // 因此不会引起任何排版位移；段落范围为空或全文都属当前段落时完全不淡化。
        val range = focusRange
        if (range != null && !range.isEmpty && dimColor.isSpecified) {
            val focusStart = range.start.coerceIn(0, sourceLength)
            val focusEnd = range.endExclusive.coerceIn(focusStart, sourceLength)
            // 淡化只有一种颜色，样式建一次复用：原来两处 addStyle 各新建一个 SpanStyle
            val dimStyle = SpanStyle(color = dimColor)
            if (focusStart > 0) {
                addStyle(dimStyle, map(0), map(focusStart))
            }
            if (focusEnd < sourceLength) {
                addStyle(dimStyle, map(focusEnd), map(sourceLength))
            }
        }

        // 对话高亮：放在专注模式淡化之后应用，引号内的文字始终显示对话色，
        // 不会被淡化压成与正文一样的灰黑，保证对话在任意模式下都能分辨。
        if (needDialogue) {
            val ranges = scan.dialogueRanges
            var applied = 0
            // 对话色只有一种，样式建一次：原来每个对话区间都新建一个 SpanStyle，最多五百个
            val dialogueStyle = SpanStyle(color = dialogueColor)
            // 平坦数组按 [open, close] 成对存放，两两前进；
            // 引号可以嵌套（「……【……】……」，内层先闭合先产出），区间起点并非严格升序，
            // 所以坐标换算只能走二分查找 [map]，不能按顺序推进。
            var pairIndex = 0
            while (pairIndex + 1 < ranges.size && applied < MAX_DIALOGUE_RANGES) {
                val start = map(ranges[pairIndex])
                val endExclusive = map(ranges[pairIndex + 1] + 1)
                if (endExclusive > start) {
                    addStyle(dialogueStyle, start, endExclusive)
                    applied++
                }
                pairIndex += 2
            }
        }

        if (matches.isEmpty()) return

        var drawn = 0
        // 命中高亮只有「普通」与「当前」两种颜色，各建一次复用；
        // 原来每个命中都新建 SpanStyle，最多两千个。
        val matchStyle = if (matchColor.isSpecified) SpanStyle(background = matchColor) else null
        val activeMatchStyle =
            if (activeMatchColor.isSpecified) SpanStyle(background = activeMatchColor) else null
        for (match in matches) {
            if (drawn >= MAX_HIGHLIGHTED_MATCHES) break
            val isActive = activeMatch != null && match.start == activeMatch.start && match.end == activeMatch.end
            val style = if (isActive) activeMatchStyle else matchStyle
            if (style != null) {
                addStyle(
                    style,
                    map(match.start),
                    map(match.end),
                )
            }
            drawn++
        }
    }

    /**
     * 只读块用：把「显示层要插入的空行与缩进 + 要着的颜色」一次算成可直接渲染的成果。
     *
     * [transformOutput] 走的是输入缓冲区那条路——在缓冲区上逐点 `replace` 插入、用 `addStyle` 上色，
     * 只有 state 形态的输入框才吃这套变换。只读块改用普通文本组件渲染（省掉每块一整套输入框管线），
     * 就必须自己把同一件事做出来：这里读的是同一次 [scanLayoutAndStyles] 扫描、同一套坐标换算
     * [EditorDisplayLayout.map]、同一批上限常量与同一种插入文本，因此两条路排出来的行、缩进、
     * 空行与颜色逐字一致，不会出现「只读块和正在写的那块排版不一样」。
     *
     * 顺手把这份插入点表带出去：只读块的点击定位要拿它反查源坐标，
     * 同一段正文不必再为点击换算扫第二遍。
     */
    fun styledDisplay(source: CharSequence): StyledDisplay {
        val indentChars = firstLineIndentChars
        val leadStyle = sentenceLeadStyle
        val needDialogue = dialogueHighlight && dialogueColor.isSpecified
        val scan = scanLayoutAndStyles(
            source = source,
            indentChars = indentChars,
            autoBlankLine = autoBlankLine,
            collectLeads = leadStyle != null,
            collectDialogue = needDialogue,
            startsMidParagraph = continuesParagraph,
        )
        val layout = scan.layout
        // 与 transformOutput 的空章节特例一致：一个字都没有时只渲染段首缩进，不补自动空行，
        // 否则只读块会比活动块多出一整行。空块不可能有句首、对话或命中，
        // 直接返回也就没有后续坐标越界的可能
        if (source.isEmpty()) {
            val prefix = if (indentChars > 0 && !continuesParagraph) {
                INDENT_CHAR.toString().repeat(indentChars)
            } else {
                ""
            }
            return StyledDisplay(AnnotatedString(prefix), layout)
        }
        // 显示文本必须和活动块那条路逐字等价，所以这里不交给 [EditorDisplayLayout.render]：
        // 插入点数组在「\r\n 与空段落混排」时并非严格升序（空行要插在 \r 之前，
        // 可以落在前一个插入点左侧），render 按数组正序推进游标，遇到回退的点会把
        // 已输出的正文再吐一遍。活动块走的是倒序逐点插入，这里照抄同一套顺序。
        val display = StringBuilder(source)
        var insertIndex = layout.insertCount - 1
        while (insertIndex >= 0) {
            display.insert(layout.sourcePosition(insertIndex), layout.insertText(insertIndex))
            insertIndex--
        }
        val builder = AnnotatedString.Builder(display.toString())
        if (leadStyle != null) {
            var leadApplied = 0
            // 句首必然是单字，收集结果直接是源下标，省掉区间对象装箱
            val leadPositions = scan.sentenceLeads
            for (leadPosition in leadPositions) {
                if (leadApplied >= MAX_SENTENCE_LEADS) break
                val leadStart = layout.map(leadPosition)
                val leadEnd = layout.map(leadPosition + 1)
                if (leadEnd > leadStart) {
                    builder.addStyle(leadStyle, leadStart, leadEnd)
                    leadApplied++
                }
            }
        }
        if (needDialogue) {
            val ranges = scan.dialogueRanges
            var applied = 0
            // 对话色只有一种，样式建一次复用
            val dialogueStyle = SpanStyle(color = dialogueColor)
            // 平坦数组按 [open, close] 成对存放，引号可嵌套，区间起点并非严格升序，
            // 所以坐标换算只能走二分，不能按顺序推进
            var pairIndex = 0
            while (pairIndex + 1 < ranges.size && applied < MAX_DIALOGUE_RANGES) {
                val start = layout.map(ranges[pairIndex])
                val endExclusive = layout.map(ranges[pairIndex + 1] + 1)
                if (endExclusive > start) {
                    builder.addStyle(dialogueStyle, start, endExclusive)
                    applied++
                }
                pairIndex += 2
            }
        }
        if (matches.isNotEmpty()) {
            val matchStyle = if (matchColor.isSpecified) SpanStyle(background = matchColor) else null
            val activeMatchStyle =
                if (activeMatchColor.isSpecified) SpanStyle(background = activeMatchColor) else null
            var drawn = 0
            for (match in matches) {
                if (drawn >= MAX_HIGHLIGHTED_MATCHES) break
                val isActive = activeMatch != null &&
                    match.start == activeMatch.start && match.end == activeMatch.end
                val spanStyle = if (isActive) activeMatchStyle else matchStyle
                if (spanStyle != null) {
                    builder.addStyle(spanStyle, layout.map(match.start), layout.map(match.end))
                }
                drawn++
            }
        }
        return StyledDisplay(builder.toAnnotatedString(), layout)
    }

    companion object {

        /**
         * 把源坐标换算成光标的显示坐标。
         *
         * 段首缩进与自动空一行都是显示层插入的，显示文本比源文本长，自绘光标等覆盖层必须用同一套换算，
         * 否则光标会落在上一行或偏移一个字符。这里走 [EditorDisplayLayout.caretMap]：
         * 压在光标这个位置上的空行不计入（点击段末时不会跳到空行那一行），缩进计入（停在缩进右侧）。
         */
        fun displayOffset(
            source: CharSequence,
            position: Int,
            indentChars: Int = 0,
            autoBlankLine: Boolean = false,
            startsMidParagraph: Boolean = false,
        ): Int = displayLayoutOf(
            source = source,
            indentChars = indentChars,
            autoBlankLine = autoBlankLine,
            startsMidParagraph = startsMidParagraph,
        ).caretMap(position)

        /**
         * 生成显示层排版计划：段首缩进与自动空一行的插入位置，以及源坐标到显示坐标的换算。
         *
         * 编辑器走 [OutputTransformation] 就地插入，阅读页是只读文本，用同一份计划渲染，
         * 两边排版必须落在同一处，否则同一章节在写作台与阅读页的排版会分叉。
         *
         * [startsMidParagraph] 为真时首行不算段落起点：块被硬切在段中间，首行还属于上一段。
         */
        fun displayLayoutOf(
            source: CharSequence,
            indentChars: Int,
            includeTrailingParagraph: Boolean = true,
            autoBlankLine: Boolean = false,
            startsMidParagraph: Boolean = false,
        ): EditorDisplayLayout {
            val indentText = indentTextOf(indentChars)
            val points = layoutPoints(
                source = source,
                includeTrailingParagraph = includeTrailingParagraph,
                autoBlankLine = autoBlankLine,
                indentLength = indentText.length,
                startsMidParagraph = startsMidParagraph,
            )
            return EditorDisplayLayout(
                sourceLength = source.length,
                positions = points.positionArray(),
                gapFlags = points.gapArray(),
                pointLengths = points.lengthArray(),
                indentText = indentText,
                displayLength = source.length + points.insertedLength,
            )
        }

        /** 一次遍历同时得到的排版插入点与显示样式信息。 */
        class DisplayLayoutScan(
            val layout: EditorDisplayLayout,
            val sentenceLeads: IntArray,
            val dialogueRanges: IntArray,
        )

        /**
         * 一次遍历同时构建排版插入点并收集句首与对话区间。
         *
         * 显示变换每次输入都要「按段落收插入点」再「按句首/对话收样式」，两件事都只看字符本身。
         * 原来各扫一遍全文，长章节每按键扫两遍；插入点必须扫到全文，句首与对话顺路收集即可，
         * 合并后每按键只剩一遍。结果与分别调用 [displayLayoutOf]（末尾段落计入）与
         * [scanDisplayStyles] 逐项一致：句首收满后只停句首收集，对话仍扫到全文。
         */
        fun scanLayoutAndStyles(
            source: CharSequence,
            indentChars: Int,
            autoBlankLine: Boolean,
            collectLeads: Boolean,
            collectDialogue: Boolean,
            includeTrailingParagraph: Boolean = true,
            /** 首行续接上一段：块首不算段落起点，也不认首字为句首。 */
            startsMidParagraph: Boolean = false,
        ): DisplayLayoutScan {
            val indentText = indentTextOf(indentChars)
            val indentLength = indentText.length
            val n = source.length
            val points = LayoutPoints()
            val leads = IntList(16)
            val ranges = IntList(8)
            // 一对引号至少要「左 + 内容 + 右」三个字符，短于此不必找对话区间
            val dialogueEnabled = collectDialogue && n >= 3
            val opens = if (dialogueEnabled) IntArray(DIALOGUE_OPEN_CHARS.size) { -1 } else EMPTY_INTS
            // 续接上一段时首字既不是新段首也不是新句首：它在原文里接着上一块最后一个字
            var expectLead = !startsMidParagraph
            var atParagraphStart = !startsMidParagraph
            var index = 0
            while (index <= n) {
                if (index == n) {
                    // 回车后停在段落开头的那个「等待输入的段落」同样要插缩进
                    if (atParagraphStart && includeTrailingParagraph) {
                        appendPoint(points, source, index, autoBlankLine, indentLength)
                    }
                    break
                }
                val char = source[index]
                if (collectLeads && leads.size < MAX_SENTENCE_LEADS) {
                    if (char == '\n' || char == '\r') {
                        expectLead = true
                    } else if (isSentenceTerminator(char)) {
                        expectLead = true
                    } else if (!isLeadPadding(char) && !isQuoteBracket(char)) {
                        // 引号与括号本身不放大，也不消耗句首标记，让后面的第一个正文字顶上
                        if (expectLead) {
                            leads.add(index)
                            expectLead = false
                        }
                    }
                }
                if (dialogueEnabled) {
                    val slot = dialogueSlotOf(char)
                    if (slot >= 0) {
                        val openChar = DIALOGUE_OPEN_CHARS[slot]
                        val closeChar = DIALOGUE_CLOSE_CHARS[slot]
                        val paired = opens[slot]
                        if (char == openChar) {
                            if (openChar == closeChar) {
                                // 英文直引号左右同形，先出现的当左引号，配到就成区间
                                if (paired < 0) {
                                    opens[slot] = index
                                } else {
                                    appendDialogueRange(ranges, source, paired, index)
                                    opens[slot] = -1
                                }
                            } else if (paired < 0) {
                                // 同类左引号重复出现时不顶掉已有起点
                                opens[slot] = index
                            }
                        } else if (char == closeChar && paired >= 0) {
                            appendDialogueRange(ranges, source, paired, index)
                            opens[slot] = -1
                        }
                    }
                }
                when (char) {
                    // \r 不参与段落判定，段落起点只认 \n，\r\n 里的 \n 照常处理
                    '\r' -> index++
                    '\n' -> {
                        if (atParagraphStart) appendPoint(points, source, index, autoBlankLine, indentLength)
                        atParagraphStart = true
                        index++
                    }
                    else -> {
                        if (atParagraphStart) {
                            if (!isIndentChar(char)) {
                                appendPoint(points, source, index, autoBlankLine, indentLength)
                            }
                            atParagraphStart = false
                        }
                        index++
                    }
                }
            }
            val layout = EditorDisplayLayout(
                sourceLength = n,
                positions = points.positionArray(),
                gapFlags = points.gapArray(),
                pointLengths = points.lengthArray(),
                indentText = indentText,
                displayLength = n + points.insertedLength,
            )
            return DisplayLayoutScan(
                layout = layout,
                sentenceLeads = if (collectLeads) leads.toArray() else EMPTY_INTS,
                dialogueRanges = if (dialogueEnabled) ranges.toArray() else EMPTY_INTS,
            )
        }

        /**
         * 段落首行位置：正文起点与每个换行之后，且该行本身没有手打空白。
         *
         * 空段落（连续换行形成的空行）与正文末尾的空段落同样算段落起点，
         * 这样新建章节或回车换行后，还没输入任何字就已经看到缩进，不需要先打字才出现。
         * 手打过缩进的段落不再叠加，避免显示层缩进和正文空白叠成两份。
         */
        fun paragraphIndents(source: CharSequence): IntArray = layoutPoints(
            source = source,
            includeTrailingParagraph = true,
            autoBlankLine = false,
            indentLength = 1,
        ).positionArray()

        /**
         * 收集段落插入点：段首缩进的落点，以及自动空一行要额外补的那个空行。
         *
         * 缩进与空行落在同一个插入位置上，编辑器一次 replace 就能同时补上，
         * 插入次数不会因为开了自动空一行而翻倍。
         */
        private fun layoutPoints(
            source: CharSequence,
            includeTrailingParagraph: Boolean,
            autoBlankLine: Boolean,
            indentLength: Int,
            /** 首行续接上一段：块首不是段落起点，第一行不插缩进也不补空行。 */
            startsMidParagraph: Boolean = false,
        ): LayoutPoints {
            val points = LayoutPoints()
            val n = source.length
            var index = 0
            var atParagraphStart = !startsMidParagraph
            while (index <= n) {
                if (index == n) {
                    // 回车后停在段落开头的那个「等待输入的段落」同样要插缩进：
                    // 光标所在段落一换行就显示缩进与空行，不必先打一个字才冒出来。
                    // 阅读页整章文本末尾同样有一个换行，那一行没有正文，由调用方关掉。
                    if (atParagraphStart && includeTrailingParagraph) {
                        appendPoint(points, source, index, autoBlankLine, indentLength)
                    }
                    break
                }
                val char = source[index]
                if (char == '\r') {
                    index++
                    continue
                }
                if (char == '\n') {
                    if (atParagraphStart) appendPoint(points, source, index, autoBlankLine, indentLength)
                    atParagraphStart = true
                    index++
                    continue
                }
                if (atParagraphStart) {
                    if (!isIndentChar(char)) {
                        appendPoint(points, source, index, autoBlankLine, indentLength)
                    }
                    atParagraphStart = false
                }
                index++
            }
            return points
        }

        private fun appendPoint(
            points: LayoutPoints,
            source: CharSequence,
            position: Int,
            autoBlankLine: Boolean,
            indentLength: Int,
        ) {
            if (autoBlankLine && needsBlankLineAt(source, position)) {
                // 空行一律插在「段落起点之前那个换行之前」，也就是严格落在段落起点左侧，
                // 不插在段落起点上，更不插在上一段的正文之后。
                //
                // 段落起点正是回车后光标所在的源坐标：插在段落起点上时，插入点与光标同位，
                // 框架换算会把光标留在插入内容之前，回车换出来的新段落就贴着上一段，
                // 空行像是没出来，打上第一个字才跳下去——这就是「输入内容才空一行」。
                // 插到段落起点左侧后，光标被空行推到下一行，回车当场就落在空行下面。
                //
                // 也不能插在段落起点左侧之后再让光标算进去：点击上一段末尾时，
                // 光标的源坐标正好是这个插入点，按「含本位置插入」换算会把光标顶到空行那一行，
                // 表现为点段末光标跳到下一行。所以光标换算单独走 caretMap，这一处不计入。
                points.add(
                    lineBreakBefore(source, position),
                    gap = true,
                    insertLength = BLANK_LINE_TEXT.length,
                )
            }
            if (indentLength > 0) {
                points.add(position, gap = false, insertLength = indentLength)
            }
        }

        /**
         * 正文末尾那个换行在源文本里的下标：自动空一行的空行要插在它之前。
         *
         * 只在「等待输入的段落」（段落起点正好是正文末尾、与光标同位）这一处使用，
         * 其余段落仍插在段落起点上。返回的下标一定严格小于正文长度，插入后光标必然右移。
         */
        private fun lineBreakBefore(source: CharSequence, position: Int): Int {
            if (position <= 0 || position > source.length) return position
            if (source[position - 1] != '\n') return position
            // 兼容正文里可能出现的 \r\n：空行插在 \r 之前，不把一对换行拆开。
            if (position - 1 > 0 && source[position - 2] == '\r') return position - 2
            return position - 1
        }

        /**
         * 这个段落前面要不要由显示层补一个空行。
         *
         * 判据只有一条：这个段落的起点紧跟在一个换行之后。
         * 不再看「这一行本身是不是空行」、也不再跳过「前面已经有连续换行」：
         * 回车正好是在两段之间留下连续两个换行，一按连续换行跳过，新换出来的段落
         * 下面那一段就紧贴着它；等你在新段落里打上第一个字，连续换行变成单个换行，
         * 空行才补出来，整段文字跟着往下跳——这就是「输入内容才空一行」。
         * 空段落自己也吃这一行：空段落本身占一行，它的上下各空一行，
         * 把字打进这个空段落后，上下空行的位置不变，光标下面那一行不会跳。
         */
        private fun needsBlankLineAt(source: CharSequence, position: Int): Boolean {
            if (position <= 0 || position > source.length) return false
            return source[position - 1] == '\n'
        }

        /** 显示层缩进使用的字符：全角空格，与中文正文的段首缩进宽度一致。 */
        const val INDENT_CHAR = '\u3000'

        /**
         * 段首缩进文本缓存。
         *
         * 缩进宽度只有设置里那几种取值，原来每次变换都 repeat 一次新字符串（每按键一次分配）；
         * 常用宽度直接取常量，超出范围的再按需生成，不改变显示结果。
         */
        private val INDENT_TEXTS: Array<String> = Array(9) { count ->
            if (count == 0) "" else INDENT_CHAR.toString().repeat(count)
        }

        /** 取指定宽度的段首缩进文本。 */
        fun indentTextOf(indentChars: Int): String =
            if (indentChars in INDENT_TEXTS.indices) INDENT_TEXTS[indentChars]
            else if (indentChars <= 0) ""
            else INDENT_CHAR.toString().repeat(indentChars)


        /** 单次最多绘制的命中高亮数量，避免长篇正文里单字查找拖慢每一帧。 */
        const val MAX_HIGHLIGHTED_MATCHES = 2_000

        /** 单次最多着色的对话区间数量，长篇对话密集的章节也不会拖慢每一帧。 */
        const val MAX_DIALOGUE_RANGES = 500

        /** 单章最多放大的句首字数，长篇密集标点也不会拖慢每一帧。 */
        const val MAX_SENTENCE_LEADS = 3_000

        /** 分句标点：中文逗号句号到省略号，英文只留 ,;:!? 以免把小数点当成句末。 */
        val SENTENCE_TERMINATORS: Set<Char> =
            setOf('，', '。', '；', '：', '！', '？', '…', ',', ';', ':', '!', '?')

        /** 引号与括号：本身不放大，取它们后面第一个正文字作为句首。 */
        val QUOTE_BRACKETS: Set<Char> = setOf(
            '「', '」', '『', '』', '“', '”', '‘', '’', '"', '【', '】', '《', '》', '（', '）',
        )

        /** 左引号到右引号的映射，英文直引号左右同形。 */
        val LEFT_TO_RIGHT: Map<Char, Char> = mapOf(
            '「' to '」',
            '『' to '』',
            '“' to '”',
            '‘' to '’',
            '"' to '"',
            '【' to '】',
            '《' to '》',
            '（' to '）',
        )

        /** 右引号到左引号的反查表，用于闭合时找回起点。 */
        val RIGHT_TO_LEFT: Map<Char, Char> = LEFT_TO_RIGHT.entries
            .filter { it.key != it.value }
            .associate { it.value to it.key }

        /**
         * 引号对按槽位展开：左字符、右字符、字符到槽位的映射。
         *
         * 对话着色在每次输入都会全量扫一遍正文，原来每按键新建一个 HashMap 记录未闭合左引号，
         * 这里改成「字符一次查表拿到槽位、槽位定长数组记录位置」，扫描期间不再产生任何容器对象。
         * 必须声明在 [LEFT_TO_RIGHT] 之后：companion object 的属性按声明顺序初始化。
         */
        val DIALOGUE_OPEN_CHARS: CharArray = LEFT_TO_RIGHT.keys.toCharArray()

        val DIALOGUE_CLOSE_CHARS: CharArray = LEFT_TO_RIGHT.values.toCharArray()

        val DIALOGUE_SLOT: Map<Char, Int> = buildMap {
            LEFT_TO_RIGHT.entries.forEachIndexed { slot, entry ->
                put(entry.key, slot)
                put(entry.value, slot)
            }
        }

        /*
         * 逐字符判定统一走下面这几个函数，不再用 Set<Char> / Map<Char, Int> 查询。
         *
         * Kotlin 的 Char 装箱没有任何缓存，`char in set` 等于每次分配一个 Integer 再算一遍哈希，
         * `map[char]` 同理。显示变换在每次输入、每次测量、每块滚动进入时都要把正文逐字符扫一遍，
         * 上面这几份集合正好都在扫描循环体里各被查一次——块长 128 时一次按键就是好几百次装箱
         * 与哈希，而且全部落在输入响应这条路径上。改成 when 分派后编译成紧凑的查表跳转，
         * 一次比较就出结果，扫描期间不再产生任何对象。
         *
         * 集合本身保留给阅读页与外部调用方做静态对照，语义必须与下面的函数逐项一致：
         * companion object 构建时用 init 块对照一遍，改动任何一边都会立刻暴露。
         */

        /** 分句标点，与 [SENTENCE_TERMINATORS] 逐项一致。 */
        fun isSentenceTerminator(char: Char): Boolean = when (char) {
            '，', '。', '；', '：', '！', '？', '…', ',', ';', ':', '!', '?' -> true
            else -> false
        }

        /** 引号与括号，与 [QUOTE_BRACKETS] 逐项一致。 */
        fun isQuoteBracket(char: Char): Boolean = when (char) {
            '「', '」', '『', '』', '“', '”', '‘', '’', '"',
            '【', '】', '《', '》', '（', '）',
            -> true
            else -> false
        }

        /** 段首缩进要跳过的空白，与 [EditorInputSettings.INDENT_CHARS] 逐项一致。 */
        fun isIndentChar(char: Char): Boolean =
            char == ' ' || char == '\t' || char == '\u3000' || char == '\u00a0'

        /** 引号所属槽位，与 [DIALOGUE_SLOT] 逐项一致；不是引号返回 -1。 */
        fun dialogueSlotOf(char: Char): Int = when (char) {
            '「', '」' -> 0
            '『', '』' -> 1
            '“', '”' -> 2
            '‘', '’' -> 3
            '"' -> 4
            '【', '】' -> 5
            '《', '》' -> 6
            '（', '）' -> 7
            else -> -1
        }

        init {
            // 分派函数与集合表必须逐项一致：只检查两边的元素，不遍历整个字符空间，
            // 免得类首次加载时白白跑一遍六万多个字符
            check("，。；：！？…,;:!?".toSet() == SENTENCE_TERMINATORS) {
                "分句标点分派与集合不一致"
            }
            for (char in SENTENCE_TERMINATORS) {
                check(isSentenceTerminator(char)) { "分句标点分派漏项: $char" }
            }
            check("「」『』“”‘’\"【】《》（）".toSet() == QUOTE_BRACKETS) {
                "引号括号分派与集合不一致"
            }
            for (char in QUOTE_BRACKETS) {
                check(isQuoteBracket(char)) { "引号括号分派漏项: $char" }
            }
            check(setOf(' ', '\t', '\u3000', '\u00a0') == EditorInputSettings.INDENT_CHARS) {
                "段首缩进空白分派与输入设置不一致"
            }
            for (char in EditorInputSettings.INDENT_CHARS) {
                check(isIndentChar(char)) { "段首缩进空白分派漏项: $char" }
            }
            LEFT_TO_RIGHT.entries.forEachIndexed { slot, entry ->
                check(dialogueSlotOf(entry.key) == slot) { "引号槽位分派不一致: ${entry.key}" }
                check(dialogueSlotOf(entry.value) == slot) { "引号槽位分派不一致: ${entry.value}" }
            }
        }

        /*
         * 以下判定与坐标换算同时供写作台章节编辑器与阅读页正文使用
         * （[scanDisplayStyles]、[dialoguePairs]、[sentenceLeadPositions]、[map]）。
         *
         * 阅读页不走 OutputTransformation，而是在整章文本上先插入段首缩进、
         * 再按同一套句首/对话规则套 SpanStyle，因此规则必须只有这一份实现，
         * 否则两边字号放大位置与对话着色范围会分叉。
         */

        /** 一次遍历同时得到的两种显示样式信息。 */
        class DisplayStyleScan(
            val sentenceLeads: IntArray,
            val dialogueRanges: IntArray,
        )

        /**
         * 单次遍历同时取出句首下标与对话区间。
         *
         * 显示变换每次输入都会重跑，句首与对话原来各扫一遍全文，长章节等于每按键扫两遍；
         * 两件事的判定输入完全相同（都只看字符本身），合并成一次遍历后每按键只剩一遍。
         * 两边上限彼此独立：[MAX_SENTENCE_LEADS] 收满后只停句首收集，对话仍扫到全文，
         * 与分别调 [sentenceLeadPositions] 和 [dialoguePairs] 的结果逐项一致。
         * 只收句首时收满即停，不再空转；两项都不收时调用方不会进这里。
         */
        fun scanDisplayStyles(
            source: CharSequence,
            collectLeads: Boolean,
            collectDialogue: Boolean,
        ): DisplayStyleScan {
            val n = source.length
            if (n == 0) return DisplayStyleScan(EMPTY_INTS, EMPTY_INTS)
            val leads = IntList(16)
            val ranges = IntList(8)
            // 一对引号至少要「左 + 内容 + 右」三个字符，短于此不必找对话区间
            val dialogueEnabled = collectDialogue && n >= 3
            val opens = if (dialogueEnabled) IntArray(DIALOGUE_OPEN_CHARS.size) { -1 } else EMPTY_INTS
            var expectLead = true
            var index = 0
            while (index < n) {
                val char = source[index]
                if (collectLeads && leads.size < MAX_SENTENCE_LEADS) {
                    if (char == '\n' || char == '\r') {
                        expectLead = true
                    } else if (isSentenceTerminator(char)) {
                        expectLead = true
                    } else if (!isLeadPadding(char) && !isQuoteBracket(char)) {
                        // 引号与括号本身不放大，也不消耗句首标记，让后面的第一个正文字顶上
                        if (expectLead) {
                            leads.add(index)
                            expectLead = false
                        }
                    }
                } else if (!dialogueEnabled) {
                    // 句首已收满且不需要对话区间，后面不必再看
                    break
                }
                if (dialogueEnabled) {
                    val slot = dialogueSlotOf(char)
                    if (slot >= 0) {
                        val openChar = DIALOGUE_OPEN_CHARS[slot]
                        val closeChar = DIALOGUE_CLOSE_CHARS[slot]
                        val paired = opens[slot]
                        if (char == openChar) {
                            if (openChar == closeChar) {
                                // 英文直引号左右同形，先出现的当左引号，配到就成区间
                                if (paired < 0) {
                                    opens[slot] = index
                                } else {
                                    appendDialogueRange(ranges, source, paired, index)
                                    opens[slot] = -1
                                }
                            } else if (paired < 0) {
                                // 同类左引号重复出现时不顶掉已有起点
                                opens[slot] = index
                            }
                        } else if (char == closeChar && paired >= 0) {
                            appendDialogueRange(ranges, source, paired, index)
                            opens[slot] = -1
                        }
                    }
                }
                index++
            }
            return DisplayStyleScan(
                sentenceLeads = if (collectLeads) leads.toArray() else EMPTY_INTS,
                dialogueRanges = if (dialogueEnabled) ranges.toArray() else EMPTY_INTS,
            )
        }

        /**
         * 找出成对引号包住的对话区间，返回平坦数组，每两个元素为一组的源下标（两端含引号）。
         *
         * 原来返回 List<IntRange>，长篇对话密集的章节每按键最多装箱五百个区间对象；
         * 显示变换每次输入都会重跑，这里改成平坦 IntArray，读取时按下标取，不再产生对象。
         *
         * 只认「」、『』、“”、‘’、""、【】、《》、（）八对引号；同类引号未闭合时以先出现的左引号为准，
         * 跨行走的区间一律丢弃，避免少写一个右引号就把后面整段正文都染成对话色。
         *
         * 写作台显示变换走 [scanDisplayStyles] 一次遍历同时取句首与对话，
         * 这里保留给阅读页等只需要对话区间的调用方。
         */
        fun dialoguePairs(source: CharSequence): IntArray {
            val n = source.length
            if (n < 3) return EMPTY_INTS
            val result = IntList(8)
            // 每个引号对占一个槽位，记录当前未闭合左引号的源位置。
            // 原来每次按键都要新建一个 HashMap，这里换成定长数组，八对引号足够用。
            val opens = IntArray(DIALOGUE_OPEN_CHARS.size) { -1 }
            var index = 0
            while (index < n) {
                val char = source[index]
                val slot = dialogueSlotOf(char)
                if (slot >= 0) {
                    val openChar = DIALOGUE_OPEN_CHARS[slot]
                    val closeChar = DIALOGUE_CLOSE_CHARS[slot]
                    val paired = opens[slot]
                    if (char == openChar) {
                        if (openChar == closeChar) {
                            // 英文直引号左右同形，先出现的当左引号，配到就成区间
                            if (paired < 0) {
                                opens[slot] = index
                            } else {
                                appendDialogueRange(result, source, paired, index)
                                opens[slot] = -1
                            }
                        } else if (paired < 0) {
                            // 同类左引号重复出现时不顶掉已有起点
                            opens[slot] = index
                        }
                    } else if (char == closeChar && paired >= 0) {
                        appendDialogueRange(result, source, paired, index)
                        opens[slot] = -1
                    }
                }
                index++
            }
            return result.toArray()
        }

        /**
         * 找出每个句子的第一个字，返回这些字的源下标。
         *
         * 原来返回 List<IntRange>，长篇密集标点时每按键最多装箱三千个区间对象；
         * 句首必然是单字，直接用下标数组表示，省掉全部装箱。
         *
         * 句子边界为分句标点（，。；：！？…）与换行；章节开头、换行后、标点后都算新句子。
         * 行首空白与引号括号本身不放大，标记其后的第一个正文字，例如「你好，世界！」只放大你、世。
         */
        fun sentenceLeadPositions(source: CharSequence): IntArray {
            val n = source.length
            if (n == 0) return EMPTY_INTS
            val result = IntList(16)
            var expectLead = true
            var index = 0
            while (index < n && result.size < MAX_SENTENCE_LEADS) {
                val char = source[index]
                if (char == '\n' || char == '\r') {
                    expectLead = true
                    index++
                    continue
                }
                if (isSentenceTerminator(char)) {
                    expectLead = true
                    index++
                    continue
                }
                if (isLeadPadding(char)) {
                    index++
                    continue
                }
                // 引号与括号本身不放大，也不消耗句首标记，让后面的第一个正文字顶上。
                if (isQuoteBracket(char)) {
                    index++
                    continue
                }
                if (expectLead) {
                    result.add(index)
                    expectLead = false
                }
                index++
            }
            return result.toArray()
        }

        private fun isLeadPadding(char: Char): Boolean =
            char == ' ' || char == '\t' || char == '\u3000'

        private fun appendDialogueRange(
            result: IntList,
            source: CharSequence,
            open: Int,
            close: Int,
        ) {
            if (result.size >= MAX_DIALOGUE_RANGES * 2) return
            // 只有引号没有内容是空对话，不算
            if (close <= open + 1) return
            for (index in open..close) {
                if (source[index] == '\n' || source[index] == '\r') return
            }
            result.add(open)
            result.add(close)
        }


        /** 空的位置数组常量，避免「没有任何插入点」时反复新建空数组。 */
        val EMPTY_INTS: IntArray = IntArray(0)
    }
}
