package com.Yunmeng.love.core.kakuyomu

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/**
 * 书籍化作品的介质。
 *
 * 站点以后加了新类型也落到 Other，解析不因此失败，界面照旧能列出这本书。
 */
enum class KakuyomuPublicationKind(val value: String, val label: String) {
    Novel("NOVEL", "小说"),
    Comic("COMIC", "漫画"),
    Movie("MOVIE", "影像"),
    Other("OTHER", "书籍"),
    ;

    companion object {
        fun of(value: String?): KakuyomuPublicationKind {
            val text = value.orEmpty().trim().uppercase()
            if (text.isEmpty()) return Other
            return entries.firstOrNull { it.value == text } ?: Other
        }
    }
}

/** 书籍化作品的作者，role 是站点给的职责（著、画、原作等）。 */
data class KakuyomuPublicationAuthor(
    val name: String,
    val role: String = "",
    val url: String = "",
) {
    /** 主页地址里的账号名（/users/{screenName}）；不是站点用户时为空。 */
    val screenName: String
        get() {
            val index = url.indexOf("/users/")
            if (index < 0) return ""
            val rest = url.substring(index + "/users/".length)
            return rest.substringBefore('/').substringBefore('?').substringBefore('#').trim()
        }
}

/** 站点的发售日是 UTC 零点，直接取 UTC 那天；换算本地时区会往前提一天。 */
fun kakuyomuReleaseDateOf(releasedAt: String?): LocalDate? {
    val text = releasedAt.orEmpty().trim()
    if (text.isEmpty()) return null
    return runCatching { Instant.parse(text).atZone(ZoneOffset.UTC).toLocalDate() }
        .recoverCatching { LocalDate.parse(text.take(10)) }
        .getOrNull()
}

fun kakuyomuFormatReleaseDate(date: LocalDate?): String =
    date?.let { "${it.year}年${it.monthValue}月${it.dayOfMonth}日" }.orEmpty()

/** 发售日与今天的天数差：预约中为正，当天 0，已发售为负。 */
fun kakuyomuDaysUntilRelease(date: LocalDate?): Int? =
    date?.let { ChronoUnit.DAYS.between(LocalDate.now(), it).toInt() }

fun kakuyomuIsUpcomingRelease(date: LocalDate?): Boolean =
    date != null && date.isAfter(LocalDate.now())

/** 发售状态文案：预约中的书要标出来，已发售的直接给日期。 */
fun kakuyomuReleaseStateLabelOf(date: LocalDate?): String {
    if (date == null) return ""
    return kakuyomuFormatReleaseDate(date) + if (kakuyomuIsUpcomingRelease(date)) "预定发售" else "发售"
}

fun kakuyomuPublisherLabelOf(code: String): String {
    val key = code.trim().lowercase()
    if (key.isEmpty()) return ""
    return if (key == "kadokawa") "KADOKAWA" else key.uppercase()
}

/** 作品页顶部横排的书籍化作品，只带列表需要的字段。 */
data class KakuyomuPublication(
    val id: String,
    val slug: String,
    val kind: KakuyomuPublicationKind,
    val title: String,
    val catchphrase: String = "",
    val coverUrl: String = "",
    val authors: List<KakuyomuPublicationAuthor> = emptyList(),
    val releasedAt: String = "",
) {
    val releasedDate: LocalDate?
        get() = kakuyomuReleaseDateOf(releasedAt)

    val releasedDateLabel: String
        get() = kakuyomuFormatReleaseDate(releasedDate)

    val isUpcoming: Boolean
        get() = kakuyomuIsUpcomingRelease(releasedDate)

    val releaseStateLabel: String
        get() = kakuyomuReleaseStateLabelOf(releasedDate)

    /** 作者一行：有人有职责时带括号，站点没给职责就只写名字。 */
    val authorsText: String
        get() = authors.joinToString(" / ") { author ->
            if (author.role.isBlank()) author.name else "${author.name}（${author.role}）"
        }
}

/** 书籍化详情页。原作信息与相关书籍都是站点一次返回的，不做二次请求。 */
data class KakuyomuPublicationDetail(
    val id: String,
    val slug: String,
    val kind: KakuyomuPublicationKind,
    val title: String,
    val catchphrase: String = "",
    val introduction: String = "",
    val coverUrl: String = "",
    val coverBackgroundColor: String = "",
    val authors: List<KakuyomuPublicationAuthor> = emptyList(),
    val sourceWorkId: String = "",
    val sourceWorkTitle: String = "",
    val sourceWorkAuthorName: String = "",
    val sourceWorkEpisodeCount: Int = 0,
    val publisher: String = "",
    val releasedAt: String = "",
    val labelName: String = "",
    /** 书系（レーベル）的站点分类 id，出版信息里的书系行据此跳到同书系的书籍列表。 */
    val labelId: String = "",
    /** 站点给的题材枚举（ACTION、ROMANCE 之类）；出版信息卡上那行「ジャンル」就是它。 */
    val genreName: String = "",
    val bookFormat: String = "",
    val isbn: String = "",
    val priceTag: String = "",
    val relatedPublications: List<KakuyomuPublication> = emptyList(),
) {
    val releasedDate: LocalDate?
        get() = kakuyomuReleaseDateOf(releasedAt)

    val publisherLabel: String
        get() = kakuyomuPublisherLabelOf(publisher)

    val releasedDateLabel: String
        get() = kakuyomuFormatReleaseDate(releasedDate)

    val isUpcoming: Boolean
        get() = kakuyomuIsUpcomingRelease(releasedDate)

    val releaseStateLabel: String
        get() = kakuyomuReleaseStateLabelOf(releasedDate)

    /** 出版信息里那行题材，认不出的取值回落到「全部题材」，界面据此不显示点击。 */
    val genre: KakuyomuPublicationGenre
        get() = KakuyomuPublicationGenre.ofGraphql(genreName)

    /** 出版信息卡只在有内容时出现，缺字段的书不显示空行。 */
    val hasProductInfo: Boolean
        get() = releasedAt.isNotBlank() || publisher.isNotBlank() || labelName.isNotBlank() ||
            genreName.isNotBlank() || bookFormat.isNotBlank() || isbn.isNotBlank() ||
            priceTag.isNotBlank()

    /** 原作卡按作品 ID 判断，站点没关联原作时整块不出。 */
    val hasSourceWork: Boolean
        get() = sourceWorkId.isNotBlank()

    val hasRelated: Boolean
        get() = relatedPublications.isNotEmpty()

    val authorsText: String
        get() = authors.joinToString(" / ") { author ->
            if (author.role.isBlank()) author.name else "${author.name}（${author.role}）"
        }
}

/** 书籍化列表的题材：value 是站点分类页路径段，graphqlValue 是 Work_Genre 取值，全部题材不传。 */
enum class KakuyomuPublicationGenre(
    val value: String,
    val graphqlValue: String?,
    val label: String,
) {
    All("all", null, "全部题材"),
    Fantasy("fantasy", "FANTASY", "异世界幻想"),
    Action("action", "ACTION", "现代幻想"),
    Sf("sf", "SF", "科幻"),
    LoveStory("love_story", "LOVE_STORY", "恋爱"),
    Romance("romance", "ROMANCE", "恋爱喜剧"),
    Drama("drama", "DRAMA", "现代剧情"),
    Horror("horror", "HORROR", "恐怖"),
    Mystery("mystery", "MYSTERY", "悬疑"),
    Nonfiction("nonfiction", "NONFICTION", "随笔·纪实"),
    History("history", "HISTORY", "历史·时代·传奇"),
    Criticism("criticism", "CRITICISM", "创作论·评论"),
    Others("others", "OTHERS", "诗·童话·其他"),
    Maho("maho", "MAHO", "魔法i乐园"),
    FanFiction("fan_fiction", "FAN_FICTION", "二次创作"),
    ;

    companion object {
        /** 认不出来的取值回落到全部题材，站点以后加分类也不会让页面起不来。 */
        fun of(value: String?): KakuyomuPublicationGenre {
            val text = value.orEmpty().trim().lowercase()
            if (text.isEmpty()) return All
            return entries.firstOrNull { it.value == text } ?: All
        }

        /** 书籍化详情里的 genreName 是 GraphQL 枚举（ACTION、ROMANCE），按这个取值找。 */
        fun ofGraphql(value: String?): KakuyomuPublicationGenre {
            val text = value.orEmpty().trim().uppercase()
            if (text.isEmpty()) return All
            return entries.firstOrNull { it.graphqlValue == text } ?: All
        }
    }
}

/**
 * 书籍化列表一页的结果。
 *
 * [totalCount] 是站点给该题材（含介质）的真实件数，不是本页条数；
 * 本地只加载了几十件，不能拿 `publications.size` 当分类总数。
 */
data class KakuyomuPublicationFeed(
    val publications: List<KakuyomuPublication>,
    val page: Int,
    val totalCount: Int,
    val hasNextPage: Boolean,
)
