package com.Yunmeng.love.core.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.Yunmeng.love.core.editor.EditorDisplayTransformation

/**
 * 阅读页正文的显示层排版：与写作台章节编辑器共用同一套缩进、句首放大与对话高亮规则。
 *
 * 编辑器走 [EditorDisplayTransformation]（OutputTransformation，只在渲染管线里改显示文本），
 * 阅读页正文是只读的整章文本，没有输入缓冲区，因此这里做等价的两步：
 *
 * 1. [displayTextOf]：把段落首行缩进以全角空格真实插进展示文本，与编辑器显示层插入的字符完全一致；
 * 2. [styleOf]：在插入后的展示坐标上套句首放大与对话着色，判定规则直接调用
 *    [EditorDisplayTransformation.sentenceLeadPositions] 与 [EditorDisplayTransformation.dialoguePairs]，
 *    不另写一套，保证两边放大的字与着色的引号区间逐字一致。
 *
 * 插入只发生在段首，不增删换行符，因此展示文本的段落索引与正文章节完全对齐，
 * 阅读进度（按段落索引保存）不需要额外换算。
 */
object ReaderDisplayText {

    /**
     * 生成阅读页展示文本：段落首行插入 [indentChars] 个全角空格，与该段手打缩进的情况一致。
     *
     * 编辑器侧未启用段间空行（`paragraphGapEnabled` 固定 false），这里同样不插入空行，
     * 保证阅读页与编辑器看到的正文排版一致。
     */
    fun displayTextOf(source: String, indentChars: Int): String {
        if (source.isEmpty() || indentChars <= 0) return source
        val indentPositions = EditorDisplayTransformation.paragraphIndents(source)
        if (indentPositions.isEmpty()) return source
        val indentText = EditorDisplayTransformation.INDENT_CHAR.toString().repeat(indentChars)
        val builder = StringBuilder(source.length + indentPositions.size * indentChars)
        var copied = 0
        for (position in indentPositions) {
            val insertAt = position.coerceIn(0, source.length)
            if (insertAt > copied) {
                builder.append(source, copied, insertAt)
                copied = insertAt
            }
            builder.append(indentText)
        }
        if (copied < source.length) {
            builder.append(source, copied, source.length)
        }
        return builder.toString()
    }

    /**
     * 给展示文本套上编辑器同款样式：句首放大与对话高亮。
     *
     * [sentenceLeadStyle] 为 null 表示编辑器里关掉了句首放大；[dialogueColor] 未指定表示关闭对话高亮。
     * 应用顺序与编辑器一致：先句首，再对话（对话在后，避免引号内文字被其它同属性 span 覆盖）。
     */
    fun styleOf(
        source: String,
        displayText: String,
        indentChars: Int,
        sentenceLeadStyle: SpanStyle?,
        dialogueColor: Color,
    ): AnnotatedString {
        val builder = AnnotatedString.Builder(displayText)
        if (source.isEmpty() || displayText.isEmpty()) return builder.toAnnotatedString()

        // 段首缩进使展示坐标比源坐标多出「该位置之前已插入的缩进字符数」，
        // 与编辑器 map() 的「含自身插入」口径一致：光标/样式都落在缩进右侧的那个字上。
        val indentPositions =
            if (indentChars > 0) EditorDisplayTransformation.paragraphIndents(source) else EMPTY_INTS

        fun displayOffset(sourcePosition: Int): Int {
            val clamped = sourcePosition.coerceIn(0, source.length)
            if (indentPositions.isEmpty()) return clamped
            var inserted = 0
            for (position in indentPositions) {
                if (position > clamped) break
                inserted += indentChars
            }
            return clamped + inserted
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

    private val EMPTY_INTS: IntArray = IntArray(0)
}
