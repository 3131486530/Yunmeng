package com.Yunmeng.love.core.editor

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * 编辑部排版与查找高亮的显示层变换。
 *
 * 全部通过 [OutputTransformation] 在渲染管线里完成，正文本身不写缩进空格、不写空行，
 * 因此字数统计、保存内容、撤销历史都不受排版设置影响，随时开关都能立即还原。
 *
 * - 首行缩进：用段落样式 [TextIndent] 实现，不插入任何字符。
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
        val source = asCharSequence()
        val sourceLength = source.length
        if (sourceLength == 0) return

        val gapPositions = if (paragraphGapEnabled && paragraphGap.isSpecified) {
            collectParagraphGaps(source)
        } else {
            emptyList()
        }

        // prefix[i]：源位置 i 之前累计插入的字符数，用于把源坐标换算成显示坐标
        val gapFlags = BooleanArray(sourceLength + 1)
        for (position in gapPositions) gapFlags[position] = true
        val prefix = IntArray(sourceLength + 1)
        var running = 0
        for (index in 0..sourceLength) {
            prefix[index] = running
            if (gapFlags[index]) running += GAP_MARKER.length
        }

        // 倒序插入，避免前面的插入位置失效
        for (index in gapPositions.indices.reversed()) {
            replace(gapPositions[index], gapPositions[index], GAP_MARKER)
        }

        if (firstLineIndentChars > 0) {
            addStyle(
                ParagraphStyle(textIndent = TextIndent(firstLine = firstLineIndentChars.em)),
                0,
                length,
            )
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
            return clamped + prefix[clamped]
        }

        // 对话高亮：把成对引号包住的文字改成对话色，先于专注模式淡化应用，
        // 因此非当前段落里的对话仍会被淡化，不会抢走专注模式的视觉焦点。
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
     * 找出每行行首的第一句，返回闭区间列表（含句末标点）。
     *
     * 行首空白跳过；扫到第一个句末标点为止；超过上限字数还没结束就当这行没有可识别
     * 的句末标点，避免整章不写句号时把半章正文都放大。
     */
    private fun collectSentenceLeadRanges(source: CharSequence): List<IntRange> {
        val n = source.length
        if (n < MIN_SENTENCE_LEAD_CHARS) return emptyList()
        val result = ArrayList<IntRange>()
        var lineStart = 0
        while (lineStart < n) {
            var cursor = lineStart
            while (cursor < n && isLeadPadding(source[cursor])) cursor++
            if (cursor < n && source[cursor] != '\n' && source[cursor] != '\r') {
                var end = cursor
                var hitBoundary = false
                while (end < n && end - cursor < MAX_SENTENCE_LEAD_CHARS) {
                    val char = source[end]
                    if (char == '\n' || char == '\r') {
                        hitBoundary = true
                        break
                    }
                    end++
                    if (char in SENTENCE_TERMINATORS) {
                        // 连续标点（……或？！）与紧随的收引号一并吃掉，
                        // 避免只放大半个省略号、或把右引号漏在加粗范围外。
                        while (end < n && end - cursor < MAX_SENTENCE_LEAD_CHARS &&
                            (source[end] in SENTENCE_TERMINATORS || source[end] in CLOSING_BRACKETS)
                        ) {
                            end++
                        }
                        hitBoundary = true
                        break
                    }
                }
                if (end >= n) hitBoundary = true
                // 撞到字数上限仍没出现句子边界，说明这行没有可识别的收尾，整行不动。
                if (hitBoundary && end - cursor >= MIN_SENTENCE_LEAD_CHARS) result += cursor until end
            }
            while (lineStart < n && source[lineStart] != '\n') lineStart++
            lineStart++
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
    private fun collectParagraphGaps(source: CharSequence): List<Int> {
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

    private companion object {
        /** 零宽空格 + 换行：形成一行不含可见内容的空行。 */
        const val GAP_MARKER = "\u200B\n"

        /** 空行占位字符的字号，压到最小以免影响段间距的计算。 */
        val MARKER_FONT_SIZE = 1.sp

        /** 单次最多绘制的命中高亮数量，避免长篇正文里单字查找拖慢每一帧。 */
        const val MAX_HIGHLIGHTED_MATCHES = 2_000

        /** 单次最多着色的对话区间数量，长篇对话密集的章节也不会拖慢每一帧。 */
        const val MAX_DIALOGUE_RANGES = 500

        /** 句首放大的最短字数，太短的一律不动。 */
        const val MIN_SENTENCE_LEAD_CHARS = 2

        /** 句首放大最长扫到的字数，超过就认为本行没有可识别的句末标点。 */
        const val MAX_SENTENCE_LEAD_CHARS = 40

        /** 单次最多放大的句首数量，与对话着色上限同量级。 */
        const val MAX_SENTENCE_LEADS = 500

        /** 句末标点：以中文全角与英文叹问为主，避开小数点把句子截断。 */
        val SENTENCE_TERMINATORS: Set<Char> = setOf('。', '！', '？', '…', '；', '!', '?', ';')

        /** 收尾引号与括号：紧跟在句末标点后时要一起纳入放大范围，否则右侧会缺一截。 */
        val CLOSING_BRACKETS: Set<Char> = setOf('」', '』', '”', '’', '"', '】', '》', '）')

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
