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

/** 一次随正文翻译的评论条数上限：站点第一页最多 20 条，评论与作者回复合计留够余量。 */
private const val MAX_COMMENT_SOURCES = 40

/** 本话评论的加载状态。 */
sealed interface KakuyomuCommentsState {
    data object Loading : KakuyomuCommentsState

    data class Success(val comments: List<KakuyomuEpisodeComment>) : KakuyomuCommentsState

    data class Failure(val message: String) : KakuyomuCommentsState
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
internal suspend fun commentSourcesOf(workId: String, episodeId: String): List<String> {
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

}
