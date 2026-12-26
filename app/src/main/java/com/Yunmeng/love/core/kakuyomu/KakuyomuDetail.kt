package com.Yunmeng.love.core.kakuyomu

/** 作品详情与章节目录相关的数据模型，字段与站点 GraphQL 返回一一对应。 */

/** 一话（章节）。 */
data class KakuyomuEpisode(
    val id: String,
    val title: String,
    /** 站点给的发布时间，ISO8601 字符串，可能为空。 */
    val publishedAt: String? = null,
)

/** 目录里的一组：站点把多话按「章」分组，不分章时全站只有一组且标题为空。 */
data class KakuyomuChapterGroup(
    val title: String? = null,
    val episodes: List<KakuyomuEpisode> = emptyList(),
)

/**
 * 作品详情。
 *
 * [episodes] 是按站点目录顺序展平后的全部话，阅读顺序与下标一致；
 * [chapters] 保留分组，用来在目录里插入章节标题。
 */
data class KakuyomuWorkDetail(
    val id: String,
    val title: String,
    val catchphrase: String = "",
    val introduction: String = "",
    val authorName: String = "",
    val authorScreenName: String = "",
    val episodeCount: Int = 0,
    val characterCount: Int = 0,
    val updatedAt: String? = null,
    val tags: List<String> = emptyList(),
    val chapters: List<KakuyomuChapterGroup> = emptyList(),
    val episodes: List<KakuyomuEpisode> = emptyList(),
)

/** 一话正文：正文按段落用换行拼接，相邻话用于页内上下话切换。 */
data class KakuyomuEpisodeContent(
    val title: String,
    val text: String,
    val previous: KakuyomuEpisode? = null,
    val next: KakuyomuEpisode? = null,
    /** 该话在整本目录里的下标，取不到时为 -1，用来记阅读进度。 */
    val index: Int = -1,
)

/** 站点请求失败时抛出的异常，message 直接展示给用户。 */
class KakuyomuException(message: String) : Exception(message)

/** 作者对某条读者评论的回复。 */
data class KakuyomuCommentReply(
    val authorName: String,
    val authorScreenName: String,
    val dateText: String,
    val text: String,
)

/** 本话的一条读者应援评论，读者名字可点击跳到其主页。 */
data class KakuyomuEpisodeComment(
    val id: String,
    val authorName: String,
    val authorScreenName: String,
    val dateText: String,
    val text: String,
    val reply: KakuyomuCommentReply? = null,
)

/** ISO8601 时间串格式化成 yyyy/MM/dd，取不到日期时返回空串。 */
fun formatKakuyomuDate(value: String?): String {
    if (value.isNullOrBlank() || value.length < 10) return ""
    val head = value.substring(0, 10)
    if (head.length != 10 || head[4] != '-' || head[7] != '-') return ""
    return head.replace('-', '/')
}

