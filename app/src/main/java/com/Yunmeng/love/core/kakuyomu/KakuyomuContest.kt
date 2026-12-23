package com.Yunmeng.love.core.kakuyomu

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/**
 * 赛事状态。
 *
 * 站点把「报名中」和「评选中」当两枚标签同时挂在卡片上，用颜色区分，没有哪个被藏起来；
 * 这里拆成可枚举的状态，界面自己决定怎么排，不照搬两个色块的堆叠。
 */
enum class KakuyomuContestStatus {
    Applying,
    Selecting,
    Announced,
}

/**
 * 小说赛事。
 *
 * [slug] 是站点地址最后一段，作品榜与要项页都靠它；[workCount] 是参赛作品件数，
 * 只有总览与作品榜头部给，结果公布那一栏的卡片没有这个数字，此时为 0。
 */
data class KakuyomuContest(
    val slug: String,
    val title: String,
    val catchphrase: String = "",
    val coverUrl: String = "",
    val workCount: Int = 0,
    val closedAt: String = "",
    val inApplicationPeriod: Boolean = false,
    val inSelectionPeriod: Boolean = false,
    val closed: Boolean = false,
) {
    val hasCatchphrase: Boolean get() = catchphrase.isNotEmpty()

    val hasWorkCount: Boolean get() = workCount > 0

    /** 件数带千分位：一万三千多件写成 13,171 才读得出来。 */
    val workCountText: String get() = kakuyomuContestCountText(workCount)

    val statuses: List<KakuyomuContestStatus>
        get() {
            if (closed) return listOf(KakuyomuContestStatus.Announced)
            val labels = buildList {
                if (inApplicationPeriod) add(KakuyomuContestStatus.Applying)
                if (inSelectionPeriod) add(KakuyomuContestStatus.Selecting)
            }
            // 站点没给期限字段的旧赛事按报名中算，没有标签的卡片会显得像坏掉了
            return labels.ifEmpty { listOf(KakuyomuContestStatus.Applying) }
        }

    val closedDate: LocalDate? get() = kakuyomuContestDateOf(closedAt)

    /** 结果公布栏按年分段，年份取站点给的公布日。 */
    val closedYear: String get() = closedDate?.year?.toString().orEmpty()

    /** 公布日文案：站点卡片只写「12月18日 結果発表」，年份交给分段头。 */
    val closedLabel: String
        get() = closedDate?.let { "${it.monthValue}月${it.dayOfMonth}日" }.orEmpty()
}

/** 一页赛事列表；结果公布那一栏一页 40 条，翻到底就没了。 */
data class KakuyomuContestFeed(
    val contests: List<KakuyomuContest> = emptyList(),
    val page: Int = 1,
    val hasNextPage: Boolean = false,
)

/** 募集部门：作品榜的部門筛选项，编号 0 表示不分部门的总合。 */
data class KakuyomuContestCategory(
    val number: Int,
    val name: String,
)

/** 作品榜排序：周间排名是站点算好的名次，新着順按最后更新排。 */
enum class KakuyomuContestOrder(val key: String) {
    Weekly("weekly"),
    Latest("latest"),
    ;

    companion object {
        fun of(key: String?): KakuyomuContestOrder =
            entries.firstOrNull { it.key == key?.trim()?.lowercase() } ?: Weekly
    }
}

/**
 * 参赛作品。
 *
 * [rank] 只有周间排名榜给，名次跨页连续（第二页接着 101 名排）；
 * 新着順与提名、受賞名单都没有名次，此时为 0。
 */
data class KakuyomuContestWork(
    val workId: String,
    val title: String,
    val catchphrase: String = "",
    val authorName: String = "",
    val authorScreenName: String = "",
    val reviewPoints: Int = 0,
    val genreLabel: String = "",
    val serialStatusLabel: String = "",
    val episodeCount: Int = 0,
    val rank: Int = 0,
    val updatedAt: String = "",
    val updatedLabel: String = "",
    val freshNote: String = "",
    /** 结果公布页的奖项说明：受賞作是奖项名，入围作品是部门名；作品榜页留空。 */
    val awardLabel: String = "",
) {
    val hasRank: Boolean get() = rank > 0

    val hasReviewPoints: Boolean get() = reviewPoints > 0

    val hasCatchphrase: Boolean get() = catchphrase.isNotEmpty()

    val hasAuthorPage: Boolean get() = authorScreenName.isNotEmpty()

    val hasFresh: Boolean get() = freshNote.isNotEmpty()

    val hasAward: Boolean get() = awardLabel.isNotEmpty()

    val reviewLabel: String
        get() = if (reviewPoints > 0) "★" + kakuyomuContestCountText(reviewPoints) else ""

    val episodeLabel: String get() = if (episodeCount > 0) "${episodeCount}话" else ""

    val authorLabel: String get() = if (authorName.isEmpty()) "" else "／$authorName"

    val titleLabel: String get() = title.ifEmpty { catchphrase }

    val updatedDate: LocalDate? get() = kakuyomuContestDateOf(updatedAt)

    /** 新着順按更新日分段：今天、昨天、再往前给日期。 */
    val updateSectionLabel: String
        get() {
            val date = updatedDate ?: return ""
            val today = LocalDate.now()
            return when (ChronoUnit.DAYS.between(date, today).toInt()) {
                0 -> "今天"
                1 -> "昨天"
                else -> "${date.monthValue}月${date.dayOfMonth}日"
            }
        }
}

/** 作品榜一页：站点一页 100 条，名次与总数都靠这一页的数据说话。 */
data class KakuyomuContestWorkFeed(
    val slug: String = "",
    val title: String = "",
    val workCount: Int = 0,
    val categories: List<KakuyomuContestCategory> = emptyList(),
    val works: List<KakuyomuContestWork> = emptyList(),
    val page: Int = 1,
    val hasNextPage: Boolean = false,
    val ranked: Boolean = true,
) {
    val workCountText: String get() = kakuyomuContestCountText(workCount)
}

/** 募集部门：要项页里部门名与部门说明是一对，点进去就是该部门的作品榜。 */
data class KakuyomuContestDepartment(
    val number: Int,
    val name: String,
    val description: String = "",
)

/** 要项页的一节：站点顺序照着搬，不另起结构。 */
data class KakuyomuContestSection(
    val title: String,
    val lines: List<String> = emptyList(),
)

/**
 * 赛事要项页。
 *
 * 作品榜只给名次，真正决定要不要参加的是这一页：报名件数、截止时间、奖金、报名资格、评选方法。
 */
data class KakuyomuContestDetail(
    val slug: String = "",
    val title: String = "",
    val headline: String = "",
    val coverUrl: String = "",
    val workCount: Int = 0,
    val inApplicationPeriod: Boolean = false,
    val inSelectionPeriod: Boolean = false,
    val closed: Boolean = false,
    val deadlineLabel: String = "",
    val deadlineAt: String = "",
    val intro: List<String> = emptyList(),
    val departments: List<KakuyomuContestDepartment> = emptyList(),
    val sections: List<KakuyomuContestSection> = emptyList(),
) {
    val hasHeadline: Boolean get() = headline.isNotEmpty()

    val hasWorkCount: Boolean get() = workCount > 0

    val workCountText: String get() = kakuyomuContestCountText(workCount)

    val hasDeadline: Boolean get() = deadlineLabel.isNotEmpty()

    val hasDepartments: Boolean get() = departments.isNotEmpty()

    val statuses: List<KakuyomuContestStatus>
        get() {
            if (closed) return listOf(KakuyomuContestStatus.Announced)
            val labels = buildList {
                if (inApplicationPeriod) add(KakuyomuContestStatus.Applying)
                if (inSelectionPeriod) add(KakuyomuContestStatus.Selecting)
            }
            return labels.ifEmpty { listOf(KakuyomuContestStatus.Applying) }
        }
}

/** 件数千分位：手写分组，不依赖系统 locale。 */
fun kakuyomuContestCountText(count: Int): String {
    if (count <= 0) return "0"
    val text = count.toString()
    val builder = StringBuilder(text.length + text.length / 3)
    text.forEachIndexed { index, char ->
        if (index > 0 && (text.length - index) % 3 == 0) builder.append(',')
        builder.append(char)
    }
    return builder.toString()
}

/** 站点时间串转日历日；解析不出来就当没有，界面不编日期。 */
fun kakuyomuContestDateOf(raw: String?): LocalDate? {
    val text = raw.orEmpty().trim()
    if (text.isEmpty()) return null
    return runCatching { Instant.parse(text).atZone(ZoneOffset.UTC).toLocalDate() }
        .recoverCatching { LocalDate.parse(text.take(10)) }
        .getOrNull()
}

/** 要项页截止时间：站点给的是带时区的时刻，按本地时区说给用户听。 */
fun kakuyomuContestDeadlineLabel(raw: String?): String {
    val text = raw.orEmpty().trim()
    if (text.isEmpty()) return ""
    val dateTime = runCatching { Instant.parse(text).atZone(ZoneId.systemDefault()) }.getOrNull()
        ?: return ""
    return "${dateTime.year}年${dateTime.monthValue}月${dateTime.dayOfMonth}日 " +
        "${"%02d".format(dateTime.hour)}:${"%02d".format(dateTime.minute)}"
}