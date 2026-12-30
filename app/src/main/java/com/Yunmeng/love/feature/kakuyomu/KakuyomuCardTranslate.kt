package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestWork
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEvent
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEventDetail
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEventWork
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.translate.TranslateSettings

/**
 * 卡片区（收藏、征集、出版物）的自动翻译：键带前缀，避免和作品、话的缓存撞在一起。
 *
 * 赛事与作品榜用 slug / workId 拼键，出版物用自己的 id。
 */
private const val CONTEST_KEY_PREFIX = "contest:"
private const val CONTEST_WORK_KEY_PREFIX = "contestwork:"
private const val PUBLICATION_KEY_PREFIX = "publication:"
private const val FAVORITE_KEY_PREFIX = "favorite:"

/** 赛事卡片标题的缓存键。 */
internal fun contestTitleKey(slug: String): String = CONTEST_KEY_PREFIX + "title:" + slug

/** 赛事卡片宣传语的缓存键。 */
internal fun contestCatchphraseKey(slug: String): String = CONTEST_KEY_PREFIX + "catch:" + slug

/** 参赛作品标题的缓存键。 */
internal fun contestWorkTitleKey(workId: String): String = CONTEST_WORK_KEY_PREFIX + "title:" + workId

/** 参赛作品奖项文案的缓存键。 */
internal fun contestWorkAwardKey(workId: String): String = CONTEST_WORK_KEY_PREFIX + "award:" + workId

/** 参赛作品宣传语的缓存键。 */
internal fun contestWorkCatchphraseKey(workId: String): String = CONTEST_WORK_KEY_PREFIX + "catch:" + workId

/** 出版物卡片标题的缓存键。 */
internal fun publicationTitleKey(id: String): String = PUBLICATION_KEY_PREFIX + "title:" + id

/** 收藏行标题的缓存键。 */
internal fun favoriteTitleKey(workId: String): String = FAVORITE_KEY_PREFIX + "title:" + workId

/** 卡片上一条短文本：缓存里有就用译文，没有就是站点原文。 */
@Composable
internal fun rememberCardText(key: String, source: String): String {
    if (source.isBlank()) return source
    val revision = AutoTranslate.revision.intValue
    return remember(key, source, revision) { AutoTranslate.shortText(key, source) }
}

/**
 * 一屏卡片的短文本合成一次请求：进来先把库里翻好的读回内存，再补齐还没翻过的。
 *
 * 一次页面只花一次请求额度；和正文翻译共用同一个每分钟限额，超了由 TranslateClient 排队等待。
 * 译文落地后 revision 自增，卡片自己换字，这里不需要再持有结果。
 */
@Composable
internal fun CardTextTranslator(items: List<Pair<String, String>>) {
    if (items.isEmpty()) return
    val application = LocalContext.current.applicationContext as YunmengApplication
    val settings by application.container.translatePreferences.settings
        .collectAsStateWithLifecycle(initialValue = TranslateSettings())
    val signature = remember(items) {
        items.joinToString(separator = "\u0001") { (key, source) -> "$key=$source" }
    }
    LaunchedEffect(signature, settings.configured) {
        if (!settings.configured) return@LaunchedEffect
        AutoTranslate.preloadShortTexts(items.map { it.first })
        AutoTranslate.translateShortTexts(
            client = application.container.translateClient,
            settings = settings,
            items = items,
        )
    }
}

/** 赛事总览页的卡片文本：进行中的一栏加结果公布的各年份分组，最多取一屏。 */
internal fun contestCardTexts(state: KakuyomuContestsState): List<Pair<String, String>> = buildList {
    val contests = state.visibleOpen + state.closedGroups.flatMap { it.contests }
    contests.forEach { contest ->
        add(contestTitleKey(contest.slug) to contest.title.trim())
        if (contest.hasCatchphrase) add(contestCatchphraseKey(contest.slug) to contest.catchphrase.trim())
    }
}

/** 参赛作品榜的卡片文本：作品名、奖项与宣传语。 */
internal fun contestWorkCardTexts(works: List<KakuyomuContestWork>): List<Pair<String, String>> = buildList {
    works.forEach { work ->
        add(contestWorkTitleKey(work.workId) to work.titleLabel.trim())
        if (work.hasAward) add(contestWorkAwardKey(work.workId) to work.awardLabel.trim())
        if (work.hasCatchphrase) add(contestWorkCatchphraseKey(work.workId) to work.catchphrase.trim())
    }
}

/** 出版物卡片的文本：书名的日文原名，副标题里的状态标签沿用站点原文。 */
internal fun publicationCardTexts(publications: List<KakuyomuPublication>): List<Pair<String, String>> =
    publications.map { publication -> publicationTitleKey(publication.id) to publication.title.trim() }

/** 自主企划卡片的文本键：标题、简介、受付截止原文各自独立，都按企划 id 拼。 */
private const val USER_EVENT_KEY_PREFIX = "userevent:"

/** 企划卡片标题的缓存键。 */
internal fun userEventTitleKey(id: String): String = USER_EVENT_KEY_PREFIX + "title:" + id

/** 企划卡片简介（站点说明压成一行）的缓存键。 */
internal fun userEventBriefKey(id: String): String = USER_EVENT_KEY_PREFIX + "brief:" + id

/** 企划卡片受付截止文案的缓存键。 */
internal fun userEventDeadlineKey(id: String): String = USER_EVENT_KEY_PREFIX + "deadline:" + id

/** 企划里参加作品标题的缓存键。 */
internal fun userEventWorkTitleKey(workId: String): String = USER_EVENT_KEY_PREFIX + "work:" + workId

/** 企划里参加作品简介的缓存键。 */
internal fun userEventWorkIntroKey(workId: String): String = USER_EVENT_KEY_PREFIX + "workintro:" + workId

/** 企划详情页整段正文的缓存键，段名区分说明、参加方法与注意事项。 */
internal fun userEventBodyKey(id: String, section: String): String =
    USER_EVENT_KEY_PREFIX + "body:" + id + ":" + section

/** 企划列表页的卡片文本：标题、简介与受付截止，一屏一次请求。 */
internal fun userEventCardTexts(state: KakuyomuUserEventsState): List<Pair<String, String>> = buildList {
    val events = state.visibleOpened + state.visibleClosed
    events.forEach { event ->
        add(userEventTitleKey(event.id) to event.title.trim())
        if (event.hasDescription) add(userEventBriefKey(event.id) to event.briefDescription)
        if (event.hasDeadline) add(userEventDeadlineKey(event.id) to event.deadlineNote.trim())
    }
}

/** 企划详情页的卡片短文本：头部标题加参加作品的标题与简介。 */
internal fun userEventDetailCardTexts(
    event: KakuyomuUserEvent?,
    works: List<KakuyomuUserEventWork>,
): List<Pair<String, String>> = buildList {
    if (event != null && event.title.isNotBlank()) {
        add(userEventTitleKey(event.id) to event.title.trim())
    }
    works.forEach { work ->
        add(userEventWorkTitleKey(work.workId) to work.title.trim())
        if (work.hasIntroduction) add(userEventWorkIntroKey(work.workId) to work.briefIntroduction)
    }
}

/**
 * 企划详情页的整段正文：说明、参加方法与各条注意事项。
 *
 * 这些是活动里的长文本，和卡片短文本分开走，一次请求翻完一屏。
 */
internal fun userEventBodyTexts(detail: KakuyomuUserEventDetail?): List<Pair<String, String>> = buildList {
    val value = detail ?: return@buildList
    if (value.hasDescription) add(userEventBodyKey(value.id, "desc") to value.description.trim())
    if (value.hasHowToApply) add(userEventBodyKey(value.id, "how") to value.howToApply.trim())
    value.notices.forEachIndexed { index, notice ->
        if (notice.isNotBlank()) add(userEventBodyKey(value.id, "notice$index") to notice.trim())
    }
}

/** 整段正文的译名：列表类调用点用 revision 触发重算，不依赖 Composable 作用域。 */
internal fun userEventBodyText(id: String, section: String, source: String): String =
    AutoTranslate.bodyText(userEventBodyKey(id, section), source)

/** 一屏整段正文合成一次请求：进来先把库里翻好的读回内存，再补齐还没翻过的。 */
@Composable
internal fun BodyTextTranslator(items: List<Pair<String, String>>) {
    if (items.isEmpty()) return
    val application = LocalContext.current.applicationContext as YunmengApplication
    val settings by application.container.translatePreferences.settings
        .collectAsStateWithLifecycle(initialValue = TranslateSettings())
    val signature = remember(items) {
        items.joinToString(separator = "\u0001") { (key, source) -> "$key=${source.length}=$source" }
    }
    LaunchedEffect(signature, settings.configured) {
        if (!settings.configured) return@LaunchedEffect
        AutoTranslate.preloadLongTexts(items.map { it.first })
        AutoTranslate.translateLongTexts(
            client = application.container.translateClient,
            settings = settings,
            items = items,
        )
    }
}

