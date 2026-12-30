package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.translate.TranslateSettings
import kotlinx.coroutines.delay

/** 等预翻译落缓存的轮询间隔。 */
internal const val PREFETCH_WAIT_MILLIS = 300L

/** 最多等多久（约 8 秒）：上一话预取还没落缓存时先等一下，超时立刻自己发请求，不让读者干等。 */
internal const val PREFETCH_WAIT_TICKS = 27

/** 一话的展示文本：译文优先，没有译文就是原文。 */
data class EpisodeDisplay(
    val title: String,
    val text: String,
    /** 是否已经用上译文。 */
    val translated: Boolean,
    /** 翻译是否已经有了结论（译完、不需要翻、或没配置接口），可以接着预翻译下一话。 */
    val settled: Boolean,
)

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
