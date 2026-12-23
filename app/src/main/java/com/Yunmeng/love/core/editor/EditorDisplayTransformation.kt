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
    }
}
