package com.Yunmeng.love.core.kakuyomu

/** 作者主页上的一部作品，字段取自站点同页 Apollo 缓存。 */
data class KakuyomuAuthorWork(
    val id: String,
    val title: String,
    val catchphrase: String = "",
    val serialStatusLabel: String = "",
    val episodeCount: Int = 0,
    val characterCount: Int = 0,
    val updatedAt: String? = null,
)

/**
 * 作者主页。
 *
 * [works] 按站点给的「最后更新倒序」排列，与站点作者页一致；
 * [totalWorks] 是站点统计的公开作品总数，可能大于 [works] 长度（站点一页只返回最近更新的若干部）。
 */
data class KakuyomuAuthor(
    val screenName: String,
    val displayName: String,
    val profile: String = "",
    val totalWorks: Int = 0,
    val works: List<KakuyomuAuthorWork> = emptyList(),
)