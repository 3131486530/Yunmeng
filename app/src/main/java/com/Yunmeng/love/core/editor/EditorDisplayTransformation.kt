package com.Yunmeng.love.core.editor

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified

/**
 * 编辑部排版与查找高亮的显示层变换。
 *
 * 全部通过 [OutputTransformation] 在渲染管线里完成，正文本身不写缩进空格、不写空行，
 * 因此字数统计、保存内容、撤销历史都不受排版设置影响，随时开关都能立即还原。
 *
 * - 首行缩进：在段落首行前插入全角空格，只存在于显示文本里，正文不含这些字符，
 *   因此退格删不掉、字数统计也不算，改设置立即还原。
 * - 段间距：只给段落末尾的换行符换一个更大的字号，行高随字号变大，段落之间因此拉开距离；
 *   不插入任何字符，显示文本与源文本等长，点击定位、长按选词与选区都不受影响。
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

/**
 * 显示层排版计划：段首缩进的位置表，以及源坐标到显示坐标的换算。
 *
 * 编辑器把这些位置就地插入显示缓冲区，阅读页用同一份计划把整章文本渲染成
 * 带缩进的显示文本，两边排版规则只有这一份实现。
 */
class EditorDisplayLayout internal constructor(
    val sourceLength: Int,
    /** 段首缩进插入位置（升序）。 */
    val indentPositions: IntArray,
    /** 每处段首缩进插入的文本。 */
    val indentText: String,
    /** 显示文本总长度。 */
    val displayLength: Int,
) {

    /** 源坐标换算到显示坐标：越过的段首缩进都要计入。 */
    fun map(position: Int): Int {
        val clamped = position.coerceIn(0, sourceLength)
        return clamped + indentCountBefore(clamped) * indentText.length
    }

    /** 按计划把正文渲染成显示文本，阅读页（只读、没有输入缓冲区）用它。 */
    fun render(source: CharSequence): String {
        if (indentText.isEmpty() || indentPositions.isEmpty()) return source.toString()
        val builder = StringBuilder(displayLength)
        var cursor = 0
        for (position in indentPositions) {
            if (position > cursor) builder.append(source, cursor, position)
            builder.append(indentText)
            cursor = position
        }
        if (cursor < sourceLength) builder.append(source, cursor, sourceLength)
        return builder.toString()
    }

    /** 位置自身及其之前的缩进数量（含自身插入：光标停在段首时落在缩进右侧）。 */
    private fun indentCountBefore(position: Int): Int {
        var low = 0
        var high = indentPositions.size - 1
        var count = 0
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (indentPositions[middle] <= position) {
                count = middle + 1
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return count
    }
}

class EditorDisplayTransformation(
    private val firstLineIndentChars: Int = 0,
    /** 段末换行那一行用的字号，换算见 [EditorStyle.paragraphGapBreakFontSizeSp]；未指定时不套段间距。 */
    private val paragraphBreakFontSize: TextUnit = TextUnit.Unspecified,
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

    override fun TextFieldBuffer.transformOutput() {
        // 必须先取不可变快照：asCharSequence() 是缓冲区实时视图，下面 replace() 插入缩进后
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

        val layout = displayLayoutOf(source, firstLineIndentChars)

        // 倒序逐点插入缩进，每一处都是明确的局部插入，不做整篇一次性替换：
        // 整篇 replace(0, length, ...) 会被框架记为「全文一段变动」，显示坐标与源坐标的映射随之退化，
        // 点击正文定位、长按选词、选区拖动全部错乱（点击后光标不动、长按直接全选）。
        for (indentIndex in layout.indentPositions.size - 1 downTo 0) {
            val position = layout.indentPositions[indentIndex]
            replace(position, position, layout.indentText)
        }

        // 段间距不插入任何字符：只给段落末尾的换行符换一个按段间距换算出的字号。
        // 该字号所在行的行高 = 字号 × 行高倍数 = 正文行高 + 段间距，段与段之间多出来的
        // 正好是用户设置的那几 sp，与字号、行高、字间距、左右留白一样改多少给多少；
        // 显示文本与源文本等长，点击定位、长按选词、选区拖动与分页都不受影响。
        if (paragraphBreakFontSize.isSpecified && paragraphBreakFontSize.value > 0f) {
            for (position in paragraphEndBreaks(source)) {
                val at = layout.map(position)
                addStyle(SpanStyle(fontSize = paragraphBreakFontSize), at, at + 1)
            }
        }

        fun map(position: Int): Int = layout.map(position)

        // 句首强调：每个句子的第一个字按传入样式强调（默认只加字重、不改字号），
        // 先于对话高亮与专注模式淡化应用，
        // 因此非当前段落的句首仍会被淡化，不会抢走专注模式的视觉焦点。
        sentenceLeadStyle?.let { leadStyle ->
            var leadApplied = 0
            // 句首必然是单字，收集结果直接是源下标，省掉区间对象装箱
            val leadPositions = sentenceLeadPositions(source)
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
            val ranges = dialoguePairs(source)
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

        if (matches.isEmpty()) return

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
    }

    companion object {

        /**
         * 把源坐标换算成显示坐标。
         *
         * 段首缩进是显示层插入的，显示文本比源文本长，自绘光标等覆盖层必须用同一套换算，
         * 否则光标会落在上一行或偏移一个字符。
         */
        fun displayOffset(
            source: CharSequence,
            position: Int,
            indentChars: Int = 0,
        ): Int = displayLayoutOf(source, indentChars).map(position)

        /**
         * 生成显示层排版计划：段首缩进位置与源坐标到显示坐标的换算。
         *
         * 编辑器走 [OutputTransformation] 就地插入缩进，阅读页是只读文本，用同一份计划渲染，
         * 两边缩进必须落在同一处，否则同一章节在写作台与阅读页的排版会分叉。
         * 段间距不进入这份计划：它只抬升段末行的行高，不向正文插入任何字符。
         */
        fun displayLayoutOf(
            source: CharSequence,
            indentChars: Int,
            includeTrailingParagraph: Boolean = true,
        ): EditorDisplayLayout {
            val indentText =
                if (indentChars > 0) INDENT_CHAR.toString().repeat(indentChars) else ""
            val indents = if (indentText.isNotEmpty()) {
                indentPositions(source, includeTrailingParagraph)
            } else {
                EMPTY_INTS
            }
            return EditorDisplayLayout(
                sourceLength = source.length,
                indentPositions = indents,
                indentText = indentText,
                displayLength = source.length + indents.size * indentText.length,
            )
        }

        /**
         * 段落首行位置：正文起点与每个换行之后，且该行本身没有手打空白。
         *
         * 空段落（连续换行形成的空行）与正文末尾的空段落同样算段落起点，
         * 这样新建章节或回车换行后，还没输入任何字就已经看到缩进，不需要先打字才出现。
         * 手打过缩进的段落不再叠加，避免显示层缩进和正文空白叠成两份。
         */
        fun paragraphIndents(source: CharSequence): IntArray = indentPositions(source, true)

        /**
         * 段落末尾换行符的源位置，段间距靠抬升这些换行所在行的行高实现。
         *
         * 换行符本身没有字形，只带字号：行高随字号变大，段与段之间因此拉开距离，
         * 而正文不会多出任何字符，显示文本与源文本等长，坐标一一对应。
         * 文末那一个换行后面没有内容，不算段末。
         */
        fun paragraphEndBreaks(source: CharSequence): IntArray {
            val n = source.length
            if (n < 2) return EMPTY_INTS
            val result = IntList(16)
            for (index in 0 until n - 1) {
                if (source[index] != '\n') continue
                // 连续换行（空行）不额外加段间距：空行本身已经拉开了距离，
                // 再逐行抬高行高会叠成一大段空白，只在真正的段落末尾加。
                if (index > 0 && (source[index - 1] == '\n' || source[index - 1] == '\r')) continue
                if (source[index + 1] == '\n' || source[index + 1] == '\r') continue
                result.add(index)
            }
            return result.toArray()
        }

        private fun indentPositions(
            source: CharSequence,
            includeTrailingParagraph: Boolean,
        ): IntArray {
            val result = IntList(16)
            val n = source.length
            var index = 0
            var atParagraphStart = true
            while (index <= n) {
                if (index == n) {
                    // 回车后停在段落开头的那个「等待输入的段落」同样要插缩进：
                    // 光标所在段落一换行就显示缩进，不必先打一个字才冒出来。
                    // 阅读页整章文本末尾同样有一个换行，那一行没有正文，由调用方关掉。
                    if (atParagraphStart && includeTrailingParagraph) result.add(index)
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

        /** 显示层缩进使用的字符：全角空格，与中文正文的段首缩进宽度一致。 */
        const val INDENT_CHAR = '\u3000'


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

        /**
         * 以下三个判定与坐标换算同时供写作台章节编辑器与阅读页正文使用。
         *
         * 阅读页不走 OutputTransformation，而是在整章文本上先插入段首缩进、
         * 再按同一套句首/对话规则套 SpanStyle，因此规则必须只有这一份实现，
         * 否则两边字号放大位置与对话着色范围会分叉。
         */
        /**
         * 找出成对引号包住的对话区间，返回平坦数组，每两个元素为一组的源下标（两端含引号）。
         *
         * 原来返回 List<IntRange>，长篇对话密集的章节每按键最多装箱五百个区间对象；
         * 显示变换每次输入都会重跑，这里改成平坦 IntArray，读取时按下标取，不再产生对象。
         *
         * 只认「」、『』、“”、‘’、""、【】、《》、（）八对引号；同类引号未闭合时以先出现的左引号为准，
         * 跨行走的区间一律丢弃，避免少写一个右引号就把后面整段正文都染成对话色。
         */
        fun dialoguePairs(source: CharSequence): IntArray {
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
        fun sentenceLeadPositions(source: CharSequence): IntArray {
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


        /** 空的位置数组常量，避免「没有任何插入点」时反复新建空数组。 */
        val EMPTY_INTS: IntArray = IntArray(0)
    }
}
