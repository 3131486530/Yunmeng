package com.Yunmeng.love.feature.reader

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.Yunmeng.love.core.reader.ReaderPage

/**
 * 阅读页共用的翻页状态机。
 *
 * 章节编辑器阅读与轻小说阅读共用这一份规则，避免两边各写一套、行为还对不上：
 * - 分页结果带内容标识，只有与当前内容一致时才允许定位页码；换内容途中页码冻结，
 *   不会拿上一章的分页去算页码，也就不会出现「回翻却落到首页」。
 * - 回翻上一段内容时先登记「要停末页」，等新内容的分页一就绪直接落在末页，
 *   中间不经过首页。
 */
@Stable
class ReaderPagingController {

    var pages by mutableStateOf<List<ReaderPage>>(emptyList())
        private set

    var pageIndex by mutableIntStateOf(0)
        private set

    /** 当前分页结果对应的内容标识（章节 id 或话 id）。 */
    var pagesKey by mutableStateOf<Any?>(null)
        private set

    /** 下一次定位是否要落在末页。 */
    private var wantLastPage by mutableStateOf(false)

    /** 分页是否已经属于给定内容。 */
    fun isReady(key: Any?): Boolean = pagesKey != null && pagesKey == key

    /** 分页结果回传。 */
    fun onPaginated(key: Any?, result: List<ReaderPage>) {
        pages = result
        pagesKey = key
    }

    /** 登记：接下来的内容要停在末页。 */
    fun requestLastPage() {
        wantLastPage = true
    }

    /** 丢弃末页意图（用户自己翻页时调用）。 */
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
            return
        }
        pageIndex = if (wantLastPage) pages.lastIndex else targetPage.coerceIn(0, pages.lastIndex)
        wantLastPage = false
    }

    /** 章内翻页：成功返回 true，越界返回 false 交给调用方处理跨章。 */
    fun turn(delta: Int): Boolean {
        if (pages.isEmpty()) return false
        val target = pageIndex + delta
        if (target !in pages.indices) return false
        pageIndex = target
        wantLastPage = false
        return true
    }

    /** 直接跳到指定页，越界自动收敛。 */
    fun jumpTo(index: Int) {
        if (pages.isEmpty()) {
            pageIndex = 0
            return
        }
        pageIndex = index.coerceIn(0, pages.lastIndex)
    }
}