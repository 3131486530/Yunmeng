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

        val gapPositions = if (paragraphGapEnabled && paragraphGap.isSpecified) {
            collectParagraphGaps(source)
        } else {
            emptyList()
        }

        // 显示层视觉缩进：段落首行前面插入缩进字符，只存在于渲染结果里。
        // 正文没有这些字符，退格删不到、字数统计也不算，改排版设置即刻还原。
        val indentText = if (firstLineIndentChars > 0) {
            INDENT_CHAR.toString().repeat(firstLineIndentChars)
        } else {
            ""
        }
        val indentOffsets = if (indentText.isNotEmpty()) indentPositions(source) else emptyList()

        // prefix[i]：源位置 i 之前累计插入的字符数，用于把源坐标换算成显示坐标
        val gapLengthAt = IntArray(sourceLength + 1)
        for (position in gapPositions) gapLengthAt[position] = GAP_MARKER.length
        val indentLengthAt = IntArray(sourceLength + 1)
        for (position in indentOffsets) indentLengthAt[position] = indentText.length

        val prefix = IntArray(sourceLength + 1)
        // prefixInclusive 把位置自身插入的字符也算进来：光标停在段首时落在缩进右侧
        val prefixInclusive = IntArray(sourceLength + 1)
        var running = 0
        for (index in 0..sourceLength) {
            prefix[index] = running
            prefixInclusive[index] = running + gapLengthAt[index] + indentLengthAt[index]
            running += gapLengthAt[index] + indentLengthAt[index]
        }

        // 倒序插入，避免前面的插入位置失效；同一位置上先补段间空行再补缩进
        val insertPositions = (gapPositions + indentOffsets).distinct().sorted()
        for (index in insertPositions.indices.reversed()) {
            val position = insertPositions[index]
            var cursor = position
            if (gapLengthAt[position] > 0) {
                replace(cursor, cursor, GAP_MARKER)
                cursor += GAP_MARKER.length
            }
            if (indentLengthAt[position] > 0) {
                replace(cursor, cursor, indentText)
            }
        }

        if (paragraphGap.isSpecified) {
            for (position in gapPositions) {
                val markerStart = position + prefix[position]
                val markerEnd = markerStart + 1
                if (markerEnd > length) continue
                addStyle(ParagraphStyle(lineHeight = paragraphGap), markerStart, markerEnd)
                addStyle(SpanStyle(fontSize = MARKER_FONT_SIZE), markerStart, markerEnd)
            }
        }

        fun map(position: Int): Int {
            val clamped = position.coerceIn(0, sourceLength)
            return clamped + prefixInclusive[clamped]
        }

        // 句首放大：每个句子的第一个字加粗放大，先于对话高亮与专注模式淡化应用，
        // 因此非当前段落的句首仍会被淡化，不会抢走专注模式的视觉焦点。
        sentenceLeadStyle?.let { leadStyle ->
            var leadApplied = 0
            for (leadRange in collectSentenceLeadRanges(source)) {
                if (leadApplied >= MAX_SENTENCE_LEADS) break
                val leadStart = map(leadRange.first)
                val leadEnd = map(leadRange.last + 1)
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
            for (dialogueRange in ranges) {
                if (applied >= MAX_DIALOGUE_RANGES) break
                val start = map(dialogueRange.start)
                val endExclusive = map(dialogueRange.last + 1)
                if (endExclusive > start) {
                    addStyle(SpanStyle(color = dialogueColor), start, endExclusive)
                    applied++
                }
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

    /**
     * 找出成对引号包住的对话区间，返回闭区间列表（两端含引号）。
     *
     * 只认「」、『』、“”、‘’、""、【】、《》、（）八对引号；同类引号未闭合时以先出现的左引号为准，
     * 跨行走的区间一律丢弃，避免少写一个右引号就把后面整段正文都染成对话色。
     */
    private fun collectDialogueRanges(source: CharSequence): List<IntRange> {
        val n = source.length
        if (n < 3) return emptyList()
        val result = ArrayList<IntRange>()
        // 左引号 -> 该引号出现的源位置
        val opens = HashMap<Char, Int>()
        var index = 0
        while (index < n) {
            val char = source[index]
            val closer = LEFT_TO_RIGHT[char]
            if (closer != null) {
                if (char == closer) {
                    // 英文直引号既可能是开也可能是闭，先开先配
                    val open = opens[char]
                    if (open == null) {
                        opens[char] = index
                    } else {
                        addDialogueRange(result, source, open, index)
                        opens.remove(char)
                    }
                } else if (!opens.containsKey(char)) {
                    opens[char] = index
                }
            } else {
                val opener = RIGHT_TO_LEFT[char]
                if (opener != null) {
                    val open = opens[opener]
                    if (open != null) {
                        addDialogueRange(result, source, open, index)
                        opens.remove(opener)
                    }
                }
            }
            index++
        }
        return result
    }

    /**
     * 找出每个句子的第一个字，返回单字闭区间列表。
     *
     * 句子边界为分句标点（，。；：！？…）与换行；章节开头、换行后、标点后都算新句子。
     * 行首空白与引号括号本身不放大，标记其后的第一个正文字，例如「你好，世界！」只放大你、世。
     */
    private fun collectSentenceLeadRanges(source: CharSequence): List<IntRange> {
        val n = source.length
        if (n == 0) return emptyList()
        val result = ArrayList<IntRange>()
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
                result += index..index
                expectLead = false
            }
            index++
        }
        return result
    }

    private fun isLeadPadding(char: Char): Boolean =
        char == ' ' || char == '\t' || char == '\u3000'

    private fun addDialogueRange(
        result: MutableList<IntRange>,
        source: CharSequence,
        open: Int,
        close: Int,
    ) {
        if (result.size >= MAX_DIALOGUE_RANGES) return
        // 只有引号没有内容是空对话，不算
        if (close <= open + 1) return
        for (index in open..close) {
            if (source[index] == '\n' || source[index] == '\r') return
        }
        result += open..close
    }

    /** 找出所有「单换行分段、且下一行非空」的位置，这些位置需要在显示层补一个空行。 */
    private fun collectParagraphGaps(source: CharSequence): List<Int> = paragraphGaps(source)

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
        private fun indentPositions(source: CharSequence): List<Int> {
            val result = ArrayList<Int>()
            val n = source.length
            var index = 0
            var atParagraphStart = true
            while (index <= n) {
                if (index == n) {
                    if (atParagraphStart) result += index
                    break
                }
                val char = source[index]
                if (char == '\r') {
                    index++
                    continue
                }
                if (char == '\n') {
                    if (atParagraphStart) result += index
                    atParagraphStart = true
                    index++
                    continue
                }
                if (atParagraphStart) {
                    if (char !in EditorInputSettings.INDENT_CHARS) result += index
                    atParagraphStart = false
                }
                index++
            }
            return result
        }

        /** 找出所有「单换行分段、且下一行非空」的位置，这些位置需要在显示层补一个空行。 */
        private fun paragraphGaps(source: CharSequence): List<Int> {
            val result = ArrayList<Int>()
            val n = source.length
            if (n < 3) return result
            var index = 1
            while (index < n - 1) {
                if (source[index] == '\n') {
                    val previous = source[index - 1]
                    val next = source[index + 1]
                    if (previous != '\n' && previous != '\r' && next != '\n' && next != '\r') {
                        result += index + 1
                    }
                }
                index++
            }
            return result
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
    }
}
