package com.Yunmeng.love.feature.kakuyomu

import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationGenre
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationKind
import com.Yunmeng.love.core.kakuyomu.kakuyomuDaysUntilRelease


/** 展示方式：封面墙一屏看得见几部，紧凑列表能读完整书名与简介。 */
enum class KakuyomuPublicationView(val key: String) {
    Wall("wall"),
    Compact("compact"),
    ;

    companion object {
        fun of(key: String?): KakuyomuPublicationView =
            entries.firstOrNull { it.key == key?.trim()?.lowercase() } ?: Wall
    }
}

/** 发售状态筛选：预约中的书还没到手，和已发售的分开看。 */
enum class KakuyomuPublicationRelease(val key: String) {
    All("all"),
    Released("released"),
    Upcoming("upcoming"),
    ;

    companion object {
        fun of(key: String?): KakuyomuPublicationRelease =
            entries.firstOrNull { it.key == key?.trim()?.lowercase() } ?: All
    }
}

/**
 * 书籍化列表的状态。
 *
 * [items] 是站点按页给的原始顺序，界面上看到的顺序由 [visible] 重排：
 * 站点把预约书一股脑堆在开头、日期还从远到近，越早要出的反而翻得越靠下。
 */
data class KakuyomuPublicationsState(
    val genre: KakuyomuPublicationGenre = KakuyomuPublicationGenre.All,
    /** 从书籍详情的书系行进来时带着书系 id 与名字，非空时列表按书系筛、顶栏显示书系名。 */
    val labelId: String = "",
    val labelName: String = "",
    val kind: KakuyomuPublicationKind? = null,
    val keyword: String = "",
    val history: List<String> = emptyList(),
    val view: KakuyomuPublicationView = KakuyomuPublicationView.Wall,
    val release: KakuyomuPublicationRelease = KakuyomuPublicationRelease.All,
    val month: String = "",
    val items: List<KakuyomuPublication> = emptyList(),
    val totalCount: Int = 0,
    val page: Int = 0,
    val hasNextPage: Boolean = false,
    /** 已经确认到底：站点说没有下一页，或者翻了一页却没拿到任何新书。 */
    val reachedEnd: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val refreshing: Boolean = false,
    val error: String = "",
    val moreError: String = "",
) {
    /**
     * 还能不能继续翻。
     *
     * 站点给的 hasNextPage 不能单独作数：分类件数已经追平时它仍可能是 true，
     * 界面就会留一个点了没反应的「加载更多」，纯属误导。这里以已加载条数是否还小于
     * 分类总数为准，总数未知（0）时才退回站点口径。
     */
    val canLoadMore: Boolean
        get() = hasNextPage && !reachedEnd && items.isNotEmpty() && (totalCount <= 0 || items.size < totalCount)

    /**
     * 底部还要不要留一个「加载更多」按钮。
     *
     * 筛的是已经加载下来的这一批，翻页能不能带来新的筛选结果事先没法知道；
     * 上一版的按钮只看 [canLoadMore]，筛出条目已经显示完了、下面一片空白时按钮还杵在那，
     * 点了往往也不多出一行。所以筛态下干脆不给按钮，直接说清筛出几件，续页交给滚动自动触发。
     */
    val showLoadMoreButton: Boolean
        get() = canLoadMore && !filtered

    /** 有筛选条件时计数行要说清楚是「筛出几件」，不是分类总数。 */
    val filtered: Boolean
        get() = keyword.isNotBlank() || release != KakuyomuPublicationRelease.All || month.isNotEmpty()

    /** 筛完再重排的可见条目。 */
    val visible: List<KakuyomuPublication>
        get() {
            val kept = items.filter { matches(it) }
            if (kept.size < 2) return kept
            return kept.sortedWith(RELEASE_ORDER)
        }

    /** 月份只在已加载的条目里挑：站点没有按月查询，翻得越多可选月份越多。 */
    val months: List<String>
        get() = items.map { monthKeyOf(it) }.filter { it.isNotEmpty() }.distinct()

    fun matches(item: KakuyomuPublication): Boolean {
        when (release) {
            KakuyomuPublicationRelease.All -> Unit
            KakuyomuPublicationRelease.Released -> if (item.isUpcoming) return false
            KakuyomuPublicationRelease.Upcoming -> if (!item.isUpcoming) return false
        }
        if (month.isNotEmpty() && monthKeyOf(item) != month) return false
        val key = keyword.trim()
        if (key.isEmpty()) return true
        val lower = key.lowercase()
        val fields = listOf(item.title, item.authorsText, item.catchphrase, item.slug)
        if (fields.any { it.lowercase().contains(lower) }) return true
        // 书号带不带连字符是同一个号，两边都去掉非数字字符再比一次
        val digits = digitsOf(key)
        return digits.length >= 8 && digitsOf(item.slug).contains(digits)
    }

    /** 只看预约时把最近一本的倒计时说出来：预约段已按由近及远排，第一条就是最快的。 */
    val soonestUpcomingDays: Int?
        get() {
            if (release != KakuyomuPublicationRelease.Upcoming) return null
            val first = visible.firstOrNull { it.isUpcoming } ?: return null
            return kakuyomuDaysUntilRelease(first.releasedDate)
        }

    companion object {
        const val MONTH_UNKNOWN = "unknown"

        fun monthKeyOf(item: KakuyomuPublication): String {
            val date = item.releasedDate ?: return MONTH_UNKNOWN
            return "${date.year}-${date.monthValue}"
        }

        private fun digitsOf(value: String): String =
            value.filter { it.isDigit() || it == 'X' || it == 'x' }.lowercase()

        /** 预约中的整段在前（发售日由近及远），已发售段按发售日倒序，无发售日的沉到各自段末。 */
        private val RELEASE_ORDER = Comparator<KakuyomuPublication> { left, right ->
            val leftUpcoming = left.isUpcoming
            val rightUpcoming = right.isUpcoming
            if (leftUpcoming != rightUpcoming) {
                return@Comparator if (leftUpcoming) -1 else 1
            }
            val leftDate = left.releasedDate
            val rightDate = right.releasedDate
            if (leftDate == null || rightDate == null) {
                return@Comparator when {
                    leftDate != null -> -1
                    rightDate != null -> 1
                    else -> 0
                }
            }
            if (leftUpcoming) leftDate.compareTo(rightDate) else rightDate.compareTo(leftDate)
        }
    }
}
