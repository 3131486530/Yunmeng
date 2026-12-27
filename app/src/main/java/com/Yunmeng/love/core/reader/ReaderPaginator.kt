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

/**
 * 分页结果缓存：整章排版是阅读页进页的主要成本，同一章在同样式、同尺寸下的
 * 分页结果可以复用。目录来回跳、从相邻章翻回、屏幕尺寸短暂变化后复原，
 * 都不必再对整章重新排版一次。
 *
 * 键只由内容与几何参数决定（不按 chapterId），正文被改过、样式改了、
 * 尺寸或排版方向变了都会自然失效，不会读到过期分页。
 * 容量刻意保持很小：单章分页结果只是若干偏移区间，但长期累积没有意义。
 */
object ReaderPageCache {
    private const val MAX_ENTRIES = 2

    private val entries = object : LinkedHashMap<String, List<ReaderPage>>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, List<ReaderPage>>,
        ): Boolean = size > MAX_ENTRIES
    }

    fun keyOf(
        contentHash: Int,
        textLength: Int,
        style: TextStyle,
        widthPx: Int,
        heightPx: Int,
        layoutDirection: LayoutDirection,
    ): String = buildString(64) {
        append(contentHash).append('#')
        append(textLength).append('#')
        append(style.hashCode()).append('#')
        append(widthPx).append('x').append(heightPx).append('#')
        append(layoutDirection)
    }

    @Synchronized
    fun get(key: String): List<ReaderPage>? = entries[key]

    @Synchronized
    fun put(key: String, pages: List<ReaderPage>) {
        entries[key] = pages
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
