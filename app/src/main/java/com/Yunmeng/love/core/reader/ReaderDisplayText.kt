package com.Yunmeng.love.core.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.TextUnit
import com.Yunmeng.love.core.editor.EditorDisplayTransformation

/**
 * 阅读页正文显示层排版：共用章节编辑器缩进、段间空行、句首放大、对话高亮规则。
 *
 * 编辑器走 EditorDisplayTransformation（OutputTransformation）的显示层，阅读页正文是只读的
 * 整章文本，没有输入缓冲区，所以这里直接用编辑器那份 [EditorDisplayTransformation.displayLayoutOf]
 * 排版计划渲染：
 * 1. displayTextOf：段首补全角空格缩进，段落之间把整段换行序列压成「一个换行 + 空行标记」，
 *    因此不管正文里敲了几个回车，段落之间恒定只有一行空行；
 * 2. styleOf：在展示坐标上套空行行高、句首放大与对话高亮，判定规则同样来自
 *    EditorDisplayTransformation，不另写一套。
 */
object ReaderDisplayText {

    /**
     * 生成阅读页展示文本：段首缩进 + 段间一行空行。
     *
     * [paragraphGap] 已指定时按编辑器同一份排版计划插入 [EditorDisplayTransformation.GAP_REPLACEMENT]。
     */
    fun displayTextOf(
        source: String,
        indentChars: Int,
        paragraphGap: TextUnit = TextUnit.Unspecified,
    ): String {
        if (source.isEmpty()) return source
        val layout = EditorDisplayTransformation.displayLayoutOf(
            source = source,
            indentChars = indentChars,
            paragraphGapEnabled = paragraphGap != TextUnit.Unspecified,
        )
        if (layout.gapCount == 0 && layout.indentPositions.isEmpty()) return source
        return layout.render(source)
    }

    /** 在展示文本上套段落空行行高、句首放大与对话高亮。 */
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

        val gapEnabled = paragraphGap != TextUnit.Unspecified
        val layout = EditorDisplayTransformation.displayLayoutOf(
            source = source,
            indentChars = indentChars,
            paragraphGapEnabled = gapEnabled,
        )

        fun displayOffset(sourcePosition: Int): Int = layout.map(sourcePosition)

        if (gapEnabled) {
            for (markerStart in layout.gapMarkerOffsets()) {
                val markerEnd = markerStart + 1
                if (markerStart < 0 || markerEnd > displayText.length) continue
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

        if (dialogueColor != Color.Unspecified) {
            val pairs = EditorDisplayTransformation.dialoguePairs(source)
            var applied = 0
            var pairIndex = 0
            while (pairIndex + 1 < pairs.size &&
                applied < EditorDisplayTransformation.MAX_DIALOGUE_RANGES
            ) {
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
}
