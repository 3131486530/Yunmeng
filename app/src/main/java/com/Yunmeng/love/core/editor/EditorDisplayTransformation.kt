package com.Yunmeng.love.core.editor

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange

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

    /**
     * 该源坐标上是否插入了段首缩进。
     *
     * 只认缩进点，不认空行点：空行点压在上一段末尾那个换行之前，光标本来就该停在它左边，
     * 把光标算到空行后面会让点段末时看着像跳到了下一行。
     */
    fun hasIndentAt(position: Int): Boolean {
        var low = 0
        var high = positions.size - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val value = positions[middle]
            when {
                value < position -> low = middle + 1
                value > position -> high = middle - 1
                else -> return !gapFlags[middle]
            }
        }
        return false
    }

    /** 该源坐标上是否插入了自动空一行的那一个换行（压在上一段末尾换行之前）。 */
    fun hasGapAt(position: Int): Boolean {
        var low = 0
        var high = positions.size - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val value = positions[middle]
            when {
                value < position -> low = middle + 1
                value > position -> high = middle - 1
                else -> return gapFlags[middle]
            }
        }
        return false
    }

    /** 源坐标换算到显示坐标：越过的每一处插入（空行与缩进）都要计入。 */
    fun map(position: Int): Int {
        val clamped = position.coerceIn(0, sourceLength)
        return clamped + prefixLengths[countBefore(clamped)]
    }

    /**
     * 源坐标换算到显示坐标，但不算「这个位置自身」的插入。
     *
     * 光标停在上一段末尾那个换行之前时用这个：那一处插入的正是自动空一行，
     * 算进去光标就被顶到空行上，看着像跳到了下一行。
     */
    fun mapBeforeInsertion(position: Int): Int {
        val clamped = position.coerceIn(0, sourceLength)
        return clamped + prefixLengths[countStrictlyBefore(clamped)]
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

    /** 严格早于该位置的插入点数量（不含该位置自身的插入）。 */
    private fun countStrictlyBefore(position: Int): Int {
        var low = 0
        var high = positions.size - 1
        var count = 0
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (positions[middle] < position) {
                count = middle + 1
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return count
    }

    /** 位置自身及其之前的插入点数量（含自身插入：光标停在段首时落在缩进右侧）。 */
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

        val layout = displayLayoutOf(
            source = source,
            indentChars = firstLineIndentChars,
            autoBlankLine = autoBlankLine,
        )

        // 倒序逐点插入「空行 + 缩进」，每一处都是明确的局部插入，不做整篇一次性替换：
        // 整篇 replace(0, length, ...) 会被框架记为「全文一段变动」，显示坐标与源坐标的映射随之退化，
        // 点击正文定位、长按选词、选区拖动全部错乱（点击后光标不动、长按直接全选）。
        // 自动空一行与段首缩进落在同一个插入点上，合成一次插入，插入次数不随两者叠加而翻倍。
        // 光标在源文本里的坐标必须在插入之前取：replace 之后缓冲区里已经是显示坐标了。
        val caretBefore = if (selection.collapsed) selection.start else -1
        for (insertIndex in layout.insertCount - 1 downTo 0) {
            val position = layout.sourcePosition(insertIndex)
            replace(position, position, layout.insertText(insertIndex))
        }
        // 光标正落在插入点上（回车后的等待段落、点击段首缩进区）时，把光标挪到插入内容右侧。
        // 框架默认把光标留在插入字符「之前」，回车换出来的新段落会看起来停在上一段末尾、
        // 空行像是没出来，要打一个字才跳下去——这才是「回车不空行」的真身。
        if (caretBefore >= 0) {
            // 段首：光标落到缩进右侧；段末换行之前：光标停在空行之前，不许被顶到空行上
            val target = when {
                layout.hasIndentAt(caretBefore) -> layout.map(caretBefore)
                layout.hasGapAt(caretBefore) -> layout.mapBeforeInsertion(caretBefore)
                else -> -1
            }
            if (target >= 0 && selection.start != target) selection = TextRange(target)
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
            autoBlankLine: Boolean = false,
        ): Int = displayLayoutOf(
            source = source,
            indentChars = indentChars,
            autoBlankLine = autoBlankLine,
        ).map(position)

        /**
         * 生成显示层排版计划：段首缩进与自动空一行的插入位置，以及源坐标到显示坐标的换算。
         *
         * 编辑器走 [OutputTransformation] 就地插入，阅读页是只读文本，用同一份计划渲染，
         * 两边排版必须落在同一处，否则同一章节在写作台与阅读页的排版会分叉。
         */
        fun displayLayoutOf(
            source: CharSequence,
            indentChars: Int,
            includeTrailingParagraph: Boolean = true,
            autoBlankLine: Boolean = false,
        ): EditorDisplayLayout {
            val indentText =
                if (indentChars > 0) INDENT_CHAR.toString().repeat(indentChars) else ""
            val points = layoutPoints(
                source = source,
                includeTrailingParagraph = includeTrailingParagraph,
                autoBlankLine = autoBlankLine,
                indentLength = indentText.length,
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
        ): LayoutPoints {
            val points = LayoutPoints()
            val n = source.length
            var index = 0
            var atParagraphStart = true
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
                    if (char !in EditorInputSettings.INDENT_CHARS) {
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
            // 空行插在上一段末尾那个换行「之前」，不插在段首、更不插在正文末尾。
            // 正文末尾就是回车后光标所在的等待段落，插在末尾的字符会被框架的光标映射挡在
            // 光标之前，回车后看着像根本没空出一行，要打一个字才「跳下去」。
            if (autoBlankLine && needsBlankLineAt(source, position)) {
                points.add(position - 1, gap = true, insertLength = BLANK_LINE_TEXT.length)
            }
            if (indentLength > 0) {
                points.add(position, gap = false, insertLength = indentLength)
            }
        }

        /**
         * 这个段落前面要不要由显示层补一个空行。
         *
         * 只在上一段以单个换行结尾时补：正文里本来就手打过空行（连续换行）的段落不再补，
         * 否则显示层空行会和正文空行叠成一大块。正文第一段前面没有段落，自然不补。
         */
        private fun needsBlankLineAt(source: CharSequence, position: Int): Boolean {
            if (position <= 0) return false
            val n = source.length
            // 这一行本身就是空行（整行没有正文，换行紧跟在前一个换行之后）：它已经是空行，
            // 再补一个就把用户手打的空行撑成两行，所以跳过。
            if (position > n) return false
            if (position < n && source[position] == '\n') return false
            // 段落起点前面必须是上一段末尾那个换行。正文末尾那个「等待输入的段落」同理：
            // 回车一落地就要看到空行，不能等打了第一个字才补出来。
            if (source[position - 1] != '\n') return false
            // 上一段末尾之后已经有手打空行（连续换行），不再叠加显示层空行。
            var cursor = position - 2
            if (cursor >= 0 && source[cursor] == '\r') cursor--
            if (cursor >= 0 && source[cursor] == '\n') return false
            return true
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
