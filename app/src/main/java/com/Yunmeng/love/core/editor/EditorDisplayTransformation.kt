package com.Yunmeng.love.core.editor

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp

/**
 * 编辑部排版与查找高亮的显示层变换。
 *
 * 全部通过 [OutputTransformation] 在渲染管线里完成，正文本身不写缩进空格、不写空行，
 * 因此字数统计、保存内容、撤销历史都不受排版设置影响，随时开关都能立即还原。
 *
 * - 首行缩进：在段落首行前插入全角空格，只存在于显示文本里，正文不含这些字符，
 *   因此退格删不掉、字数统计也不算，改设置立即还原。
 * - 段间空行：在段落之间插入「零宽空格 + 换行」，形成可调高度的空行；
 *   插入的零宽字符同时承载段落行高，用于控制段间距大小。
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

    fun toArray(): IntArray = if (size == buffer.size) buffer else buffer.copyOf(size)
}

class EditorDisplayTransformation(
    private val firstLineIndentChars: Int = 0,
    private val paragraphGapEnabled: Boolean = false,
    private val paragraphGap: TextUnit = TextUnit.Unspecified,
    private val matches: List<FindMatch> = emptyList(),
    private val activeMatch: FindMatch? = null,
    private val matchColor: Color = Color.Unspecified,
    private val activeMatchColor: Color = Color.Unspecified,
    private val sentenceLeadStyle: SpanStyle? = null,
    private val dialogueHighlight: Boolean = false,
    private val dialogueColor: Color = Color.Unspecified,
    private val focusRange: ParagraphRange? = null,
    private val dimColor: Color = Color.Unspecified,
) : OutputTransformation {

    /** 段首缩进文本。缩进字数在整个章节里固定，构造时拼一次即可，不必每次显示变换都新建。 */
    private val indentText: String =
        if (firstLineIndentChars > 0) INDENT_CHAR.toString().repeat(firstLineIndentChars) else ""
    /** 空行与缩进在同一位置的合并文本，先补段间空行再补缩进，与逐次插入的顺序一致。 */
    private val gapAndIndentText: String = GAP_MARKER + indentText

    override fun TextFieldBuffer.transformOutput() {
        // 外面只套一层耗时探针，真正的输出变换逐字节不变，诊断角标读到的就是这一层的代价
        EditorPerfMonitor.measureTransform { this.transformOutputBody() }
    }

    /** 真正的输出变换实现。 */
    private fun TextFieldBuffer.transformOutputBody() {
        // 分段计时：准备段从取快照、扫段落一直算到逐点插入结束，样式段是句首、专注、
        // 对话、命中四处收集与 addStyle。两段分开记，真机上出现数十毫秒尖峰时才能归因。
        val prepStartedAt = System.nanoTime()
        var prepEndedAt = 0L
        // 必须先取不可变快照：asCharSequence() 是缓冲区实时视图，下面 replace() 插入缩进与空行后
        // 长度会随之变化，若继续持有视图，句首/对话判定拿到的就是插入后的显示坐标，
        // 再经 map() 换算会二次叠加缩进偏移，表现为放大与着色整体后移若干字。
        val source: CharSequence = asCharSequence().toString()
        val sourceLength = source.length
        if (sourceLength == 0) {
            // 空章节同样要看到段首缩进：正文一个字都没有时也把缩进渲染出来。
            if (firstLineIndentChars > 0) {
                replace(0, 0, INDENT_CHAR.toString().repeat(firstLineIndentChars))
            }
            return
        }

        val gapPositions = if (paragraphGapEnabled && paragraphGap.isSpecified) {
            collectParagraphGaps(source)
        } else {
            EMPTY_INTS
        }

        val indentOffsets = if (indentText.isNotEmpty()) indentPositions(source) else EMPTY_INTS

        // 插入位置表只按段落数量分配，不再按正文字数分配。
        // 原实现为了做源坐标到显示坐标的换算，建了四条 IntArray(字数 + 1)：
        // 空行标记长度、缩进长度、累计前缀、含自身插入的累计前缀。
        // 十万字章节单次按键就要申请约 1.5MB 临时数组，长章节里每敲一个字
        // 都触发一轮大对象分配与 GC，是长文输入发涩的主因之一。
        // 改成「有序插入位置 + 累计长度」两张小表后，内存只随段落数增长（约 20 倍下降），
        // 坐标换算走二分查找，结果与原来的前缀表逐字节等价。
        val insertCount = gapPositions.size + indentOffsets.size
        val insertPositions = IntArray(insertCount)
        val insertLengths = IntArray(insertCount)
        val insertHasGap = BooleanArray(insertCount)
        val insertHasIndent = BooleanArray(insertCount)
        var merged = 0
        var gapIndex = 0
        var indentIndex = 0
        // 两个位置数组本身都是升序，直接归并，不装箱、不排序
        while (gapIndex < gapPositions.size || indentIndex < indentOffsets.size) {
            val nextGap = if (gapIndex < gapPositions.size) gapPositions[gapIndex] else Int.MAX_VALUE
            val nextIndent =
                if (indentIndex < indentOffsets.size) indentOffsets[indentIndex] else Int.MAX_VALUE
            val position = minOf(nextGap, nextIndent)
            var inserted = 0
            if (nextGap == position) {
                inserted += GAP_MARKER.length
                insertHasGap[merged] = true
                gapIndex++
            }
            if (nextIndent == position) {
                inserted += indentText.length
                insertHasIndent[merged] = true
                indentIndex++
            }
            insertPositions[merged] = position
            insertLengths[merged] = inserted
            merged++
        }

        // cumulative[i]：前 i 个插入位置累计插入的字符数
        val cumulative = IntArray(merged + 1)
        for (index in 0 until merged) {
            cumulative[index + 1] = cumulative[index] + insertLengths[index]
        }

        /** 第一个插入位置 >= position 的下标，对应「不含该位置自身插入」的累计。 */
        fun lowerBound(position: Int): Int {
            var low = 0
            var high = merged - 1
            var result = merged
            while (low <= high) {
                val middle = (low + high) ushr 1
                if (insertPositions[middle] >= position) {
                    result = middle
                    high = middle - 1
                } else {
                    low = middle + 1
                }
            }
            return result
        }

        /** 第一个插入位置 > position 的下标，对应「含该位置自身插入」的累计。 */
        fun upperBound(position: Int): Int {
            var low = 0
            var high = merged - 1
            var result = merged
            while (low <= high) {
                val middle = (low + high) ushr 1
                if (insertPositions[middle] > position) {
                    result = middle
                    high = middle - 1
                } else {
                    low = middle + 1
                }
            }
            return result
        }

        // 倒序逐点插入，同一位置上先补段间空行再补缩进。
        // 这里不能为了省搬移量改成「拼接全文后 replace(0, length, ...)」：整篇一次性替换会让
        // 框架记录的变更是「全文一段变动」，显示坐标与源坐标的映射随之退化，点击正文定位、
        // 长按选词、选区拖动全部错乱（点击后光标不动、长按直接全选）。
        // 逐点插入虽然每次要搬移插入点之后的内容，但每次都是一处明确的局部插入，映射才能精确。
        // 同一位置的空行与缩进合并成一次插入，插入次数减半，但每一次仍是明确的局部插入，
        // 不会像整篇替换那样把坐标映射压成一段。
        for (index in merged - 1 downTo 0) {
            val hasGap = insertHasGap[index]
            val hasIndent = insertHasIndent[index]
            if (!hasGap && !hasIndent) continue
            val position = insertPositions[index]
            val insert = when {
                hasGap && hasIndent -> gapAndIndentText
                hasGap -> GAP_MARKER.toString()
                else -> indentText
            }
            replace(position, position, insert)
        }
        prepEndedAt = System.nanoTime()

        if (paragraphGap.isSpecified) {
            for (position in gapPositions) {
                // 空行标记插在该位置最前面，因此取「不含自身」的累计
                val markerStart = position + cumulative[lowerBound(position)]
                val markerEnd = markerStart + 1
                if (markerEnd > length) continue
                addStyle(ParagraphStyle(lineHeight = paragraphGap), markerStart, markerEnd)
                addStyle(SpanStyle(fontSize = MARKER_FONT_SIZE), markerStart, markerEnd)
            }
        }

        fun map(position: Int): Int {
            val clamped = position.coerceIn(0, sourceLength)
            // 含位置自身插入：光标停在段首时落在缩进右侧
            return clamped + cumulative[upperBound(clamped)]
        }

        // 句首强调：每个句子的第一个字按传入样式强调（默认只加字重、不改字号），
        // 先于对话高亮与专注模式淡化应用，
        // 因此非当前段落的句首仍会被淡化，不会抢走专注模式的视觉焦点。
        sentenceLeadStyle?.let { leadStyle ->
            var leadApplied = 0
            // 句首必然是单字，收集结果直接是源下标，省掉区间对象装箱
            val leadPositions = collectSentenceLeadRanges(source)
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
            if (focusStart > 0) {
                addStyle(SpanStyle(color = dimColor), map(0), map(focusStart))
            }
            if (focusEnd < sourceLength) {
                addStyle(SpanStyle(color = dimColor), map(focusEnd), map(sourceLength))
            }
        }

        // 对话高亮：放在专注模式淡化之后应用，引号内的文字始终显示对话色，
        // 不会被淡化压成与正文一样的灰黑，保证对话在任意模式下都能分辨。
        if (dialogueHighlight && dialogueColor.isSpecified) {
            val ranges = collectDialogueRanges(source)
            var applied = 0
            // 平坦数组按 [open, close] 成对存放，两两前进
            var pairIndex = 0
            while (pairIndex + 1 < ranges.size && applied < MAX_DIALOGUE_RANGES) {
                val start = map(ranges[pairIndex])
                val endExclusive = map(ranges[pairIndex + 1] + 1)
                if (endExclusive > start) {
                    addStyle(SpanStyle(color = dialogueColor), start, endExclusive)
                    applied++
                }
                pairIndex += 2
            }
        }

        if (matches.isEmpty()) {
            reportTransformBreakdown(prepStartedAt, prepEndedAt)
            return
        }

        var drawn = 0
        for (match in matches) {
            if (drawn >= MAX_HIGHLIGHTED_MATCHES) break
            val isActive = activeMatch != null && match.start == activeMatch.start && match.end == activeMatch.end
            val color = if (isActive) activeMatchColor else matchColor
            if (color.isSpecified) {
                addStyle(
                    SpanStyle(background = color),
                    map(match.start),
                    map(match.end),
                )
            }
            drawn++
        }
        reportTransformBreakdown(prepStartedAt, prepEndedAt)
    }

    /** 把准备段与样式段耗时交给探针；准备段没走到（空章节提前返回）时整段都算准备段。 */
    private fun reportTransformBreakdown(prepStartedAt: Long, prepEndedAt: Long) {
        val endedAt = System.nanoTime()
        val prepEnd = if (prepEndedAt > 0L) prepEndedAt else endedAt
        EditorPerfMonitor.recordTransformBreakdown(
            prepNanos = (prepEnd - prepStartedAt).coerceAtLeast(0L),
            styleNanos = (endedAt - prepEnd).coerceAtLeast(0L),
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
     */
    private fun collectDialogueRanges(source: CharSequence): IntArray {
        val n = source.length
        if (n < 3) return EMPTY_INTS
        val result = IntList(32)
        // 每个引号对占一个槽位，记录当前未闭合左引号的源位置。
        // 原来每次按键都要新建一个 HashMap，这里换成定长数组，八对引号足够用。
        val opens = IntArray(DIALOGUE_OPEN_CHARS.size) { -1 }
        var index = 0
        while (index < n) {
            val char = source[index]
            val slot = DIALOGUE_SLOT[char] ?: -1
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
    private fun collectSentenceLeadRanges(source: CharSequence): IntArray {
        val n = source.length
        if (n == 0) return EMPTY_INTS
        val result = IntList(64)
        var expectLead = true
        var index = 0
        while (index < n && result.size < MAX_SENTENCE_LEADS) {
            val char = source[index]
            if (char == '\n' || char == '\r') {
                expectLead = true
                index++
                continue
            }
            if (char in SENTENCE_TERMINATORS) {
                expectLead = true
                index++
                continue
            }
            if (isLeadPadding(char)) {
                index++
                continue
            }
            // 引号与括号本身不放大，也不消耗句首标记，让后面的第一个正文字顶上。
            if (char in QUOTE_BRACKETS) {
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

    /** 找出所有「单换行分段、且下一行非空」的位置，这些位置需要在显示层补一个空行。 */
    private fun collectParagraphGaps(source: CharSequence): IntArray = paragraphGaps(source)

    companion object {

        /**
         * 把源坐标换算成显示坐标。
         *
         * 段间空行是显示层插入的，显示文本比源文本长，自绘光标等覆盖层必须用同一套换算，
         * 否则光标会落在上一行或偏移一个字符。
         */
        fun displayOffset(
            source: CharSequence,
            position: Int,
            paragraphGapEnabled: Boolean,
            indentChars: Int = 0,
        ): Int {
            val clamped = position.coerceIn(0, source.length)
            if (!paragraphGapEnabled && indentChars <= 0) return clamped
            var inserted = 0
            if (paragraphGapEnabled) {
                for (gap in paragraphGaps(source)) {
                    if (gap > clamped) break
                    inserted += GAP_MARKER.length
                }
            }
            if (indentChars > 0) {
                for (indent in indentPositions(source)) {
                    if (indent > clamped) break
                    inserted += indentChars
                }
            }
            return clamped + inserted
        }

        /**
         * 段落首行位置：正文起点与每个换行之后，且该行本身没有手打空白。
         *
         * 空段落（连续换行形成的空行）与正文末尾的空段落同样算段落起点，
         * 这样新建章节或回车换行后，还没输入任何字就已经看到缩进，不需要先打字才出现。
         * 手打过缩进的段落不再叠加，避免显示层缩进和正文空白叠成两份。
         */
        private fun indentPositions(source: CharSequence): IntArray {
            val result = IntList(16)
            val n = source.length
            var index = 0
            var atParagraphStart = true
            while (index <= n) {
                if (index == n) {
                    if (atParagraphStart) result.add(index)
                    break
                }
                val char = source[index]
                if (char == '\r') {
                    index++
                    continue
                }
                if (char == '\n') {
                    if (atParagraphStart) result.add(index)
                    atParagraphStart = true
                    index++
                    continue
                }
                if (atParagraphStart) {
                    if (char !in EditorInputSettings.INDENT_CHARS) result.add(index)
                    atParagraphStart = false
                }
                index++
            }
            return result.toArray()
        }

        /** 找出所有「单换行分段、且下一行非空」的位置，这些位置需要在显示层补一个空行。 */
        private fun paragraphGaps(source: CharSequence): IntArray {
            val result = IntList(16)
            val n = source.length
            if (n < 3) return EMPTY_INTS
            var index = 1
            while (index < n - 1) {
                if (source[index] == '\n') {
                    val previous = source[index - 1]
                    val next = source[index + 1]
                    if (previous != '\n' && previous != '\r' && next != '\n' && next != '\r') {
                        result.add(index + 1)
                    }
                }
                index++
            }
            return result.toArray()
        }

        /** 显示层缩进使用的字符：全角空格，与中文正文的段首缩进宽度一致。 */
        const val INDENT_CHAR = '\u3000'

        /** 零宽空格 + 换行：形成一行不含可见内容的空行。 */
        const val GAP_MARKER = "\u200B\n"

        /** 空行占位字符的字号，压到最小以免影响段间距的计算。 */
        val MARKER_FONT_SIZE = 1.sp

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

        /** 空的位置数组常量，避免「没有任何插入点」时反复新建空数组。 */
        val EMPTY_INTS: IntArray = IntArray(0)
    }
}
