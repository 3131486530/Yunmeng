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
