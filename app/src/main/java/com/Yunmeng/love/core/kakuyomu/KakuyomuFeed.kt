package com.Yunmeng.love.core.kakuyomu

/**
 * 排行榜周期，对应站点 /rankings/{题材}/{周期} 的路径段。
 *
 * 站点导航上一共五个入口，顺序照站点抄下来，界面文案用中文。
 */
enum class KakuyomuRankingPeriod(val value: String, val label: String) {
    Daily("daily", "日榜"),
    Weekly("weekly", "周榜"),
    Monthly("monthly", "月榜"),
    Yearly("yearly", "年榜"),
    Entire("entire", "累计"),
}

/**
 * 排行榜题材，对应路径段。
 *
 * 站点把题材放在路径里而不是查询参数，取值与排列都照站点排行榜导航抄下来，
 * 一共十三个入口。
 */
enum class KakuyomuRankingGenre(val value: String, val label: String) {
    All("all", "全部"),
    Fantasy("fantasy", "异世界幻想"),
    Action("action", "现代幻想"),
    Sf("sf", "科幻"),
    LoveStory("love_story", "恋爱"),
    Romance("romance", "恋爱喜剧"),
    Drama("drama", "现代剧情"),
    Horror("horror", "恐怖"),
    Mystery("mystery", "悬疑"),
    Nonfiction("nonfiction", "随笔·纪实"),
    History("history", "历史·时代·传奇"),
    Criticism("criticism", "创作论·评论"),
    Others("others", "诗·童话·其他"),
}

/**
 * 作品篇幅，对应 work_variation 查询参数。
 *
 * 站点导航上是长篇 / 短篇 / 全部三项，全部对应 work_variation=all。
 */
enum class KakuyomuRankingLength(val value: String, val label: String) {
    Long("long", "长篇"),
    Short("short", "短篇"),
    All("all", "全部"),
}

/**
 * 搜索结果排序，对应搜索页的 order 查询参数。
 *
 * [Relevance] 是站点的默认排序，不加 order 参数。
 */
enum class KakuyomuSearchOrder(val value: String, val label: String) {
    Relevance("", "相关度"),
    Newest("new", "最新"),
    Popular("popular", "人气"),
}

/**
 * 一页作品列表。
 *
 * [hasNextPage] 由站点这一页是否满页推断：榜单满 100 条、搜索满 20 条即认为还有下一页。
 */
data class KakuyomuFeedPage(
    val works: List<KakuyomuWork>,
    val page: Int,
    val hasNextPage: Boolean,
)

/** 作品里的题材取值转中文；认不出来返回空串，界面上就不显示这一项。 */
fun kakuyomuGenreLabelOf(value: String): String =
    KakuyomuRankingGenre.entries.firstOrNull { it.value == value.trim() }?.label.orEmpty()