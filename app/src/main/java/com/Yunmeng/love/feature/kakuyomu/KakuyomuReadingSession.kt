package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.Yunmeng.love.core.reader.ReaderPage

/**
 * 一话的阅读位置状态机：已分页结果、当前页、待恢复页只有这一份真值。
 *
 * 与旧实现的区别是「结算只有一次、且只发生在分页结果到达那一刻」：
 * - 进入这一话时同步读盘拿到上次页码（[restoredPage]），早于任何分页；
 * - 分页一到就按上次页码结算一次，之后译文替换、字号变化、可用高度变化导致的重排
 *   只做越界收敛，不会把用户已经翻到的位置拉回旧值；
 * - 翻页只由用户动作驱动，翻成功后由调用方立即落盘。
 *
 * 这里没有末页占位、没有优先级、没有跨话标记，因此不存在「先按 0 定位再被覆盖」的路径。
 */
@Stable
class KakuyomuReadingSession(private val restoredPage: Int?) {

    var pages: List<ReaderPage> by mutableStateOf(emptyList())
        private set

    var pageIndex: Int by mutableIntStateOf(0)
        private set

    private var settled = false

    /** 分页结果到达。首次结算按读盘得到的页码，之后只收敛越界。 */
    fun onPages(result: List<ReaderPage>) {
        pages = result
        if (result.isEmpty()) {
            pageIndex = 0
            return
        }
        if (settled) {
            pageIndex = pageIndex.coerceIn(0, result.lastIndex)
            return
        }
        settled = true
        pageIndex = (restoredPage ?: 0).coerceIn(0, result.lastIndex)
    }

    /** 翻页成功返回新页码，越界返回 null（由调用方决定是否切上一话/下一话）。 */
    fun turn(delta: Int): Int? {
        if (pages.isEmpty()) return null
        val target = pageIndex + delta
        if (target < 0 || target > pages.lastIndex) return null
        pageIndex = target
        return target
    }

    /** 直接定位到某一页（分页结果变化后收敛用）。 */
    fun jumpTo(index: Int) {
        if (pages.isEmpty()) {
            pageIndex = 0
            return
        }
        pageIndex = index.coerceIn(0, pages.lastIndex)
    }
}
