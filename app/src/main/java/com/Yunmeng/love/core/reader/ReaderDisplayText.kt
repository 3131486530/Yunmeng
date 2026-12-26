package com.Yunmeng.love.core.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.TextUnit
import com.Yunmeng.love.core.editor.EditorDisplayTransformation

/**
 * 阅读页正文显示层排版：共用章节编辑器缩进、段间空行、句首放大、对话高亮规则。
 * 编辑器走 EditorDisplayTransformation（OutputTransformation）的显示层，
 * 阅读页正文是只读的整章文本，无输入缓冲区，此处做等价两步：
 * 1. displayTextOf：段落首行缩进以全角空格真实插进展示文本，段间再插一个空行标记；
 * 2. styleOf：在展示坐标上套空行行高、句首放大与对话高亮，
 *    判定规则调用 EditorDisplayTransformation.sentenceLeadPositions 与 dialoguePairs，不另写一套。
 */
object ReaderDisplayText {

    /**
     * 生成阅读页显示文本：段落首行插入 [indentChars] 个全角空格，
     * [paragraphGap] 已指定时按编辑器同一份位置表插入 [EditorDisplayTransformation.GAP_MARKER]。
     *
     * 插入点与编辑器显示层完全一致：同一位置先补空行再补缩进。
     */
    fun displayTextOf(
        source: String,
        indentChars: Int,
        paragraphGap: TextUnit = TextUnit.Unspecified,
    ): String {
        if (source.isEmpty()) return source
        val plan = InsertPlan.of(source, indentChars, paragraphGap.isSpecified)
        if (plan.size == 0) return source
        val builder = StringBuilder(plan.displayLength)
        var copied = 0
        for (index in 0 until plan.size) {
            val insertAt = plan.positions[index].coerceIn(0, source.length)
            if (insertAt > copied) {
                builder.append(source, copied, insertAt)
                copied = insertAt
            }
            builder.append(plan.texts[index])
        }
        if (copied < source.length) {
            builder.append(source, copied, source.length)
        }
        return builder.toString()
    }

    fun styleOf(
        source: String,
        displayText: String,
        indentChars: Int,
        sentenceLeadStyle: SpanStyle?,
        dialogueColor: Color,
        paragraphGap: TextUnit = TextUnit.Unspecified,
    ): AnnotatedString {
        val builder = AnnotatedString.Builder(displayText)
        if (source.isEmpty() || displayText.isEmpty()) return builder.toAnnotatedString()

        val plan = InsertPlan.of(source, indentChars, paragraphGap.isSpecified)

        /** 源坐标换算到展示坐标，口径与编辑器 map() 一致：含该位置自身的插入。 */
        fun displayOffset(sourcePosition: Int): Int = sourcePosition.coerceIn(0, source.length) +
            plan.cumulative[plan.upperBound(sourcePosition)]

        // 段间空行：给标记行套一整行行高，再压到最小字号，空行高度才由行高说话。
        if (paragraphGap.isSpecified) {
            for (position in plan.gapPositions) {
                // 空行标记插在该位置最前面，取「不含自身」的累计
                val markerStart = position + plan.cumulative[plan.lowerBound(position)]
                val markerEnd = markerStart + 1
                if (markerEnd > displayText.length) continue
                builder.addStyle(ParagraphStyle(lineHeight = paragraphGap), markerStart, markerEnd)
                builder.addStyle(
                    SpanStyle(fontSize = EditorDisplayTransformation.MARKER_FONT_SIZE),
                    markerStart,
                    markerEnd,
                )
            }
        }

        if (sentenceLeadStyle != null) {
            val leads = EditorDisplayTransformation.sentenceLeadPositions(source)
            var applied = 0
            for (leadPosition in leads) {
                if (applied >= EditorDisplayTransformation.MAX_SENTENCE_LEADS) break
                val leadStart = displayOffset(leadPosition)
                val leadEnd = displayOffset(leadPosition + 1)
                if (leadEnd > leadStart && leadEnd <= displayText.length) {
                    builder.addStyle(sentenceLeadStyle, leadStart, leadEnd)
                    applied++
                }
            }
        }

        if (dialogueColor.isSpecified) {
            val pairs = EditorDisplayTransformation.dialoguePairs(source)
            var applied = 0
            var pairIndex = 0
            while (pairIndex + 1 < pairs.size && applied < EditorDisplayTransformation.MAX_DIALOGUE_RANGES) {
                val start = displayOffset(pairs[pairIndex])
                val endExclusive = displayOffset(pairs[pairIndex + 1] + 1)
                if (endExclusive > start && endExclusive <= displayText.length) {
                    builder.addStyle(SpanStyle(color = dialogueColor), start, endExclusive)
                    applied++
                }
                pairIndex += 2
            }
        }

        return builder.toAnnotatedString()
    }

    /**
     * 展示文本插入计划：插入位置升序、每个位置的插入文本、以及前缀累计长度。
     *
     * 编辑器把缩进与空行归并成一张表做二分换算，这边保持同一个口径，
     * 阅读页的放大与着色才能和编辑器落在同一个字上。
     */
    private class InsertPlan(
        val positions: IntArray,
        val texts: Array<String>,
        val cumulative: IntArray,
        val gapPositions: IntArray,
        val displayLength: Int,
    ) {
        val size: Int get() = positions.size

        /** 第一个插入位置 > position 的下标，对应「含该位置自身插入」的累计。 */
        fun upperBound(position: Int): Int {
            var low = 0
            var high = size - 1
            var result = size
            while (low <= high) {
                val middle = (low + high) ushr 1
                if (positions[middle] > position) {
                    result = middle
                    high = middle - 1
                } else {
                    low = middle + 1
                }
            }
            return result
        }

        /** 第一个插入位置 >= position 的下标，对应「不含该位置自身插入」的累计。 */
        fun lowerBound(position: Int): Int {
            var low = 0
            var high = size - 1
            var result = size
            while (low <= high) {
                val middle = (low + high) ushr 1
                if (positions[middle] >= position) {
                    result = middle
                    high = middle - 1
                } else {
                    low = middle + 1
                }
            }
            return result
        }

        companion object {
            fun of(source: String, indentChars: Int, gapEnabled: Boolean): InsertPlan {
                val indentText =
                    if (indentChars > 0) EditorDisplayTransformation.INDENT_CHAR.toString().repeat(indentChars) else ""
                val gapPositions = if (gapEnabled) {
                    EditorDisplayTransformation.paragraphGapPositions(source)
                } else {
                    EMPTY_INTS
                }
                val indentPositions = if (indentText.isNotEmpty()) {
                    EditorDisplayTransformation.paragraphIndents(source)
                } else {
                    EMPTY_INTS
                }
                if (gapPositions.isEmpty() && indentPositions.isEmpty()) {
                    return InsertPlan(EMPTY_INTS, EMPTY_TEXTS, EMPTY_INTS, EMPTY_INTS, source.length)
                }
                val merged = ArrayList<Int>(gapPositions.size + indentPositions.size)
                val texts = ArrayList<String>(gapPositions.size + indentPositions.size)
                var gapIndex = 0
                var indentIndex = 0
                var displayLength = source.length
                // 两个位置表本身升序，直接归并；同一位置先空行后缩进，与编辑器插入顺序一致
                while (gapIndex < gapPositions.size || indentIndex < indentPositions.size) {
                    val nextGap = if (gapIndex < gapPositions.size) gapPositions[gapIndex] else Int.MAX_VALUE
                    val nextIndent =
                        if (indentIndex < indentPositions.size) indentPositions[indentIndex] else Int.MAX_VALUE
                    val position = minOf(nextGap, nextIndent)
                    val text = StringBuilder()
                    if (nextGap == position) {
                        text.append(EditorDisplayTransformation.GAP_MARKER)
                        gapIndex++
                    }
                    if (nextIndent == position) {
                        text.append(indentText)
                        indentIndex++
                    }
                    merged.add(position)
                    texts.add(text.toString())
                    displayLength += text.length
                }
                val cumulative = IntArray(texts.size + 1)
                for (index in texts.indices) {
                    cumulative[index + 1] = cumulative[index] + texts[index].length
                }
                return InsertPlan(
                    positions = merged.toIntArray(),
                    texts = texts.toTypedArray(),
                    cumulative = cumulative,
                    gapPositions = gapPositions,
                    displayLength = displayLength,
                )
            }
        }
    }

    private val EMPTY_INTS: IntArray = IntArray(0)
    private val EMPTY_TEXTS: Array<String> = emptyArray()
}
