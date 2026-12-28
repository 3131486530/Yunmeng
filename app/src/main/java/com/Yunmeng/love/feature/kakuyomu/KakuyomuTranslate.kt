package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeComment
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.translate.TranslateSettings
import kotlinx.coroutines.delay

/** 等预翻译落缓存的轮询间隔。 */
private const val PREFETCH_WAIT_MILLIS = 300L

/** 最多等多久（约 18 秒），超时后自己发请求。 */
private const val PREFETCH_WAIT_TICKS = 60

/** 一次随正文翻译的评论条数上限：站点第一页最多 20 条，评论与作者回复合计留够余量。 */
private const val MAX_COMMENT_SOURCES = 40

/** 一话的展示文本：译文优先，没有译文就是原文。 */
data class EpisodeDisplay(
    val title: String,
    val text: String,
    /** 是否已经用上译文。 */
    val translated: Boolean,
    /** 翻译是否已经有了结论（译完、不需要翻、或没配置接口），可以接着预翻译下一话。 */
    val settled: Boolean,
)

/** 作品头部的展示文本：标题、宣传语、简介。 */
data class WorkHeaderDisplay(
    val title: String,
    val catchphrase: String,
    val introduction: String,
)

/** 本话评论的加载状态。 */
sealed interface KakuyomuCommentsState {
    data object Loading : KakuyomuCommentsState

    data class Success(val comments: List<KakuyomuEpisodeComment>) : KakuyomuCommentsState

    data class Failure(val message: String) : KakuyomuCommentsState
}

/**
 * 一话的自动翻译：标题与整章正文在同一个请求里翻完，译文直接替换原文。
 *
 * 只对非简体内容发起；译文按话缓存在 [AutoTranslate] 里，翻来翻去不会重复请求。
 */
@Composable
fun rememberEpisodeDisplay(
    workId: String,
    episodeId: String,
    title: String,
    source: String,
): EpisodeDisplay {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val settings by application.container.translatePreferences.settings
        .collectAsStateWithLifecycle(initialValue = TranslateSettings())
    var translated by remember(episodeId) { mutableStateOf(AutoTranslate.cachedEpisode(episodeId)) }
    val needs = source.isNotBlank() &&
        (AutoTranslate.needsTranslation(source) || AutoTranslate.needsShortTranslation(title))
    LaunchedEffect(workId, episodeId, settings, source, needs) {
        if (source.isBlank() || !needs) return@LaunchedEffect
        // 先从磁盘恢复上次的译文，重启后不必重翻
        if (translated == null) {
            AutoTranslate.preloadEpisode(episodeId)
            AutoTranslate.cachedEpisode(episodeId)?.let { hit ->
                translated = hit
                return@LaunchedEffect
            }
        }
        // 这一话可能正在被上一话预翻译：先等它把译文落到缓存，不再重复请求。
        repeat(PREFETCH_WAIT_TICKS) {
            if (translated != null) return@LaunchedEffect
            AutoTranslate.cachedEpisode(episodeId)?.let { hit ->
                translated = hit
                return@LaunchedEffect
            }
            if (!settings.configured) return@LaunchedEffect
            if (AutoTranslate.beginPrefetch(episodeId)) {
                try {
                    AutoTranslate.translateEpisode(
                        client = application.container.translateClient,
                        settings = settings,
                        title = title,
                        source = source,
                        comments = commentSourcesOf(workId, episodeId),
                    ).getOrNull()?.let { result ->
                        AutoTranslate.storeEpisode(episodeId, result)
                        translated = result
                    }
                } finally {
                    AutoTranslate.endPrefetch(episodeId)
                }
                return@LaunchedEffect
            }
            delay(PREFETCH_WAIT_MILLIS)
        }
    }
    val current = translated
    // 正文里连续的换行先折成一个换行：源站常用空的 <p> 表示段间空行，阅读模式又会给
    // 每个段落补一行空行，两者叠加就成了段间空三行。段间空行统一交给排版层的「自动空一行」，
    // 与章节编辑器的阅读模式保持一致。
    val bodyText = remember(current?.text, source) {
        collapseParagraphBreaks(current?.text ?: source)
    }
    return when {
        current != null -> EpisodeDisplay(
            title = current.title.ifBlank { title },
            text = bodyText,
            translated = true,
            settled = true,
        )

        else -> EpisodeDisplay(
            title = title,
            text = bodyText,
            translated = false,
            settled = !settings.configured || source.isBlank() || !needs,
        )
    }
}

/**
 * 把正文里连续的换行折成单个换行，首尾的空行一并去掉。
 *
 * 段落分隔在正文里只有一个换行，段与段之间那一行空行由阅读排版的「自动空一行」补，
 * 本函数只负责把正文已经带着的多余空行压掉，不改变非空行的内容。
 */
private fun collapseParagraphBreaks(text: String): String {
    if (text.isEmpty()) return text
    val builder = StringBuilder(text.length)
    var pendingBreak = false
    var index = 0
    while (index < text.length) {
        val char = text[index]
        if (char == '\n' || char == '\r') {
            // 开头的空行直接丢，中间的连续换行只记一次，\r\n 算一个换行。
            if (builder.isNotEmpty()) pendingBreak = true
            if (char == '\r' && index + 1 < text.length && text[index + 1] == '\n') index++
            index++
            continue
        }
        if (pendingBreak) {
            builder.append('\n')
            pendingBreak = false
        }
        builder.append(char)
        index++
    }
    return builder.toString()
}

/**
 * 作品标题与简介的自动翻译：三段在同一个请求里翻完。
 *
 * 只有非简体内容才请求；段数对不上或翻译失败时返回 null，界面继续显示原文。
 */
@Composable
fun rememberWorkHeaderDisplay(
    workId: String,
    title: String,
    catchphrase: String,
    introduction: String,
): WorkHeaderDisplay? {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val settings by application.container.translatePreferences.settings
        .collectAsStateWithLifecycle(initialValue = TranslateSettings())
    var translated by remember(workId) { mutableStateOf(AutoTranslate.cachedHeader(workId)) }
    val needs = AutoTranslate.needsShortTranslation(title) ||
        AutoTranslate.needsShortTranslation(catchphrase) ||
        AutoTranslate.needsTranslation(introduction)
    LaunchedEffect(workId, settings, title, catchphrase, introduction) {
        if (translated != null) return@LaunchedEffect
        if (!settings.configured || title.isBlank() || !needs) return@LaunchedEffect
        // 先从磁盘恢复上次的头部译文
        AutoTranslate.preloadHeader(workId)
        AutoTranslate.cachedHeader(workId)?.let { hit ->
            translated = hit
            return@LaunchedEffect
        }
        val key = "header:$workId"
        if (!AutoTranslate.beginPrefetch(key)) return@LaunchedEffect
        try {
            AutoTranslate.translateHeader(
                client = application.container.translateClient,
                settings = settings,
                title = title,
                catchphrase = catchphrase,
                introduction = introduction,
            ).getOrNull()?.let { result ->
                AutoTranslate.storeHeader(workId, result)
                translated = result
            }
        } finally {
            AutoTranslate.endPrefetch(key)
        }
    }
    return translated?.let {
        WorkHeaderDisplay(
            title = it.title.ifBlank { title },
            catchphrase = it.catchphrase,
            introduction = it.introduction,
        )
    }
}

/**
 * 提前翻译下一话：当前话的翻译有结论后，先把下一话正文取回来整章翻好缓存。
 *
 * 翻到下一话时它的标题与正文直接从缓存出，同时它又会去预翻译它自己的下一话，形成循环。
 */
@Composable
fun PrefetchNextEpisode(
    workId: String,
    next: KakuyomuEpisode?,
    enabled: Boolean,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val settings by application.container.translatePreferences.settings
        .collectAsStateWithLifecycle(initialValue = TranslateSettings())
    LaunchedEffect(workId, next?.id, settings, enabled) {
        val target = next ?: return@LaunchedEffect
        if (!enabled || !settings.configured) return@LaunchedEffect
        if (AutoTranslate.cachedEpisode(target.id) != null) return@LaunchedEffect
        if (!AutoTranslate.beginPrefetch(target.id)) return@LaunchedEffect
        try {
            val text = runCatching { KakuyomuClient.fetchEpisodeText(workId, target.id) }
                .getOrNull()
                .orEmpty()
            if (text.isBlank()) return@LaunchedEffect
            if (!AutoTranslate.needsTranslation(text) && !AutoTranslate.needsShortTranslation(target.title)) {
                return@LaunchedEffect
            }
            AutoTranslate.translateEpisode(
                client = application.container.translateClient,
                settings = settings,
                title = target.title,
                source = text,
                comments = commentSourcesOf(workId, target.id),
            ).getOrNull()?.let { result -> AutoTranslate.storeEpisode(target.id, result) }
        } finally {
            AutoTranslate.endPrefetch(target.id)
        }
    }
}

/** 本话读者评论：打开评论区时才请求，一次取回站点的第一页评论。 */
@Composable
fun rememberEpisodeComments(
    workId: String,
    episodeId: String,
    enabled: Boolean,
): KakuyomuCommentsState {
    var state by remember(workId, episodeId) {
        mutableStateOf<KakuyomuCommentsState>(KakuyomuCommentsState.Loading)
    }
    var attempt by remember(workId, episodeId) { mutableIntStateOf(0) }
    LaunchedEffect(workId, episodeId, enabled, attempt) {
        if (!enabled) return@LaunchedEffect
        state = KakuyomuCommentsState.Loading
        state = runCatching { KakuyomuClient.fetchEpisodeComments(workId, episodeId) }
            .fold(
                onSuccess = { KakuyomuCommentsState.Success(it) },
                onFailure = { KakuyomuCommentsState.Failure(it.message.orEmpty()) },
            )
    }
    return state
}

/**
 * 本话评论里需要翻译的文本：读者评论正文与作者回复按站点顺序排开，简体内容不送翻译。
 *
 * 评论和整章正文走同一个请求，翻完跟正文一起落缓存，读的时候按原文文本命中。
 */
private suspend fun commentSourcesOf(workId: String, episodeId: String): List<String> {
    if (workId.isBlank() || episodeId.isBlank()) return emptyList()
    val comments = runCatching { KakuyomuClient.fetchEpisodeComments(workId, episodeId) }
        .getOrNull()
        .orEmpty()
    val sources = mutableListOf<String>()
    comments.forEach { comment ->
        comment.text.trim().takeIf { it.isNotBlank() }?.let { sources += it }
        comment.reply?.text?.trim()?.takeIf { it.isNotBlank() }?.let { sources += it }
    }
    return sources
        .filter { AutoTranslate.needsTranslation(it) || AutoTranslate.needsShortTranslation(it) }
        .take(MAX_COMMENT_SOURCES)
}

/** 本话评论译文：原文到译文的映射，取不到就显示原文。 */
@Composable
fun rememberCommentTranslations(episodeId: String): Map<String, String> {
    val revision = AutoTranslate.revision.intValue
    return remember(episodeId, revision) {
        AutoTranslate.cachedEpisode(episodeId)?.comments.orEmpty()
            .filter { it.text.isNotBlank() }
            .associate { it.source to it.text }
    }

/**
 * 列表里的作品标题译文。
 *
 * 命内存或磁盘缓存直接显示；都没有就单独翻这一个标题，翻完落库。
 * 列表里只翻标题，不连带宣传语与简介，避免一次请求带太多内容。
 */
@Composable
fun rememberWorkTitleDisplay(workId: String, title: String): String {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val settings by application.container.translatePreferences.settings
        .collectAsStateWithLifecycle(initialValue = TranslateSettings())
    var translated by remember(workId, title) {
        mutableStateOf(AutoTranslate.workTitle(workId, title))
    }
    LaunchedEffect(workId, title, settings) {
        if (title.isBlank()) return@LaunchedEffect
        if (!AutoTranslate.needsShortTranslation(title)) return@LaunchedEffect
        if (translated != title) return@LaunchedEffect

        AutoTranslate.preloadHeader(workId)
        AutoTranslate.cachedHeader(workId)?.title?.takeIf { it.isNotBlank() }?.let { hit ->
            translated = hit
            return@LaunchedEffect
        }
        if (!settings.configured) return@LaunchedEffect
        val key = "title:$workId"
        if (!AutoTranslate.beginPrefetch(key)) return@LaunchedEffect
        try {
            AutoTranslate.translateHeader(
                client = application.container.translateClient,
                settings = settings,
                title = title,
                catchphrase = "",
                introduction = "",
            ).getOrNull()?.let { result ->
                AutoTranslate.storeHeader(workId, result)
                val next = result.title.ifBlank { title }
                if (next.isNotBlank()) translated = next
            }
        } finally {
            AutoTranslate.endPrefetch(key)
        }
    }
    return translated
}

}
