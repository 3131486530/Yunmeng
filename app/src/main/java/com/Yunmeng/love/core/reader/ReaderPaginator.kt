package com.Yunmeng.love.core.reader

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 正文可用尺寸的一次快照：整章排版只跟这三个量与样式有关。
 *
 * 阅读页把它从正文组件里回传出来，界面就能在后台提前把下一章按同样的几何排好版。
 */
@Immutable
data class ReaderMeasureSpec(
    val widthPx: Int,
    val heightPx: Int,
    val density: Density,
    val layoutDirection: LayoutDirection,
)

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
 * 一次整章排版里与「页高」无关的部分：每行的起始字符与上下纵坐标（纵坐标是像素，用 Float）。
 *
 * 页高是唯一会随界面状态变化的量（工具栏显隐、底部页码栏出现、行距调整），
 * 而行断点只由内容、样式、可用宽度与排版方向决定。把行表留下来，
 * 页高变了只需要重切页，不必再让 TextMeasurer 把整章重新排一遍。
 */
internal class ReaderLineMetrics(
    val lineCount: Int,
    val lineStarts: IntArray,
    val lineTops: FloatArray,
    val lineBottoms: FloatArray,
    val paragraphStarts: IntArray,
) {
    companion object {
        fun from(layout: TextLayoutResult, paragraphStarts: IntArray): ReaderLineMetrics {
            val count = layout.lineCount
            val starts = IntArray(count)
            val tops = FloatArray(count)
            val bottoms = FloatArray(count)
            for (index in 0 until count) {
                starts[index] = layout.getLineStart(index)
                tops[index] = layout.getLineTop(index)
                bottoms[index] = layout.getLineBottom(index)
            }
            return ReaderLineMetrics(count, starts, tops, bottoms, paragraphStarts)
        }
    }
}

/**
 * 行级排版缓存：键由内容指纹、字号样式、可用宽度、排版方向共同决定。
 *
 * 与 [ReaderPageCache] 的区别在于这一层不含页高，所以「页高变了」不会再击穿整章排版；
 * 字号、字体、宽度、横竖排版方向变了才需要真正重排一次。
 */
internal object ReaderLineCache {
    private const val MAX_ENTRIES = 6

    private val entries = object : LinkedHashMap<String, ReaderLineMetrics>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, ReaderLineMetrics>,
        ): Boolean = size > MAX_ENTRIES
    }

    fun keyOf(
        contentHash: Int,
        textLength: Int,
        style: TextStyle,
        widthPx: Int,
        layoutDirection: LayoutDirection,
    ): String = buildString(48) {
        append(contentHash).append('#')
        append(textLength).append('#')
        append(style.hashCode()).append('#')
        append(widthPx).append('#')
        append(layoutDirection)
    }

    @Synchronized
    fun get(key: String): ReaderLineMetrics? = entries[key]

    @Synchronized
    fun put(key: String, metrics: ReaderLineMetrics) {
        entries[key] = metrics
    }

    @Synchronized
    fun clear() {
        entries.clear()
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
     * 否则切页边界与阅读页真实排版不一致，出现半行或串行。
     *
     * 排版结果按「内容 + 样式 + 宽度 + 方向」缓存行表，页高不参与排版键：
     * 工具栏显隐、页码栏出现这类只改可用高度的情况，拿缓存行表重切页即可。
     */
    fun paginate(
        text: AnnotatedString,
        measurer: TextMeasurer,
        style: TextStyle,
        widthPx: Int,
        heightPx: Int,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
        /**
         * 调用方已经算过的内容指纹。AnnotatedString.hashCode 是 O(文本长度) 的深比较，
         * 界面侧本来就按内容 remember 了一份，传进来就不再对整章重算一次。
         */
        contentHash: Int? = null,
    ): List<ReaderPage> {
        val raw = text.text
        if (raw.isEmpty() || widthPx <= 0 || heightPx <= 0) return emptyList()

        val metrics = metricsOf(
            text = text,
            measurer = measurer,
            style = style,
            widthPx = widthPx,
            layoutDirection = layoutDirection,
            contentHash = contentHash ?: text.hashCode(),
        )
        if (metrics.lineCount <= 0) return emptyList()
        return cutPages(raw, metrics, heightPx)
    }

    /** 首屏先排的页数：够第一眼看到正文、再顺手翻一两下，剩下的交给后台补。 */
    private const val READER_HEAD_PAGES = 3

    /** 首屏前缀测量的起始预算：一两页正文通常就在这个量级。 */
    private const val READER_HEAD_START_CHARS = 2_400

    /** 前缀测量最多加到这么多字：再往上主线程等得就不划算了，剩下的交给后台。 */
    private const val READER_HEAD_MAX_CHARS = 16_000

    /**
     * 只排前面几页：没缓存过的章第一次上屏时，先在前台把第一屏排出来，整章留给后台补。
     *
     * 整章测量是进页那一帧的主要成本——两万字量级压在主线程上要十几毫秒，而用户第一眼只看得到
     * 第一页。这里只量文本前缀，页边界仍是真实断行算出来的：贪心断行只依赖「当前行起始位置之后
     * 的内容」，前缀截断只影响最后一行，所以前几页的边界跟整章排版完全一致，整章补上来时
     * 当前页不需要重新定位，也不会先闪一页再跳到记住的那一页。
     *
     * 只返回「后面还有正文」的页：前缀被截断时最后一页的结束位置不可信，不能拿去上屏。
     * 一页都确认不出来（整章本来就一页）就返回 null，调用方回退到整章排版，行为与以前一样。
     *
     * 前缀行表不写 [ReaderLineCache]：它是「前 2400 字」的行表，不是整章的行表，
     * 写进去只会把真正有用的整章行表挤掉。
     */
    fun paginateHead(
        text: AnnotatedString,
        measurer: TextMeasurer,
        style: TextStyle,
        widthPx: Int,
        heightPx: Int,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
        maxPages: Int = READER_HEAD_PAGES,
    ): List<ReaderPage>? {
        val raw = text.text
        if (raw.isEmpty() || widthPx <= 0 || heightPx <= 0 || maxPages <= 0) return null
        val limit = minOf(raw.length, READER_HEAD_MAX_CHARS)
        var budget = minOf(limit, READER_HEAD_START_CHARS)
        while (true) {
            val prefix = text.subSequence(0, budget)
            val layout = measurer.measure(
                text = prefix,
                style = style,
                constraints = Constraints(maxWidth = widthPx),
                layoutDirection = layoutDirection,
                skipCache = true,
            )
            val metrics = ReaderLineMetrics.from(layout, paragraphStartsOf(prefix.text))
            val confirmed = if (metrics.lineCount <= 0) {
                emptyList()
            } else {
                // 结束位置正好是前缀末尾的那一页可能是被截断的，丢掉。
                cutPages(prefix.text, metrics, heightPx).filter { it.endOffset < budget }
            }
            if (confirmed.size >= maxPages || budget >= limit) {
                return confirmed.take(maxPages).ifEmpty { null }
            }
            budget = minOf(limit, budget * 2)
        }
    }

    /**
     * 后台整章排版：把「一次完整测量」挪出主线程，主线程只拿行表按页高切页。
     *
     * 整章测量是按字形逐字断行的纯计算，一章几千到十几万字，压在主线程上就是进页、换章时被
     * 排版整个占住的那一帧。切页只是几百次整数与浮点比较，放在主线程上是微秒级。
     *
     * 后台用独立的 TextMeasurer（关掉自身缓存、单独的字体解析器），不与主线程那份共享可变状态；
     * 任何一步出错都返回 null，调用方回退到主线程同步排版，宁可慢一点也不会崩。
     */
    suspend fun paginateAsync(
        text: AnnotatedString,
        context: Context,
        style: TextStyle,
        widthPx: Int,
        heightPx: Int,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
        contentHash: Int,
        density: Density,
    ): List<ReaderPage>? {
        val raw = text.text
        if (raw.isEmpty() || widthPx <= 0 || heightPx <= 0) return emptyList()

        val key = ReaderLineCache.keyOf(
            contentHash = contentHash,
            textLength = text.length,
            style = style,
            widthPx = widthPx,
            layoutDirection = layoutDirection,
        )
        val paginationKey = ReaderPageCache.keyOf(
            contentHash = contentHash,
            textLength = text.length,
            style = style,
            widthPx = widthPx,
            heightPx = heightPx,
            layoutDirection = layoutDirection,
        )
        ReaderPageCache.get(paginationKey)?.let { return it }
        ReaderLineCache.get(key)?.let { metrics ->
            return cutPages(raw, metrics, heightPx).also { pages ->
                ReaderPageCache.put(paginationKey, pages)
            }
        }

        val paragraphStarts = paragraphStartsOf(raw)
        val metrics = withContext(Dispatchers.Default) {
            runCatching {
                val resolver = backgroundFontResolver(context)
                val measurer = TextMeasurer(
                    defaultFontFamilyResolver = resolver,
                    defaultDensity = density,
                    defaultLayoutDirection = layoutDirection,
                    cacheSize = 0,
                )
                val layout = measurer.measure(
                    text = text,
                    style = style,
                    constraints = Constraints(maxWidth = widthPx),
                    layoutDirection = layoutDirection,
                    density = density,
                    fontFamilyResolver = resolver,
                    skipCache = true,
                )
                ReaderLineMetrics.from(layout, paragraphStarts)
            }.getOrNull()
        } ?: return null

        if (metrics.lineCount <= 0) return emptyList()
        ReaderLineCache.put(key, metrics)
        // 顺手把分页结果也写进页缓存：界面侧再问一次就能直接拿偏移区间，不必重切页。
        return cutPages(raw, metrics, heightPx).also { pages ->
            ReaderPageCache.put(paginationKey, pages)
        }
    }

    /** 后台测量专用的字体解析器：只被后台线程使用，避免和主线程那份缓存互相踩。 */
    private val backgroundResolver = AtomicReference<FontFamily.Resolver?>(null)

    private fun backgroundFontResolver(context: Context): FontFamily.Resolver {
        backgroundResolver.get()?.let { return it }
        val created = createFontFamilyResolver(context.applicationContext)
        backgroundResolver.compareAndSet(null, created)
        return backgroundResolver.get() ?: created
    }

    private fun metricsOf(
        text: AnnotatedString,
        measurer: TextMeasurer,
        style: TextStyle,
        widthPx: Int,
        layoutDirection: LayoutDirection,
        contentHash: Int,
    ): ReaderLineMetrics {
        val key = ReaderLineCache.keyOf(
            contentHash = contentHash,
            textLength = text.length,
            style = style,
            widthPx = widthPx,
            layoutDirection = layoutDirection,
        )
        ReaderLineCache.get(key)?.let { return it }

        val layout: TextLayoutResult = measurer.measure(
            text = text,
            style = style,
            constraints = Constraints(maxWidth = widthPx),
            layoutDirection = layoutDirection,
            skipCache = true,
        )
        val metrics = ReaderLineMetrics.from(layout, paragraphStartsOf(text.text))
        if (metrics.lineCount > 0) ReaderLineCache.put(key, metrics)
        return metrics
    }

    /** 按页高把行表切成页：行断点来自一次真实排版，切页只是坐标比较，不触发任何排版。 */
    private fun cutPages(
        raw: String,
        metrics: ReaderLineMetrics,
        heightPx: Int,
    ): List<ReaderPage> {
        val pages = ArrayList<ReaderPage>(16)

        var pageStart = 0
        var pageTop = metrics.lineTops[0]
        var pageFirstLine = 0

        for (line in 0 until metrics.lineCount) {
            val lineBottom = metrics.lineBottoms[line]
            val overflows = line > pageFirstLine && (lineBottom - pageTop) > heightPx
            if (!overflows) continue

            val nextLineStart = metrics.lineStarts[line]
            if (nextLineStart > pageStart) {
                pages.add(
                    ReaderPage(
                        startOffset = pageStart,
                        endOffset = nextLineStart,
                        paragraphIndex = paragraphIndexFor(metrics.paragraphStarts, pageStart),
                    ),
                )
            }
            pageStart = nextLineStart
            pageTop = metrics.lineTops[line]
            pageFirstLine = line
        }

        if (pageStart < raw.length || pages.isEmpty()) {
            val tail = pageStart.coerceAtMost(raw.length)
            pages.add(
                ReaderPage(
                    startOffset = tail,
                    endOffset = raw.length,
                    paragraphIndex = paragraphIndexFor(metrics.paragraphStarts, tail),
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
 * 容量保持很小：单章分页结果只是若干偏移区间，长期累积没有意义。
 */
object ReaderPageCache {
    // 每章分页结果只是若干偏移区间；放宽到 10 章后，连续读十几章再往回翻也不会重新排版。
    private const val MAX_ENTRIES = 10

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
        ReaderLineCache.clear()
    }
}
