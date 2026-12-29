package com.Yunmeng.love.feature.kakuyomu

import com.Yunmeng.love.core.kakuyomu.KakuyomuContestCategory
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestOrder
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestWork
import com.Yunmeng.love.core.kakuyomu.kakuyomuContestCountText

/** 新着順按更新日分段：一天几百件涌进来，不分段看不出哪些是刚公开的。 */
data class KakuyomuContestWorkGroup(
    val label: String,
    val works: List<KakuyomuContestWork>,
)

/**
 * 参赛作品榜的状态。
 *
 * [works] 按站点给的顺序留着，名次跨页连续，翻页时不能重排也不能重编号；
 * 关键词只在本机已加载的条目里筛，站点没有给赛事榜的关键词参数。
 */
data class KakuyomuContestWorksState(
    val slug: String = "",
    val initialTitle: String = "",
    val order: KakuyomuContestOrder = KakuyomuContestOrder.Weekly,
    val category: Int = 0,
    val keyword: String = "",
    val works: List<KakuyomuContestWork> = emptyList(),
    val workCount: Int = 0,
    val categories: List<KakuyomuContestCategory> = emptyList(),
    val page: Int = 0,
    val hasNextPage: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String = "",
    val moreError: String = "",
) {
    val title: String get() = initialTitle

    val keywordActive: Boolean get() = keyword.isNotBlank()

    val visible: List<KakuyomuContestWork>
        get() {
            val key = keyword.trim()
            if (key.isEmpty()) return works
            val lower = key.lowercase()
            return works.filter { work ->
                listOf(work.title, work.catchphrase, work.authorName).any { it.lowercase().contains(lower) }
            }
        }

    /** 只有周间排名才有名次，其余榜单一律不分段。 */
    val ranked: Boolean get() = order == KakuyomuContestOrder.Weekly

    /** 新着順按更新日切段，段头写「今天」「昨天」或日期。 */
    val groups: List<KakuyomuContestWorkGroup>
        get() {
            val items = visible
            if (items.isEmpty() || ranked) return emptyList()
            val groups = mutableListOf<KakuyomuContestWorkGroup>()
            var label = ""
            var bucket = mutableListOf<KakuyomuContestWork>()
            items.forEach { work ->
                val section = work.updateSectionLabel
                if (section != label && bucket.isNotEmpty()) {
                    groups.add(KakuyomuContestWorkGroup(label, bucket))
                    bucket = mutableListOf()
                }
                label = section
                bucket.add(work)
            }
            if (bucket.isNotEmpty()) groups.add(KakuyomuContestWorkGroup(label, bucket))
            return groups
        }

    /** 已加载的名次区间：翻页到第几页都靠这两个数字说清楚，和站点名次口径一致。 */
    val firstRank: Int get() = works.firstOrNull { it.hasRank }?.rank ?: 0

    val lastRank: Int get() = works.lastOrNull { it.hasRank }?.rank ?: 0

    val workCountText: String get() = kakuyomuContestCountText(workCount)

    /** 部门名去掉末尾「部門」再比：站点筛选下拉里带、要项页标题里不一定带。 */
    val categoryName: String
        get() = categories.firstOrNull { it.number == category }?.name.orEmpty()

    val empty: Boolean get() = !loading && error.isEmpty() && visible.isEmpty()
}
