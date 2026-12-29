package com.Yunmeng.love.core.reader

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 进入一段内容时的落点意图。
 *
 * - [Restore]：单章/单话单独打开，按这段内容记住的页码进入；
 * - [FirstPage]：在连续阅读里从上一段的末页翻过来，从第一页开始，不沿用这段内容记着的页码；
 * - [LastPage]：在连续阅读里从下一段的第一页翻回来，停在末页，同样不沿用记着的页码。
 */
enum class ReadingEntry {
    Restore,
    FirstPage,
    LastPage,
}

/**
 * 跨页面续读的一次性落点意图。
 *
 * 轻小说换话是换路由、换一个新的阅读页实例，意图传不过去状态；
 * 这里按目标内容 id 暂存一次，新阅读页建会话时取走，其它入口拿到的仍然是 [ReadingEntry.Restore]。
 */
object ReaderEntryIntent {
    /** 同时在途的意图最多留几条：连续翻阅一次只会产生一条，留 8 条足够，超出的旧意图按最久未用淘汰。 */
    private const val MAX_PENDING = 8

    private val pending = object : LinkedHashMap<String, ReadingEntry>(MAX_PENDING, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, ReadingEntry>,
        ): Boolean = size > MAX_PENDING
    }

    /** 记下「接下来要进入 [contentId] 这段内容」时的落点意图。 */
    @Synchronized
    fun request(contentId: String, intent: ReadingEntry) {
        pending[contentId] = intent
    }

    /** 取走给 [contentId] 准备的意图；没有就按记住页码进入。 */
    @Synchronized
    fun consume(contentId: String): ReadingEntry = pending.remove(contentId) ?: ReadingEntry.Restore
}

/**
 * 通用的分页阅读会话：已分页结果、当前页、待恢复页只有这一份真值。
 *
 * 章节编辑器阅读页与轻小说阅读页共用这一个状态机，不再各写一套：
 * - 一段内容一个会话，[workId] + [contentId] 就是 [ReaderPositionStore] 里位置存储的键；
 * - 内容是「一章」或「一话」，页是「读到第几页」，两边的位置语义因此完全一致；
 * - 会话按内容创建、不按正文创建：原文换成译文只是重排，不能连阅读位置一起换掉；
 * - 结算只发生一次、且只发生在分页结果到达那一刻，之后译文替换、字号变化、可用高度变化
 *   导致的重排只做越界收敛，不会把用户已经翻到的位置拉回旧值；
 * - 落点意图 [entryIntent] 只在首次结算时生效：连续阅读跨章/跨话从末页翻过来的从第一页开始、
 *   从第一页翻回去的停在末页，单章/单话打开才按 [restoredPage] 记住的页码；
 * - 翻页越界返回 null，由调用方决定是切上一章/下一话还是什么都不做。
 */
@Stable
class ReadingSession(
    /** 位置存储的作品键：小说 id 或作品 id。 */
    val workId: String,
    /** 位置存储的内容键：章节 id 或话 id。 */
    contentId: String,
    /** 这段内容上次读到第几页，决定首次结算落点；没读过传 null 从首页开始。 */
    restoredPage: Int?,
    /** 进入这段内容时的落点意图，见 [ReadingEntry]。 */
    entryIntent: ReadingEntry = ReadingEntry.Restore,
) {

    /** 当前内容键。换内容时由 [followContent] 更新。 */
    var contentId: String by mutableStateOf(contentId)
        private set

    /** 这段内容上次读到第几页。 */
    var restoredPage: Int? by mutableStateOf(restoredPage)
        private set

    /** 进入这段内容时的落点意图，只在首次结算时生效。 */
    var entryIntent: ReadingEntry by mutableStateOf(entryIntent)
        private set

    var pages: List<ReaderPage> by mutableStateOf(emptyList())
        private set

    var pageIndex: Int by mutableIntStateOf(0)
        private set

    /** 当前分页结果对应的内容标识（章节 id 或话 id），用于换内容途中冻结页码。 */
    var pagesKey: Any? by mutableStateOf<Any?>(null)
        private set

    private var settled = false
    private var wantLastPage = false

    /** 分页是否已经属于给定内容。 */
    fun isReady(key: Any?): Boolean = pagesKey != null && pagesKey == key

    /**
     * 分页结果到达。
     *
     * 首次到达且这一章记着页码时按页码结算一次；其余情况只把当前页收敛到合法范围，
     * 不重新跳回旧值。
     */
    fun onPaginated(key: Any?, result: List<ReaderPage>) {
        // 只接受「属于当前这段内容」的分页结果。
        // 换内容途中迟到的上一次分页、或者调用方把这份分页标成了别的章节，一律丢弃：
        // 一旦收下，这一章（27 页）的页码就会按上一章（13 页）的合法范围去收敛，
        // 变成 26 -> 12，屏幕上出现「第一章里显示第 13 页」，随后真正的分页到达又被当成
        // 同内容重排只做越界收敛，错误落点就被固定下来。
        val keyText = key?.toString()
        if (keyText == null || contentId.isBlank() || keyText != contentId) return
        // 这份分页属于哪一段内容，决定旧的页码还能不能用：
        // 同一段内容重排（字号、可用高度、原文换译文）沿用当前页并只做越界收敛；
        // 换成另一段内容时上一段的页码没有意义，不能拿它去收敛。
        val sameContent = pagesKey != null && pagesKey == key
        pages = result
        pagesKey = key
        if (result.isEmpty()) {
            pageIndex = 0
            return
        }
        val restore = restoredPage
        if (!settled) {
            // 首次结算才决定落点，顺序是：续读意图 > 这段内容记着的页码 > 第一页。
            // 意图只在这里生效一次，之后重排仍按当前页做越界收敛，不会把用户翻到的位置拉回去。
            settled = true
            pageIndex = when {
                entryIntent == ReadingEntry.FirstPage -> 0
                entryIntent == ReadingEntry.LastPage -> result.lastIndex
                restore != null -> restore.coerceIn(0, result.lastIndex)
                else -> 0
            }
            return
        }
        pageIndex = if (sameContent) pageIndex.coerceIn(0, result.lastIndex) else 0
    }

    /** 登记：接下来的内容要停在末页（回翻上一章时用）。 */
    fun requestLastPage() {
        wantLastPage = true
    }

    /** 丢弃末页意图（用户自己选章节或翻页时调用）。 */
    fun dropLastPageFlag() {
        wantLastPage = false
    }

    /**
     * 内容就绪后一次性定位页码。
     *
     * @param targetPage 未要求末页时的目标页，通常是段落索引换算出的一页
     */
    fun settle(targetPage: Int) {
        if (pages.isEmpty()) {
            pageIndex = 0
            wantLastPage = false
            return
        }
        pageIndex = if (wantLastPage) pages.lastIndex else targetPage.coerceIn(0, pages.lastIndex)
        wantLastPage = false
        settled = true
    }

    /** 翻页成功返回新页码，越界返回 null（由调用方决定是否切上一章/下一话）。 */
    fun turn(delta: Int): Int? {
        if (pages.isEmpty()) return null
        val target = pageIndex + delta
        if (target !in pages.indices) return null
        pageIndex = target
        wantLastPage = false
        return target
    }

    /** 直接跳到指定页，越界自动收敛。 */
    fun jumpTo(index: Int) {
        if (pages.isEmpty()) {
            pageIndex = 0
            return
        }
        pageIndex = index.coerceIn(0, pages.lastIndex)
    }

    /**
     * 换到另一段内容。
     *
     * 已分页结果保留到新内容的分页到达再替换，换内容途中页码冻结，
     * 不会拿上一章的分页去算页码。
     *
     * @param intent 落点意图：连续阅读跨章/跨话的边界翻页传 [ReadingEntry.FirstPage] /
     *   [ReadingEntry.LastPage]，此时忽略 [restoredPage]，不看这段内容记着的页码；
     *   单章/单话打开传 [ReadingEntry.Restore]，按记着的页码进入。
     */
    fun followContent(
        contentId: String,
        restoredPage: Int?,
        intent: ReadingEntry = ReadingEntry.Restore,
    ) {
        this.contentId = contentId
        this.entryIntent = intent
        this.restoredPage = if (intent == ReadingEntry.Restore) restoredPage else null
        settled = false
        wantLastPage = intent == ReadingEntry.LastPage
    }
}
