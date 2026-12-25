package com.Yunmeng.love.core.reader

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection

/**
 * 真实分页结果：记录每一页在整章文本中的字符区间，以及该页首字符所属的段落索引。
 *
 * 页面以「行边界」切分，因此从 startOffset 开始的子串重新排版时，与整章排版的行断点保持一致，
 * 不会出现半行、串行的问题。
 */
data class ReaderPage(
    val startOffset: Int,
    val endOffset: Int,
    val paragraphIndex: Int,
) {
    fun textOf(source: String): String {
        val from = startOffset.coerceIn(0, source.length)
        val to = endOffset.coerceIn(from, source.length)
        return source.substring(from, to)
    }
}

/**
 * 基于 TextMeasurer + Paragraph 布局的真实分页器：先按可用宽度对整章文本做一次完整排版，
 * 再依据逐行 top/bottom 坐标按可用高度切页，而不是用固定行数或估算字数凑页。
 */
object ReaderPaginator {

    /** 计算每个段落的起始字符偏移（段落以 '\n' 分隔，与阅读页的段落索引保持一致）。 */
    fun paragraphStartsOf(text: String): IntArray {
        if (text.isEmpty()) return intArrayOf(0)
        val starts = ArrayList<Int>(64)
        starts.add(0)
        for (index in text.indices) {
            if (text[index] == '\n') {
                starts.add(index + 1)
            }
        }
        return starts.toIntArray()
    }

    /** 找到 offset 所在段落的索引。 */
    fun paragraphIndexFor(starts: IntArray, offset: Int): Int {
        if (starts.isEmpty()) return 0
        var low = 0
        var high = starts.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (starts[mid] <= offset) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    fun paginate(
        text: String,
        measurer: TextMeasurer,
        style: TextStyle,
        widthPx: Int,
        heightPx: Int,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    ): List<ReaderPage> = paginate(
        text = AnnotatedString(text),
        measurer = measurer,
        style = style,
        widthPx = widthPx,
        heightPx = heightPx,
        layoutDirection = layoutDirection,
    )

    /**
     * 带显示层样式的分页：句首放大改变了字宽，必须先带样式排版再切行，
     * 否则切页边界会与阅读页真实排版不一致，出现半行或串行。
     */
    fun paginate(
        text: AnnotatedString,
        measurer: TextMeasurer,
        style: TextStyle,
        widthPx: Int,
        heightPx: Int,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    ): List<ReaderPage> {
        val raw = text.text
        if (raw.isEmpty() || widthPx <= 0 || heightPx <= 0) return emptyList()

        val layout: TextLayoutResult = measurer.measure(
            text = text,
            style = style,
            constraints = Constraints(maxWidth = widthPx),
            layoutDirection = layoutDirection,
            skipCache = true,
        )
        if (layout.lineCount <= 0) return emptyList()

        val starts = paragraphStartsOf(raw)
        val pages = ArrayList<ReaderPage>(16)

        var pageStart = 0
        var pageTop = layout.getLineTop(0)
        var pageFirstLine = 0

        for (line in 0 until layout.lineCount) {
            val lineBottom = layout.getLineBottom(line)
            val overflows = line > pageFirstLine && (lineBottom - pageTop) > heightPx
            if (!overflows) continue

            val nextLineStart = layout.getLineStart(line)
            if (nextLineStart > pageStart) {
                pages.add(
                    ReaderPage(
                        startOffset = pageStart,
                        endOffset = nextLineStart,
                        paragraphIndex = paragraphIndexFor(starts, pageStart),
                    ),
                )
            }
            pageStart = nextLineStart
            pageTop = layout.getLineTop(line)
            pageFirstLine = line
        }

        if (pageStart < raw.length || pages.isEmpty()) {
            pages.add(
                ReaderPage(
                    startOffset = pageStart.coerceAtMost(raw.length),
                    endOffset = raw.length,
                    paragraphIndex = paragraphIndexFor(starts, pageStart.coerceAtMost(raw.length)),
                ),
            )
        }

        return pages
    }
}
