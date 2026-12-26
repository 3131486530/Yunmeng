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

/**
 * 显示层排版计划：段首缩进与段间空行的位置表，以及源坐标到显示坐标的换算。
 *
 * 编辑器把这些位置就地插入/替换进显示缓冲区，阅读页用同一份计划把整章文本渲染成
 * 带缩进与空行的显示文本，两边排版规则只有这一份实现。
 */
class EditorDisplayLayout internal constructor(
    val sourceLength: Int,
    /** 段间空行替换段，平坦数组，每两个元素为一处 [start, end) 换行序列。 */
    val gapSegments: IntArray,
    /** 段首缩进插入位置（升序，已剔除被压缩空行内部的位置）。 */
    val indentPositions: IntArray,
    /** 每处段首缩进插入的文本。 */
    val indentText: String,
    /** 前缀压缩位移：gapDelta[i] 为前 i 处换行序列压缩后相对源文本的长度变化，可为负。 */
    private val gapDelta: IntArray,
    /** 显示文本总长度。 */
    val displayLength: Int,
) {

    /** 段间空行处数。 */
    val gapCount: Int get() = gapSegments.size / 2

    /** 源坐标换算到显示坐标：越过的空行压缩与段首缩进都要计入。 */
    fun map(position: Int): Int {
        val clamped = position.coerceIn(0, sourceLength)
        val gapIndex = gapIndexBefore(clamped)
        // 落在被压缩的换行序列内部（连续空行、只含空白的空段落）时，多出来的字符在显示里
        // 并不存在，位置要收回到这处替换文本的起点，否则映射会越过后面的位置、不再单调。
        val insideGap = if (gapIndex < gapCount) {
            val start = gapSegments[gapIndex * 2]
            if (clamped > start) clamped - start else 0
        } else {
            0
        }
        return clamped - insideGap +
            gapDelta[gapIndex] +
            indentCountBefore(clamped) * indentText.length
    }

    /** 每处空行标记（零宽空格）在显示文本中的起点，供套行高与最小字号。 */
    fun gapMarkerOffsets(): IntArray {
        if (gapCount == 0) return EditorDisplayTransformation.EMPTY_INTS
        val result = IntArray(gapCount)
        var indentIndex = 0
        var delta = 0
        for (index in 0 until gapCount) {
            val start = gapSegments[index * 2]
            val end = gapSegments[index * 2 + 1]
            while (indentIndex < indentPositions.size && indentPositions[indentIndex] < start) {
                delta += indentText.length
                indentIndex++
            }
            if (start == 0) {
                // 章节开头的空行整段删掉，没有空行标记
                result[index] = -1
                delta -= end - start
                continue
            }
            // 替换文本以换行开头，空行标记紧跟其后
            result[index] = start + delta + 1
            delta += EditorDisplayTransformation.GAP_REPLACEMENT.length - (end - start)
        }
        return result
    }

    /** 按计划把正文渲染成显示文本，阅读页（只读、没有输入缓冲区）用它。 */
    fun render(source: CharSequence): String {
        val builder = StringBuilder(displayLength)
        var cursor = 0
        var gapIndex = 0
        var indentIndex = 0
        while (gapIndex < gapCount || indentIndex < indentPositions.size) {
            val nextGap = if (gapIndex < gapCount) gapSegments[gapIndex * 2] else Int.MAX_VALUE
            val nextIndent =
                if (indentIndex < indentPositions.size) indentPositions[indentIndex] else Int.MAX_VALUE
            val position = minOf(nextGap, nextIndent)
            if (position > cursor) {
                builder.append(source, cursor, position)
                cursor = position
            }
            if (nextGap == position) {
                if (!EditorDisplayTransformation.isHeadGap(gapSegments, gapIndex)) {
                    builder.append(EditorDisplayTransformation.GAP_REPLACEMENT)
                }
                cursor = gapSegments[gapIndex * 2 + 1]
                gapIndex++
            } else {
                builder.append(indentText)
                indentIndex++
            }
        }
        if (cursor < sourceLength) builder.append(source, cursor, sourceLength)
        return builder.toString()
    }

    /** 第一个 end 大于 position 的换行序列下标（没有则为段数，等于末尾累计）。 */
    private fun gapIndexBefore(position: Int): Int {
        if (gapCount == 0) return 0
        var low = 0
        var high = gapCount - 1
        var result = gapCount
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (gapSegments[middle * 2 + 1] > position) {
                result = middle
                high = middle - 1
            } else {
                low = middle + 1
            }
        }
        return result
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

    override fun TextFieldBuffer.transformOutput() {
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

        val gapEnabled = paragraphGapEnabled && paragraphGap.isSpecified
        val layout = displayLayoutOf(source, firstLineIndentChars, gapEnabled)

        // 倒序逐点应用，每一处都是明确的局部插入或局部替换，不做整篇一次性替换：
        // 整篇 replace(0, length, ...) 会被框架记为「全文一段变动」，显示坐标与源坐标的映射随之退化，
        // 点击正文定位、长按选词、选区拖动全部错乱（点击后光标不动、长按直接全选）。
        // 段间空行由「换行序列替换成一个换行 + 空行标记」实现，因此这里既有插入也有替换；
        // 两者合成一条降序操作链，倒序应用时每个操作位置都仍是源坐标（更靠后的文本已经改完，
        // 但不影响更靠前位置的编号）。位置相同时先做整段替换，缩进才落在替换文本之后。
        var gapIndex = layout.gapCount - 1
        var indentIndex = layout.indentPositions.size - 1
        while (gapIndex >= 0 || indentIndex >= 0) {
            val gapStart =
                if (gapIndex >= 0) layout.gapSegments[gapIndex * 2] else Int.MIN_VALUE
            val indentPosition =
                if (indentIndex >= 0) layout.indentPositions[indentIndex] else Int.MIN_VALUE
            if (indentPosition > gapStart) {
                replace(indentPosition, indentPosition, layout.indentText)
                indentIndex--
            } else {
                val gapEnd = layout.gapSegments[gapIndex * 2 + 1]
                // 章节开头的空行直接删除，其余压成一行空行
                replace(gapStart, gapEnd, if (gapStart == 0) "" else GAP_REPLACEMENT)
                gapIndex--
            }
        }

        if (paragraphGap.isSpecified) {
            for (markerStart in layout.gapMarkerOffsets()) {
                if (markerStart < 0) continue
                val markerEnd = markerStart + 1
                if (markerStart < 0 || markerEnd > length) continue
                addStyle(ParagraphStyle(lineHeight = paragraphGap), markerStart, markerEnd)
                addStyle(SpanStyle(fontSize = MARKER_FONT_SIZE), markerStart, markerEnd)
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
         * 段间空行是显示层插入的，显示文本比源文本长，自绘光标等覆盖层必须用同一套换算，
         * 否则光标会落在上一行或偏移一个字符。
         */
        fun displayOffset(
            source: CharSequence,
            position: Int,
            paragraphGapEnabled: Boolean,
            indentChars: Int = 0,
        ): Int = displayLayoutOf(source, indentChars, paragraphGapEnabled).map(position)

        /**
         * 段落首行位置：正文起点与每个换行之后，且该行本身没有手打空白。
         *
         * 空段落（连续换行形成的空行）与正文末尾的空段落同样算段落起点，
         * 这样新建章节或回车换行后，还没输入任何字就已经看到缩进，不需要先打字才出现。
         * 手打过缩进的段落不再叠加，避免显示层缩进和正文空白叠成两份。
         */
        fun paragraphIndents(source: CharSequence): IntArray = indentPositions(source)

        /**
         * 段间空行替代表：编辑器显示层与阅读页共用同一份。
         *
         * 返回平坦数组，每两个元素是一处 [start, end) 换行序列。显示层把整段序列替换成
         * [GAP_REPLACEMENT]（一个换行 + 空行标记），因此无论正文里敲了几个回车、
         * 留了几行空行，段落之间在显示上恒定只有一行空行；段末回车也立即出现这一行空行，
         * 不需要先输入内容。
         */
        fun paragraphGapPositions(source: CharSequence): IntArray = paragraphGapSegments(source)

        /** 段间替换文本长度：章节开头的空行删掉，其余压成「一个换行 + 空行标记」。 */
        internal fun gapReplacementLength(segments: IntArray, index: Int): Int =
            if (segments[index * 2] == 0) 0 else GAP_REPLACEMENT.length

        /** 该处是否章节开头的空行（整段删掉，不产生空行标记）。 */
        internal fun isHeadGap(segments: IntArray, index: Int): Boolean =
            segments[index * 2] == 0

        /**
         * 生成显示层排版计划：段首缩进位置、段间空行替换段、以及源坐标到显示坐标的换算。
         *
         * 编辑器走 [OutputTransformation] 就地替换，阅读页是只读文本，用同一份计划渲染，
         * 两边的缩进与空行必须落在同一处，否则同一章节在写作台与阅读页的排版会分叉。
         */
        fun displayLayoutOf(
            source: CharSequence,
            indentChars: Int,
            paragraphGapEnabled: Boolean,
        ): EditorDisplayLayout {
            val segments = if (paragraphGapEnabled) paragraphGapSegments(source) else EMPTY_INTS
            val indentText =
                if (indentChars > 0) INDENT_CHAR.toString().repeat(indentChars) else ""
            val indents = if (indentText.isNotEmpty()) {
                indentPositionsExcludingGaps(source, segments)
            } else {
                EMPTY_INTS
            }
            val gapCount = segments.size / 2
            val gapDelta = IntArray(gapCount + 1)
            for (index in 0 until gapCount) {
                val removed = segments[index * 2 + 1] - segments[index * 2]
                gapDelta[index + 1] = gapDelta[index] + gapReplacementLength(segments, index) - removed
            }
            val displayLength = source.length + gapDelta[gapCount] + indents.size * indentText.length
            return EditorDisplayLayout(
                sourceLength = source.length,
                gapSegments = segments,
                indentPositions = indents,
                indentText = indentText,
                gapDelta = gapDelta,
                displayLength = displayLength,
            )
        }

        private fun indentPositions(source: CharSequence): IntArray {
            val result = IntList(16)
            val n = source.length
            var index = 0
            var atParagraphStart = true
            while (index <= n) {
                if (index == n) {
                    // 末尾回车后那一个「等待输入的段落」不插缩进：段末回车在显示上已经有
                    // 一行空行，再插两个全角空格就会变成两行空白。空章节仍保留缩进。
                    if (atParagraphStart && n == 0) result.add(index)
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

        /**
         * 找出所有需要压成一行空行的换行序列，返回平坦数组，每两个元素是一处 [start, end)。
         *
         * 序列从一处换行开始，往后吞掉连续的换行，以及「只含空格/Tab/全角空格的空行」——
         * 那些空行在正文里与手打空行等价，压缩后显示才不会出现两行、三行空行。
         * 文首的空行不处理（章节开头不留空行）；段末的换行也算一处，
         * 这样刚回车、还没输入下一段时就已经能看到那一行空行。
         */
        private fun paragraphGapSegments(source: CharSequence): IntArray {
            val n = source.length
            if (n < 2) return EMPTY_INTS
            val result = IntList(16)
            var index = 0
            while (index < n) {
                val char = source[index]
                if (char != '\n' && char != '\r') {
                    index++
                    continue
                }
                val start = index
                var end = index
                while (end < n) {
                    val current = source[end]
                    if (current == '\n' || current == '\r') {
                        end++
                        continue
                    }
                    // 「只有空白的空行」与手打换行一样，一并压掉
                    var probe = end
                    while (probe < n) {
                        val padding = source[probe]
                        if (padding != ' ' && padding != '\t' && padding != INDENT_CHAR) break
                        probe++
                    }
                    if (probe > end && probe < n &&
                        (source[probe] == '\n' || source[probe] == '\r')
                    ) {
                        end = probe
                        continue
                    }
                    break
                }
                // 章节开头的空行也收进表里，替换成空串直接删掉：
                // 开头连敲几个回车同样不能让整章以多行空白起头。
                result.add(start)
                result.add(end)
                index = end
            }
            return result.toArray()
        }

        /**
         * 段首缩进位置，剔除落在被压缩空行内部的位置。
         *
         * 连续回车形成的空行在显示层被压成一行，那几行的段首缩进没有意义，
         * 留着会在空行里画出一段空白缩进；真正的段首（压缩后那一段的起点）保留缩进。
         */
        private fun indentPositionsExcludingGaps(
            source: CharSequence,
            gapSegments: IntArray,
        ): IntArray {
            val indents = indentPositions(source)
            if (gapSegments.isEmpty()) return indents
            val kept = IntList(indents.size)
            var gapIndex = 0
            for (indent in indents) {
                while (gapIndex + 1 < gapSegments.size && gapSegments[gapIndex + 1] <= indent) {
                    gapIndex += 2
                }
                // 起点处也要剔除：章节开头的空行整段删掉后，落在这段起点的缩进没有意义
                val inGap = gapIndex + 1 < gapSegments.size &&
                    indent >= gapSegments[gapIndex] &&
                    indent < gapSegments[gapIndex + 1]
                if (!inGap) kept.add(indent)
            }
            return kept.toArray()
        }

        /** 显示层缩进使用的字符：全角空格，与中文正文的段首缩进宽度一致。 */
        const val INDENT_CHAR = '\u3000'

        /** 零宽空格 + 换行：形成一行不含可见内容的空行。 */
        const val GAP_MARKER = "\u200B\n"

        /**
         * 段间空行替换文本：一个真实换行 + 空行标记。
         *
         * 显示层把段落之间的整段换行序列替换成它，所以「敲几个回车」在显示上都是
         * 「一段结束、恰一行空行、下一段开始」，末尾回车也会立刻留出一行空行。
         */
        const val GAP_REPLACEMENT = "\n" + GAP_MARKER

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
