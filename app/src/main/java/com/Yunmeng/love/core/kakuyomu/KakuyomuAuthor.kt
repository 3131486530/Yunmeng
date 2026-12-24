package com.Yunmeng.love.core.kakuyomu

/** 作者作品页上的一部作品，字段取自站点同页 Apollo 缓存。 */
data class KakuyomuAuthorWork(
    val id: String,
    val title: String,
    val catchphrase: String = "",
    val serialStatusLabel: String = "",
    val episodeCount: Int = 0,
    val characterCount: Int = 0,
    val updatedAt: String? = null,
    /** 已书籍化时是站点书籍 slug，未书籍化为空串。 */
    val publicationSlug: String = "",
) {
    val hasPublication: Boolean get() = publicationSlug.isNotBlank()
}

/** 作者的公开作品列表，page 与 hasNextPage 用于站点翻页。 */
data class KakuyomuAuthor(
    val screenName: String,
    val displayName: String,
    val profile: String = "",
    val totalWorks: Int = 0,
    val works: List<KakuyomuAuthorWork> = emptyList(),
    val page: Int = 1,
    val hasNextPage: Boolean = false,
)

/** 站点作者作品页每页固定 50 部。 */
const val KAKUYOMU_AUTHOR_PAGE_SIZE: Int = 50

/** 把下一页接到当前列表后面，按作品 id 去重，页码与是否还有下一页取更靠后的一次。 */
fun KakuyomuAuthor.merge(next: KakuyomuAuthor): KakuyomuAuthor {
    val seen = mutableSetOf<String>()
    val merged = buildList {
        for (work in works + next.works) {
            if (seen.add(work.id)) add(work)
        }
    }
    return copy(
        screenName = next.screenName.ifBlank { screenName },
        displayName = next.displayName.ifBlank { displayName },
        profile = next.profile.ifBlank { profile },
        totalWorks = maxOf(totalWorks, next.totalWorks),
        works = merged,
        page = maxOf(page, next.page),
        hasNextPage = next.hasNextPage,
    )
}

