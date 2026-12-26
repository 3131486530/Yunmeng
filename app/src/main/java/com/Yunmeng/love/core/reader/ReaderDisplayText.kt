package com.Yunmeng.love.core.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import com.Yunmeng.love.core.editor.EditorDisplayTransformation

/**
 * 阅读页正文显示层排版：共用章节编辑器的缩进、段间距、句首放大、对话高亮规则。
 *
 * 编辑器走 EditorDisplayTransformation（OutputTransformation）的显示层，阅读页正文是只读的
 * 整章文本，没有输入缓冲区，所以这里直接用编辑器那份 [EditorDisplayTransformation.displayLayoutOf]
 * 排版计划渲染：
 * 1. displayTextOf：段首补全角空格缩进，正文本身不插任何字符，展示文本与源文本只差缩进；
 * 2. styleOf：在展示坐标上套段间距、句首放大与对话高亮，判定规则同样来自
 *    EditorDisplayTransformation，不另写一套。
 */
object ReaderDisplayText {

    /** 生成阅读页展示文本：段首缩进。 */
    fun displayTextOf(source: String, indentChars: Int): String {
        if (source.isEmpty()) return source
        val layout = EditorDisplayTransformation.displayLayoutOf(source, indentChars)
        if (layout.indentPositions.isEmpty()) return source
        return layout.render(source)
    }

    /**
     * 在展示文本上套段间距、句首放大与对话高亮。
     *
     * [paragraphLineHeight] 是段末行的目标行高（基础行高 + 段间距）：段间距靠抬升段末那一行的
     * 行高实现，不插任何字符，所以展示文本与源文本只差缩进，分页与坐标换算都不受段间距影响。
     */
    fun styleOf(
        source: String,
        displayText: String,
        indentChars: Int,
        sentenceLeadStyle: SpanStyle?,
        dialogueColor: Color,
        paragraphLineHeight: TextUnit = TextUnit.Unspecified,
    ): AnnotatedString {
        val builder = AnnotatedString.Builder(displayText)
        if (source.isEmpty() || displayText.isEmpty()) return builder.toAnnotatedString()

        val layout = EditorDisplayTransformation.displayLayoutOf(source, indentChars)

        fun displayOffset(sourcePosition: Int): Int = layout.map(sourcePosition)

        if (paragraphLineHeight.isSpecified && paragraphLineHeight.value > 0f) {
            val gapFontSize =
                paragraphLineHeight / EditorDisplayTransformation.PARAGRAPH_GAP_FONT_RATIO
            for (sourceBreak in EditorDisplayTransformation.paragraphEndBreaks(source)) {
                val start = displayOffset(sourceBreak)
                val end = start + 1
                if (start >= 0 && end <= displayText.length) {
                    builder.addStyle(SpanStyle(fontSize = gapFontSize), start, end)
                }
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
