package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuAuthor
import com.Yunmeng.love.core.kakuyomu.KakuyomuContest
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestDetail
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestWork
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeComment
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationDetail
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEvent
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEventDetail
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEventWork
import com.Yunmeng.love.core.kakuyomu.KakuyomuWork
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.translate.TranslateQuotaMonitor
import com.Yunmeng.love.core.translate.TranslateSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode

/**
 * 卡片区（收藏、征集、出版物）的自动翻译：键带前缀，避免和作品、话的缓存撞在一起。
 *
 * 赛事与作品榜用 slug / workId 拼键，出版物用自己的 id。
 */
private const val CONTEST_KEY_PREFIX = "contest:"
private const val CONTEST_WORK_KEY_PREFIX = "contestwork:"
private const val PUBLICATION_KEY_PREFIX = "publication:"
private const val FAVORITE_KEY_PREFIX = "favorite:"

/** 滚动中每挪一屏都会换一批待翻内容，停稳这么久再发，免得中途的请求白占额度。 */
private const val PREFETCH_SETTLE_MILLIS = 300L

/** 屏上短文本的防抖：比预取短，滑一下就停也不会等太久。 */
private const val SHORT_SETTLE_MILLIS = 120L

/** 正文比短文本晚这么多提交：让标题、作者名先进汇合队列，合批时首屏块就能先发出去。 */
private const val BODY_SETTLE_MILLIS = 200L

/** 年份筛选后一次补翻这一年多少场赛事：整组翻完，往下滑不用再等下一批。 */
private const val CLOSED_YEAR_PREFETCH = 24

/** 赛事总览按可见项取文本时，可见卡片前后各多取几场，手指刚滑出去的那几张也跟着翻。 */
private const val CONTEST_VISIBLE_EDGE = 4

/** 赛事卡片标题的缓存键。 */
internal fun contestTitleKey(slug: String): String = CONTEST_KEY_PREFIX + "title:" + slug

/** 赛事卡片宣传语的缓存键。 */
internal fun contestCatchphraseKey(slug: String): String = CONTEST_KEY_PREFIX + "catch:" + slug

/** 参赛作品标题的缓存键。 */
internal fun contestWorkTitleKey(workId: String): String = CONTEST_WORK_KEY_PREFIX + "title:" + workId

/** 参赛作品奖项文案的缓存键。 */
internal fun contestWorkAwardKey(workId: String): String = CONTEST_WORK_KEY_PREFIX + "award:" + workId

/** 参赛作品宣传语的缓存键：和作品页头部宣传语同一个键。
 *  参赛作品卡与作品详情页写的是同一句站点文本，分开建键就会各翻一遍、各给一种译法。 */
internal fun contestWorkCatchphraseKey(workId: String): String = workCatchphraseTextKey(workId)

/**
 * 赛事要项页标题的缓存键：和赛事总览卡片同一个键。
 *
 * 两个页面写的是同一句赛事名，以前分开建键，总览页翻过一遍，点进要项页标题还是日文，
 * 页面自己又翻一遍，出来第二种译法。统一成一个键，总览页翻好就直接沿用。
 */
internal fun contestDetailTitleKey(slug: String): String = contestTitleKey(slug)

/** 赛事要项页截止文案的缓存键。 */
internal fun contestDetailDeadlineKey(slug: String): String = CONTEST_KEY_PREFIX + "detail:deadline:" + slug

/** 赛事要项页宣传语的缓存键。 */
internal fun contestDetailHeadlineKey(slug: String): String = CONTEST_KEY_PREFIX + "detail:headline:" + slug

/** 赛事要项页导语逐行的缓存键，按站点顺序取序号。 */
internal fun contestDetailIntroKey(slug: String, index: Int): String =
    CONTEST_KEY_PREFIX + "detail:intro:" + slug + ":" + index

/** 募集部门名称的缓存键，部门号在赛事内唯一。 */
internal fun contestDepartmentNameKey(slug: String, number: Int): String =
    CONTEST_KEY_PREFIX + "detail:dept:" + slug + ":" + number + ":name"

/** 募集部门说明的缓存键。 */
internal fun contestDepartmentDescKey(slug: String, number: Int): String =
    CONTEST_KEY_PREFIX + "detail:dept:" + slug + ":" + number + ":desc"

/** 出版物卡片标题的缓存键。 */
internal fun publicationTitleKey(slug: String): String = PUBLICATION_KEY_PREFIX + "title:" + slug

/** 书籍化全部作品列表作者行的缓存键：多作者拼成一行，按作品 id 建键。 */
internal fun publicationAuthorsTextKey(slug: String): String = PUBLICATION_KEY_PREFIX + "authors:" + slug

/** 榜单与搜索结果卡片标题的缓存键：与作品页头部译文分开存，
 *  免得只翻标题时把作品页的宣传语、简介一起盖成空。 */
internal fun workListTitleKey(workId: String): String = "workcard:title:" + workId

/** 作品目录里卷名/章分组标题的缓存键。 */
internal fun chapterTitleKey(workId: String, title: String): String =
    "chapter:" + workId + ":" + title.trim()

/** 目录里每一话标题的缓存键，按话 id 建，标题改了也不会串键。 */
internal fun episodeRowTitleKey(workId: String, episodeId: String): String =
    "chapter:ep:" + workId + ":" + episodeId

/** 人名译名的通用键：scope 区分作者/读者等场景，seed 用稳定标识避免同名串键。 */
internal fun personNameKey(scope: String, seed: String): String =
    "person:" + scope + ":" + seed.trim()

/** 作品页头部作者名的缓存键。 */
internal fun workAuthorNameKey(workId: String): String = personNameKey("workauthor", workId)

/** 作者主页显示名的缓存键。 */
internal fun authorDisplayNameKey(screenName: String): String = personNameKey("author", screenName)

/** 评论区读者名的缓存键。 */
internal fun commentAuthorNameKey(seed: String): String = personNameKey("comment", seed)

/** 出版物发售状态的缓存键。 */
internal fun publicationStateKey(slug: String): String = PUBLICATION_KEY_PREFIX + "state:" + slug

/** 出版物宣传语（详情页副标题）的缓存键。 */
internal fun publicationCatchphraseKey(slug: String): String =
    PUBLICATION_KEY_PREFIX + "catch:" + slug

/** 出版物作者署名前角色词的缓存键，按站点顺序取序号。 */
internal fun publicationAuthorRoleKey(slug: String, index: Int): String =
    PUBLICATION_KEY_PREFIX + "role:" + slug + ":" + index

/** 出版物作者与插画师姓名的缓存键，按站点顺序取序号。 */
internal fun publicationAuthorNameKey(slug: String, index: Int): String =
    PUBLICATION_KEY_PREFIX + "authorname:" + slug + ":" + index

/** 出版物简介整段正文的缓存键。 */
internal fun publicationIntroKey(slug: String): String = PUBLICATION_KEY_PREFIX + "intro:" + slug

/** 出版物所依据的原作（书籍化之前的小说）标题的缓存键。 */
internal fun publicationSourceWorkKey(slug: String): String =
    PUBLICATION_KEY_PREFIX + "source:" + slug

/** 原作卡上的原作者名：键按书籍 id 记一份，作品页作者名有译文时优先复用。 */
internal fun publicationSourceWorkAuthorKey(slug: String): String =
    PUBLICATION_KEY_PREFIX + "sourceauthor:" + slug

/** 作品页头部宣传语：和标题一样与榜单共用一套键空间，翻一次两处一起换字。 */
internal fun workCatchphraseTextKey(workId: String): String = "workcard:catch:" + workId

/** 作品简介走整段正文通道，和标题、宣传语分开排队。 */
internal fun workIntroBodyKey(workId: String): String = "workhead:intro:" + workId

/** 出版物出版社名的缓存键。 */
internal fun publicationPublisherKey(slug: String): String =
    PUBLICATION_KEY_PREFIX + "publisher:" + slug

/** 出版物文库/标签名的缓存键。 */
internal fun publicationLabelNameKey(slug: String): String =
    PUBLICATION_KEY_PREFIX + "labelname:" + slug

/** 出版物装帧形式（单行本、文库本一类）的缓存键。 */
internal fun publicationFormatKey(slug: String): String =
    PUBLICATION_KEY_PREFIX + "format:" + slug

/** 出版物题材（出版信息里那行「ジャンル」）的缓存键。 */
internal fun publicationGenreKey(slug: String): String =
    PUBLICATION_KEY_PREFIX + "genre:" + slug

/** 作者主页简介整段正文的缓存键。 */
internal fun authorProfileKey(screenName: String): String = "author:profile:" + screenName

/** 作者主页作品标题的缓存键：并入榜单作品标题键，同一个书名全站只保留一份译名。 */
internal fun authorWorkTitleKey(workId: String): String = workListTitleKey(workId)

/** 作者主页作品宣传语的缓存键：同样并入作品页宣传语键，同一句原文全站只翻一次。 */
internal fun authorWorkCatchphraseKey(workId: String): String = workCatchphraseTextKey(workId)

/** 通用整段正文读取：缓存里有译文就用译文，否则用站点原文。 */
internal fun bodyTextOf(key: String, source: String): String = AutoTranslate.bodyText(key, source)

/** 收藏行标题的缓存键。 */
internal fun favoriteTitleKey(workId: String): String = FAVORITE_KEY_PREFIX + "title:" + workId

/**
 * 征集卡片上的企划内容。
 *
 * 卡片这段和详情页那段是同一份站点说明，所以只认一份译文：两边都读整段正文通道的同一个键。
 * 以前卡片走短文本通道、详情走正文通道，同一段说明被翻了两遍，点进去会当场换一份新的译法，
 * 返回列表也跟着变——现在只翻一次，进出前后都是这一份。
 */
@Composable
internal fun rememberUserEventBrief(event: KakuyomuUserEvent): String {
    val brief = event.briefDescription
    if (brief.isBlank()) return brief
    val revision = AutoTranslate.revision.intValue
    return remember(event.id, brief, revision) {
        AutoTranslate.bodyText(userEventBodyKey(event.id, "desc"), brief)
    }
}

/** 卡片上一条短文本：缓存里有就用译文，没有就是站点原文。 */
@Composable
internal fun rememberCardText(key: String, source: String): String {
    // 没键可用的场合（页面还没加载出详情）直接显示原文，不往缓存里塞脏键
    if (key.isBlank() || source.isBlank()) return source
    val revision = AutoTranslate.revision.intValue
    return remember(key, source, revision) { AutoTranslate.shortText(key, source) }
}

/**
 * 卡片上的一段整段正文：读的是正文通道的缓存。
 *
 * 简介、企划说明这类文本是走正文通道（整段）翻的，用短文本通道去读永远命中不到，
 * 表现就是「明明翻过，卡片还是原文」——榜单的作品简介就是栽在这里。
 */
@Composable
internal fun rememberBodyCardText(key: String, source: String): String {
    if (key.isBlank() || source.isBlank()) return source
    val revision = AutoTranslate.revision.intValue
    return remember(key, source, revision) { AutoTranslate.bodyText(key, source) }
}

/**
 * 一屏卡片的短文本合成一次请求：进来先把库里翻好的读回内存，再补齐还没翻过的。
 *
 * 一次页面只花一次请求额度；和正文翻译共用同一个每分钟限额，超了由 TranslateClient 排队等待。
 * 译文落地后 revision 自增，卡片自己换字，这里不需要再持有结果。
 */
/**
 * 只预取、不渲染任何界面的批量翻译：榜单这类由卡片各自排版的地方用它，
 * 把当前一屏的标题与作者名合成一次请求，避免每张卡各发一次把榜首挤到后面。
 */
@Composable
internal fun CardTextPrefetcher(
    items: List<Pair<String, String>>,
    /** items 前几条是用户正盯着的那一段（顶部标题、赛事名）：排在批首并标成高优先级，额度紧张时先轮到它们。 */
    priorityCount: Int = 0,
) {
    if (items.isEmpty()) return
    val application = LocalContext.current.applicationContext as YunmengApplication
    val settingsFlow = remember(application) {
        application.container.translatePreferences.settings.map<TranslateSettings, TranslateSettings?> { it }
    }
    val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = null)
    val signature = remember(items) {
        items.joinToString(separator = "\u0001") { (key, source) -> "$key=$source" }
    }
    LaunchedEffect(signature, settings?.configured) {
        val ready = settings ?: return@LaunchedEffect
        if (!ready.configured) return@LaunchedEffect
        // 手指还在滑的时候先等半拍：窗口一屏一屏挪，中途发的请求会白占额度
        delay(PREFETCH_SETTLE_MILLIS)
        // 这个窗口只剩一两个名额时不再预取：预取是猜用户接下来要看什么，
        // 猜错就把额度吃光，真正打开的页面反倒要等整窗恢复。名额留给屏幕上真在等的内容。
        if (priorityCount <= 0 && TranslateQuotaMonitor.state.value.let { it.enabled && it.remainingAt() <= 1 }) {
            return@LaunchedEffect
        }
        // 只把待翻的条目交给 AutoTranslate 的后台队列：界面再滚动、再重组都不会把请求掐掉
        AutoTranslate.requestShortTexts(
            client = application.container.translateClient,
            settings = ready,
            items = items,
            priorityCount = priorityCount,
        )
    }
}

@Composable
internal fun CardTextTranslator(
    items: List<Pair<String, String>>,
    /** items 前几条是用户正盯着的那一段（顶部标题、赛事名）：排在批首并标成高优先级，额度紧张时先轮到它们。 */
    priorityCount: Int = 0,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    // 首帧还没读到配置时是 null，避免把「已配置」误判成「未配置」而闪一下提示
    val settingsFlow = remember(application) {
        application.container.translatePreferences.settings.map<TranslateSettings, TranslateSettings?> { it }
    }
    val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = null)
    TranslationStatusNotice(settings, items)
    if (items.isEmpty()) return
    val ready = settings ?: return
    val signature = remember(items) {
        items.joinToString(separator = "\u0001") { (key, source) -> "$key=$source" }
    }
    LaunchedEffect(signature, ready.configured) {
        if (!ready.configured) return@LaunchedEffect
        // 首屏那几条（顶栏标题、作者名、赛事名）就在屏幕最上面，不能跟着滑动的防抖等半拍：
        // 正文通道本身没有延迟，短文本一慢，汇合窗口里先到的就是整段简介，
        // 于是简介先发出去、标题排在它后面等一整段生成完——「标题比简介晚一分钟」就是这么来的。
        val settle = if (priorityCount > 0) 0L else SHORT_SETTLE_MILLIS
        if (settle > 0L) delay(settle)
        // 交后台队列：这一屏翻到一半就往下滑，也不会像以前那样把请求连号取消、结果永远落不了缓存。
        // 一屏条目超过单批上限时由 AutoTranslate 自己按上限切批，都排在同一个每分钟限额里。
        AutoTranslate.requestShortTexts(
            client = application.container.translateClient,
            settings = ready,
            items = items,
            priorityCount = priorityCount,
        )
    }
}

/**
 * 翻译状态的一行轻提示：没配翻译、正在翻、刚翻失败，各给一句准话。
 *
 * 翻好后自动消失，只占一行小字，不改动卡片本身的排版；没有要说的就什么都不画。
 */
@Composable
private fun TranslationStatusNotice(
    settings: TranslateSettings?,
    items: List<Pair<String, String>>,
) {
    val statusRevision = AutoTranslate.statusRevision.intValue
    val cooldownSeconds = settings?.failureCooldownSeconds ?: TranslateSettings.DEFAULT_FAILURE_COOLDOWN_SECONDS
    val cooldownMillis = cooldownSeconds.coerceAtLeast(0) * 1000L
    val failed = remember(statusRevision, cooldownMillis) {
        AutoTranslate.hasRecentFailure(cooldownMillis)
    }
    // 只看这一页还有没有该翻没翻的条目：别的页面排队、或者这页本来就全是中文，
    // 都不该在顶上挂着「正在翻译」。
    val running = remember(statusRevision, cooldownMillis, items, failed) {
        !failed && AutoTranslate.hasUntranslatedShort(items, cooldownMillis)
    }
    val text = when {
        settings == null -> null
        !settings.configured -> stringResource(R.string.translate_status_unconfigured)
        running -> stringResource(R.string.translate_status_running)
        failed && cooldownSeconds > 0 ->
            stringResource(R.string.translate_status_failed_cooldown, cooldownSeconds)
        failed -> stringResource(R.string.translate_status_failed)
        else -> null
    }
    if (text == null) return
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

/**
 * 赛事要项页要翻的文本：标题、截止、宣传语、导语逐行、募集部门名与部门说明。
 *
 * 顺序按页面阅读顺序排，一屏翻不完时先翻用户第一眼看的那几条；页面本身不铺站点正文，
 * 所以这里也不收站点分节，免得白花额度。
 */
internal fun contestDetailCardTexts(detail: KakuyomuContestDetail?): List<Pair<String, String>> {
    if (detail == null) return emptyList()
    val items = mutableListOf<Pair<String, String>>()
    if (detail.title.isNotBlank()) {
        items += contestDetailTitleKey(detail.slug) to detail.title.trim()
    }
    if (detail.deadlineLabel.isNotBlank()) {
        items += contestDetailDeadlineKey(detail.slug) to detail.deadlineLabel.trim()
    }
    if (detail.hasHeadline) {
        items += contestDetailHeadlineKey(detail.slug) to detail.headline.trim()
    }
    detail.intro.forEachIndexed { index, line ->
        if (line.isNotBlank()) items += contestDetailIntroKey(detail.slug, index) to line.trim()
    }
    detail.departments.forEach { department ->
        if (department.name.isNotBlank()) {
            items += contestDepartmentNameKey(detail.slug, department.number) to department.name.trim()
        }
        if (department.description.isNotBlank()) {
            items += contestDepartmentDescKey(detail.slug, department.number) to
                department.description.trim()
        }
    }
    return items
}

/** 赛事总览页的卡片文本：进行中的一栏加结果公布的各年份分组，最多取一屏。 */
internal fun contestCardTexts(
    state: KakuyomuContestsState,
    firstVisible: Int = 0,
    visibleKeys: List<String> = emptyList(),
): List<Pair<String, String>> = buildList {
    val contests = state.visibleOpen + state.closedGroups.flatMap { it.contests }
    val picked = mutableListOf<KakuyomuContest>()
    // 先按屏幕上真实可见的卡片取：Lazy 项 key 就是赛事 slug，栏头与年份分组头不参与，换年份也不会错位
    val slugs = visibleKeys.mapNotNull { key ->
        when {
            key.startsWith("open-") -> key.removePrefix("open-")
            key.startsWith("closed-") -> key.removePrefix("closed-")
            else -> null
        }
    }.toSet()
    if (slugs.isNotEmpty()) {
        val indexes = contests.mapIndexedNotNull { index, item -> if (item.slug in slugs) index else null }
        if (indexes.isNotEmpty()) {
            // 只取可见的这几场，前后各多取几场预取。以前按可见首尾下标切区间，
            // 从「报名中」滑到「结果公布」时区间横跨几百上千场，一次把整段排进翻译队列，
            // 队尾那些赛事名很久才轮到，看着就像「结果公布的赛事名没翻」。
            val near = sortedSetOf<Int>()
            indexes.forEach { index ->
                for (offset in -CONTEST_VISIBLE_EDGE..CONTEST_VISIBLE_EDGE) {
                    val target = index + offset
                    if (target in contests.indices) near += target
                }
            }
            picked += near.map { contests[it] }
        }
    }
    // 选了年份就把这一年的前若干场一起补上：切换年份后整组都翻，往下滑不用再等
    if (state.year != 0) {
        picked += state.closedGroups.firstOrNull()?.contests.orEmpty().take(CLOSED_YEAR_PREFETCH)
    }
    // 没有可用的可见项（首帧、无 key 的调用点）时退回按下标切窗口
    if (picked.isEmpty()) picked += translateWindow(contests, firstVisible, TRANSLATE_WINDOW + 6)
    picked.distinctBy { it.slug }.forEach { contest ->
        add(contestTitleKey(contest.slug) to contest.title.trim())
        if (contest.hasCatchphrase) add(contestCatchphraseKey(contest.slug) to contest.catchphrase.trim())
    }
}

/** 参赛作品榜的卡片文本：作品名、作者、奖项与宣传语。 */
internal fun contestWorkCardTexts(
    works: List<KakuyomuContestWork>,
    firstVisible: Int = 0,
): List<Pair<String, String>> = buildList {
    translateWindow(works, firstVisible, TRANSLATE_WINDOW + 6).forEach { work ->
        add(contestWorkTitleKey(work.workId) to work.titleLabel.trim())
        // 作者名和标题同一批送：卡片上三行文字，只有标题翻、作者不翻看着像漏翻
        if (work.authorName.isNotBlank()) add(workAuthorNameKey(work.workId) to work.authorName.trim())
        if (work.hasAward) add(contestWorkAwardKey(work.workId) to work.awardLabel.trim())
        if (work.hasCatchphrase) add(contestWorkCatchphraseKey(work.workId) to work.catchphrase.trim())
    }
}

/** 出版物卡片的文本：书名与副标题里的发售状态标签。 */
internal fun publicationCardTexts(publications: List<KakuyomuPublication>): List<Pair<String, String>> =
    buildList {
        publications.forEach { publication ->
            if (publication.title.isNotBlank()) {
                add(publicationTitleKey(publication.slug) to publication.title.trim())
            }
            if (publication.releaseStateLabel.isNotBlank()) {
                add(publicationStateKey(publication.slug) to publication.releaseStateLabel.trim())
            }
            if (publication.authorsText.isNotBlank()) {
                add(publicationAuthorsTextKey(publication.slug) to publication.authorsText.trim())
            }
        }
    }

/** 榜单与搜索结果卡片的文本：首页那一屏的标题、作者名一次批量翻完，
 *  卡片里不再各自发请求抢限流额度，第一条也不会被挤到后面。 */
internal fun workFeedCardTexts(works: List<KakuyomuWork>): List<Pair<String, String>> =
    buildList {
        works.forEach { work ->
            if (work.title.isNotBlank()) {
                add(workListTitleKey(work.id) to work.title.trim())
            }
            if (work.author.isNotBlank()) {
                add(workAuthorNameKey(work.id) to work.author.trim())
            }
        }
    }

/** 榜单卡片的作品简介：和标题一起进页面就翻，走正文通道，与短文本批并行发出。
 *  简介不翻时卡片只显示日文原文，看起来像「排行榜没翻」。 */
internal fun workFeedIntroTexts(works: List<KakuyomuWork>): List<Pair<String, String>> =
    buildList {
        works.forEach { work ->
            if (work.introduction.isNotBlank()) {
                add(workIntroBodyKey(work.id) to work.introduction.trim())
            }
        }
    }

/** 自主企划卡片的文本键：标题、简介、受付截止原文各自独立，都按企划 id 拼。 */
private const val USER_EVENT_KEY_PREFIX = "userevent:"

/** 企划卡片标题的缓存键。 */
internal fun userEventTitleKey(id: String): String = USER_EVENT_KEY_PREFIX + "title:" + id

/** 企划卡片简介（站点说明压成一行）的缓存键。 */
internal fun userEventBriefKey(id: String): String = USER_EVENT_KEY_PREFIX + "brief:" + id

/** 企划卡片受付截止文案的缓存键。 */
internal fun userEventDeadlineKey(id: String): String = USER_EVENT_KEY_PREFIX + "deadline:" + id

/** 企划主办方名称的缓存键。 */
internal fun userEventOrganizerKey(id: String): String = USER_EVENT_KEY_PREFIX + "organizer:" + id

/** 企划头部状态标签（受付中、已结束等）的缓存键。 */
internal fun userEventStatusKey(id: String): String = USER_EVENT_KEY_PREFIX + "status:" + id

/** 企划头部「作成时间」一行的缓存键。 */
internal fun userEventCreatedKey(id: String): String = USER_EVENT_KEY_PREFIX + "created:" + id

/** 企划里参加作品标题的缓存键：并入榜单作品标题键，作品名全站共用一份译名。 */
internal fun userEventWorkTitleKey(workId: String): String = workListTitleKey(workId)

/** 企划里参加作品简介的缓存键。 */
internal fun userEventWorkIntroKey(workId: String): String = USER_EVENT_KEY_PREFIX + "workintro:" + workId

/** 企划详情页整段正文的缓存键，段名区分说明、参加方法与注意事项。 */
internal fun userEventBodyKey(id: String, section: String): String =
    USER_EVENT_KEY_PREFIX + "body:" + id + ":" + section

/** 企划列表页的卡片文本：标题、简介与受付截止，一屏一次请求。 */
internal fun userEventCardTexts(
    state: KakuyomuUserEventsState,
    firstVisible: Int = 0,
    visibleIds: List<String> = emptyList(),
): List<Pair<String, String>> = buildList {
    val events = state.visibleOpened + state.visibleClosed
    val window = if (visibleIds.isEmpty()) {
        translateWindow(events, firstVisible, TRANSLATE_WINDOW + 6)
    } else {
        // 可见项 id 直连卡片：切栏后下标对不上也不会漏翻
        val picked = visibleIds.mapNotNull { id -> events.firstOrNull { it.id == id } }
        if (picked.isEmpty()) translateWindow(events, firstVisible, TRANSLATE_WINDOW + 6) else picked
    }
    window.distinctBy { it.id }.forEach { event ->
        add(userEventTitleKey(event.id) to event.title.trim())
        // 企划内容不在这一批：它和详情页那段是同一份说明，统一走 userEventCardBodyTexts 的正文通道
        if (event.hasDeadline) add(userEventDeadlineKey(event.id) to event.deadlineNote.trim())
    }
}

/**
 * 征集卡片上的企划内容本体，走整段正文通道。
 *
 * 卡片显示的「企划内容」就是详情页那段说明压成一行，两边同一段文本、同一个键，
 * 列表先翻一次，点进详情直接命中，返回列表也还是这一份。
 */
internal fun userEventCardBodyTexts(
    state: KakuyomuUserEventsState,
    firstVisible: Int = 0,
    visibleIds: List<String> = emptyList(),
): List<Pair<String, String>> = buildList {
    val events = state.visibleOpened + state.visibleClosed
    val window = if (visibleIds.isEmpty()) {
        translateWindow(events, firstVisible, TRANSLATE_WINDOW + 6)
    } else {
        val picked = visibleIds.mapNotNull { id -> events.firstOrNull { it.id == id } }
        if (picked.isEmpty()) translateWindow(events, firstVisible, TRANSLATE_WINDOW + 6) else picked
    }
    window.distinctBy { it.id }.forEach { event ->
        if (event.hasDescription) add(userEventBodyKey(event.id, "desc") to event.briefDescription)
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
    if (event != null && event.statusLabel.isNotBlank()) {
        add(userEventStatusKey(event.id) to event.statusLabel.trim())
    }
    works.forEach { work ->
        add(userEventWorkTitleKey(work.workId) to work.title.trim())
        if (work.hasAuthor) add(workAuthorNameKey(work.workId) to work.authorName.trim())
        if (work.hasIntroduction) add(userEventWorkIntroKey(work.workId) to work.briefIntroduction)
    }
}

/** 企划标题与内容之间的主办方名称，单独一批送到同一通道。 */
internal fun userEventHeadTexts(detail: KakuyomuUserEventDetail?): List<Pair<String, String>> = buildList {
    val value = detail ?: return@buildList
    if (value.organizerName.isNotBlank()) {
        add(userEventOrganizerKey(value.id) to value.organizerName.trim())
    }
    val status = value.event?.statusLabel.orEmpty()
    if (status.isNotBlank()) add(userEventStatusKey(value.event?.id ?: value.id) to status.trim())
    if (value.createdNote.isNotBlank()) {
        add(userEventCreatedKey(value.id) to value.createdNote.trim())
    }
}

/**
 * 企划详情页的整段正文：说明、参加方法与各条注意事项。
 *
 * 这些是活动里的长文本，和卡片短文本分开走，一次请求翻完一屏。
 */
internal fun userEventBodyTexts(detail: KakuyomuUserEventDetail?): List<Pair<String, String>> = buildList {
    val value = detail ?: return@buildList
    // 用压掉换行的形态送翻：列表卡上那段就是这份文本，两边必须是同一段原文才不会翻出两种译法
    if (value.hasDescription) add(userEventBodyKey(value.id, "desc") to value.briefDescription)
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
internal fun BodyTextTranslator(items: List<Pair<String, String>>, priorityCount: Int = 0) {
    if (items.isEmpty()) return
    val application = LocalContext.current.applicationContext as YunmengApplication
    val settings by application.container.translatePreferences.settings
        .collectAsStateWithLifecycle(initialValue = TranslateSettings())
    val signature = remember(items) {
        items.joinToString(separator = "\u0001") { (key, source) -> "$key=${source.length}=$source" }
    }
    LaunchedEffect(signature, priorityCount, settings.configured) {
        if (!settings.configured) return@LaunchedEffect
        // 正文故意比短文本晚半拍：标题、作者名一条几十字，先发出去几秒就能亮；
        // 整段简介要生成十几二十秒，它先占住队列的话，标题就得排在它后面干等——顺序反了。
        delay(BODY_SETTLE_MILLIS)
        // 简介、说明这类整段正文同样交后台队列：一屏简介翻得慢，界面一动就取消的话永远只翻一半，
        // 榜单卡于是长期挂着日文原文。入队后不再随界面取消，翻完由 revision 通知卡片换字。
        AutoTranslate.requestBodyTexts(
            client = application.container.translateClient,
            settings = settings,
            items = items,
            priorityCount = priorityCount,
        )
    }
}

/**
 * 单张卡片正文的兜底翻译：这一条的简介还没有译文，就单独补一个请求。
 *
 * 一屏简介是合成一批发的，模型漏一个分隔行整批就退回来重发，重发又受额度与逐条补翻上限约束，
 * 榜尾那几张于是长期停在日文。卡片自己再兜一次，只要它在屏幕上就一定轮得到；
 * 已经在缓存里的键不会再发请求（命中即跳过），同一键在排队中也只会有一份。
 */
@Composable
internal fun CardBodyTranslator(key: String, source: String) {
    val trimmed = source.trim()
    if (key.isBlank() || trimmed.isEmpty()) return
    val application = LocalContext.current.applicationContext as YunmengApplication
    val settings by application.container.translatePreferences.settings
        .collectAsStateWithLifecycle(initialValue = TranslateSettings())
    val revision = AutoTranslate.revision.intValue
    val missing = remember(key, trimmed, revision) {
        AutoTranslate.cachedBodyText(key) == null &&
            AutoTranslate.cachedBodyTextBySource(trimmed) == null &&
            AutoTranslate.cachedShortTextBySource(trimmed) == null &&
            AutoTranslate.needsTranslation(trimmed)
    }
    LaunchedEffect(key, trimmed, revision, settings.configured, missing) {
        if (!missing || !settings.configured) return@LaunchedEffect
        AutoTranslate.requestBodyTexts(
            client = application.container.translateClient,
            settings = settings,
            items = listOf(key to trimmed),
            // 兜底这一条不是首屏内容：以前这里按首屏提交，一屏就多切出一个「首屏块」单独发，
            // 额度日志里那行 355 字两次请求就是这么来的——那张卡本来排在整批里，一起发根本不多花名额
            priorityCount = 0,
            // 单卡兜底走独立预算：页面批次已经提交过就先让它回，别让一屏十几张卡各兜一次把额度吃光
            fallback = true,
        )
    }
}


/** 目录里的卷名/章分组标题，加上当前这一屏的话标题，一批合成一次短文本请求。 */
internal fun chapterTexts(
    workId: String,
    rows: List<CatalogRow>,
    firstVisible: Int = 0,
): List<Pair<String, String>> = buildList {
    // 卷名一般不多，但也限一下：长篇分卷几十卷时不能整本一起排队
    rows.filterIsInstance<CatalogRow.Chapter>().take(CHAPTER_TITLE_LIMIT).forEach { row ->
        val title = row.title.trim()
        if (title.isNotEmpty()) add(chapterTitleKey(workId, title) to title)
    }
    // 话标题只送当前一屏：整本目录一次全送，额度全花在前面几话上，滑到后面还是原文
    rows.filterIsInstance<CatalogRow.Episode>()
        .drop(firstVisible.coerceAtLeast(0))
        .take(EPISODE_TITLE_LIMIT)
        .forEach { row ->
            val title = row.episode.title.trim()
            if (title.isNotEmpty()) add(episodeRowTitleKey(workId, row.episode.id) to title)
        }
}

/** 一屏目录一次送翻的话标题条数上限。 */
private const val EPISODE_TITLE_LIMIT = TRANSLATE_WINDOW

/** 卷名一次最多送几条，和话标题一起凑一批。 */
private const val CHAPTER_TITLE_LIMIT = 8

/** 作品页头部作者名：作者名要翻，@账号保留原文。 */
internal fun workAuthorTexts(detail: KakuyomuWorkDetail?): List<Pair<String, String>> = buildList {
    val value = detail ?: return@buildList
    if (value.authorName.isNotBlank()) {
        add(workAuthorNameKey(value.id) to value.authorName.trim())
    }
}

/** 作品页头部的短文本：标题、宣传语，和目录话标题、作者名合成同一批发出去。 */
internal fun workHeadTexts(detail: KakuyomuWorkDetail?): List<Pair<String, String>> = buildList {
    val value = detail ?: return@buildList
    if (value.title.isNotBlank()) add(workListTitleKey(value.id) to value.title.trim())
    if (value.catchphrase.isNotBlank()) add(workCatchphraseTextKey(value.id) to value.catchphrase.trim())
}

/** 作品页简介：一整段正文，单独占用正文通道的一次请求。 */
internal fun workIntroTexts(detail: KakuyomuWorkDetail?): List<Pair<String, String>> = buildList {
    val value = detail ?: return@buildList
    if (value.introduction.isNotBlank()) add(workIntroBodyKey(value.id) to value.introduction.trim())
}

/** 阅读页目录面板这一屏的话标题：键与作品详细页目录共用，翻过的不再重复请求。 */
internal fun episodeCatalogTexts(
    workId: String,
    episodes: List<KakuyomuEpisode>,
    currentIndex: Int,
    firstVisible: Int = 0,
): List<Pair<String, String>> = buildList {
    if (workId.isBlank() || episodes.isEmpty()) return@buildList
    // 没滚动时从当前话往前两话起算：读者最可能点的就是这一段
    val start = if (firstVisible > 0) firstVisible else (currentIndex - 2).coerceAtLeast(0)
    episodes.drop(start.coerceAtLeast(0)).take(TRANSLATE_WINDOW).forEach { episode ->
        val title = episode.title.trim()
        if (title.isNotEmpty()) add(episodeRowTitleKey(workId, episode.id) to title)
    }
}

/** 评论区读者名：读者名要翻，@账号保留原文。 */
internal fun commentAuthorTexts(comments: List<KakuyomuEpisodeComment>): List<Pair<String, String>> =
    buildList {
        comments.take(COMMENT_AUTHOR_LIMIT).forEach { comment ->
            if (comment.authorName.isNotBlank()) {
                add(commentAuthorNameKey(comment.id) to comment.authorName.trim())
            }
            val reply = comment.reply
            if (reply != null && reply.authorName.isNotBlank()) {
                add(commentAuthorNameKey(comment.id + "-reply") to reply.authorName.trim())
            }
        }
    }

/** 一屏评论里一次送翻的读者名条数上限。 */
private const val COMMENT_AUTHOR_LIMIT = 40

/** 出版物详情页头部的书名、宣传语与作者角色词。 */
internal fun publicationDetailTexts(detail: KakuyomuPublicationDetail?): List<Pair<String, String>> {
    if (detail == null) return emptyList()
    val items = mutableListOf<Pair<String, String>>()
    if (detail.title.isNotBlank()) items += publicationTitleKey(detail.slug) to detail.title.trim()
    if (detail.catchphrase.isNotBlank()) {
        items += publicationCatchphraseKey(detail.slug) to detail.catchphrase.trim()
    }
    detail.authors.forEachIndexed { index, author ->
        if (author.name.isNotBlank()) {
            items += publicationAuthorNameKey(detail.slug, index) to author.name.trim()
        }
        if (author.role.isNotBlank()) {
            items += publicationAuthorRoleKey(detail.slug, index) to author.role.trim()
        }
    }
    // 底部原作卡与产品信息卡里的日文名目一起送翻，和头部同批走，不多花一次额度
    // 原作标题就是作品页那本书的书名：键并入作品标题键，全站只留一份译名，
    // 否则这里单独一套键会翻出第二种写法，从作品页进来看着像又翻了一遍
    if (detail.sourceWorkTitle.isNotBlank()) {
        val sourceWorkKey = if (detail.sourceWorkId.isNotBlank()) {
            workListTitleKey(detail.sourceWorkId)
        } else {
            publicationSourceWorkKey(detail.slug)
        }
        items += sourceWorkKey to detail.sourceWorkTitle.trim()
    }
    // 原作卡上的原作者名：作品页作者名与这里一起送，翻好后两处译名一致。
    // 有作品 ID 时只送作品作者名键，本页 slug 键留给读不到 ID 的场合，不为同一句原文多花一次额度
    if (detail.sourceWorkAuthorName.isNotBlank()) {
        if (detail.sourceWorkId.isNotBlank()) {
            items += workAuthorNameKey(detail.sourceWorkId) to detail.sourceWorkAuthorName.trim()
        } else {
            items += publicationSourceWorkAuthorKey(detail.slug) to
                detail.sourceWorkAuthorName.trim()
        }
    }
    // 列表卡片上的整行作者（含插画职责）同键同译，从详情返回列表直接换字
    if (detail.authorsText.isNotBlank()) {
        items += publicationAuthorsTextKey(detail.slug) to detail.authorsText.trim()
    }
    if (detail.publisher.isNotBlank()) {
        items += publicationPublisherKey(detail.slug) to detail.publisher.trim()
    }
    if (detail.labelName.isNotBlank()) {
        items += publicationLabelNameKey(detail.slug) to detail.labelName.trim()
    }
    if (detail.bookFormat.isNotBlank()) {
        items += publicationFormatKey(detail.slug) to detail.bookFormat.trim()
    }
    // 相关书籍横排里的书名：键按各本书自己的 id，与其他页面看到的译名一致。
    // 这里以前只送前 6 本，横排一屏 10 本时就有一半永远是日文书名；相关书籍是详情页最后一块，
    // 放到批次末尾即可，条数按上限切批，不会再挤掉插画名和原作作者。
    detail.relatedPublications.forEach { publication ->
        if (publication.title.isNotBlank()) {
            items += publicationTitleKey(publication.slug) to publication.title.trim()
        }
    }
    return items
}


/** 作者主页作品列表的文本：作品标题与宣传语。 */
internal fun authorCardTexts(
    author: KakuyomuAuthor,
    firstVisible: Int = 0,
): List<Pair<String, String>> = buildList {
    if (author.displayName.isNotBlank()) {
        add(authorDisplayNameKey(author.screenName) to author.displayName.trim())
    }
    // 作者页作品可能有上百本，只送当前一屏，其余等滚到再翻
    translateWindow(author.works, (firstVisible - 1).coerceAtLeast(0), TRANSLATE_WINDOW + 6).forEach { work ->
        if (work.title.isNotBlank()) {
            add(authorWorkTitleKey(work.id) to work.title.trim())
        }
        if (work.catchphrase.isNotBlank()) {
            add(authorWorkCatchphraseKey(work.id) to work.catchphrase.trim())
        }
    }
}

/** 作者主页简介整段正文。 */
internal fun authorBodyTexts(author: KakuyomuAuthor): List<Pair<String, String>> =
    if (author.profile.isBlank()) {
        emptyList()
    } else {
        listOf(authorProfileKey(author.screenName) to author.profile)
    }
