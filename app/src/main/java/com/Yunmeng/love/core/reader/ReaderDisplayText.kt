package com.Yunmeng.love.core.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.Yunmeng.love.core.editor.EditorDisplayTransformation

/**
 * 阅读页正文显示层排版：共用章节编辑器的缩进、自动空一行、句首放大、对话高亮规则。
 *
 * 编辑器走 EditorDisplayTransformation（OutputTransformation）的显示层，阅读页正文是只读的
 * 整章文本，没有输入缓冲区，所以这里直接用编辑器那份 [EditorDisplayTransformation.displayLayoutOf]
 * 排版计划渲染：
 * 1. displayTextOf：段首补全角空格缩进、段落之间补空行，正文本身不插任何字符；
 * 2. styleOf：在展示坐标上套句首放大与对话高亮，判定规则同样来自
 *    EditorDisplayTransformation，不另写一套。
 */
object ReaderDisplayText {

    /** 生成阅读页展示文本：段首缩进与自动空一行。 */
    fun displayTextOf(
        source: String,
        indentChars: Int,
        autoBlankLine: Boolean = false,
    ): String {
        if (source.isEmpty()) return source
        val layout = EditorDisplayTransformation.displayLayoutOf(
            source = source,
            indentChars = indentChars,
            includeTrailingParagraph = false,
            autoBlankLine = autoBlankLine,
        )
        if (layout.insertCount == 0) return source
        return layout.render(source)
    }

    /** 在展示文本上套句首放大与对话高亮。 */
    fun styleOf(
        source: String,
        displayText: String,
        indentChars: Int,
        sentenceLeadStyle: SpanStyle?,
        dialogueColor: Color,
        autoBlankLine: Boolean = false,
    ): AnnotatedString {
        val builder = AnnotatedString.Builder(displayText)
        if (source.isEmpty() || displayText.isEmpty()) return builder.toAnnotatedString()
        // 排版插入点、句首、对话三件事原来各扫一遍整章（长章节三遍），这里合并成一遍：
        // 插入点必须扫到全文，句首与对话顺路收集，结果与分别扫描逐项一致。
        val scan = EditorDisplayTransformation.scanLayoutAndStyles(
            source = source,
            indentChars = indentChars,
            autoBlankLine = autoBlankLine,
            collectLeads = sentenceLeadStyle != null,
            collectDialogue = dialogueColor != Color.Unspecified,
            includeTrailingParagraph = false,
        )
        val layout = scan.layout
        fun displayOffset(sourcePosition: Int): Int = layout.map(sourcePosition)
        if (sentenceLeadStyle != null) {
            val leads = scan.sentenceLeads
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
            val pairs = scan.dialogueRanges
            // 对话色只有一种，样式建一次复用：原来每个对话区间都新建一个 SpanStyle
            val dialogueStyle = SpanStyle(color = dialogueColor)
            var applied = 0
            var pairIndex = 0
            while (pairIndex + 1 < pairs.size &&
                applied < EditorDisplayTransformation.MAX_DIALOGUE_RANGES) {
                val start = displayOffset(pairs[pairIndex])
                val endExclusive = displayOffset(pairs[pairIndex + 1] + 1)
                if (endExclusive > start && endExclusive <= displayText.length) {
                    builder.addStyle(dialogueStyle, start, endExclusive)
                    applied++
                }
                pairIndex += 2
            }
        }
        return builder.toAnnotatedString()
    }
}
