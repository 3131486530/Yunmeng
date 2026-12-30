package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.Yunmeng.love.core.translate.AutoTranslate

/** 作品头部的展示文本：标题、宣传语、简介。 */
data class WorkHeaderDisplay(
    val title: String,
    val catchphrase: String,
    val introduction: String,
)

/**
 * 作品头部的展示文本：只从缓存里取，自己不再发请求。
 *
 * 以前头部三段走一次单独的 translateHeader 请求，和目录那一批同时进队列，
 * 一屏一张卡各发一次，最前面那条反而最晚出来。现在统一由页面把头部标题、
 * 宣传语、作者名和目录话标题合成一批（[workHeadTexts] + [chapterTexts]），
 * 简介单独走正文通道（[workIntroTexts]），这里只负责按
 * 「作品页头部译文 → 列表批次译文 → 站点原文」三级回退把话说出来。
 */
@Composable
fun rememberWorkHeaderDisplay(
    workId: String,
    title: String,
    catchphrase: String,
    introduction: String,
): WorkHeaderDisplay? {
    // 老版本把三段存在整块头部译文里，先载一次库，命中就直接用，不再多花一次请求
    LaunchedEffect(workId) { AutoTranslate.preloadHeader(workId) }
    val revision = AutoTranslate.revision.intValue
    return remember(workId, title, catchphrase, introduction, revision) {
        val header = AutoTranslate.cachedHeader(workId)
        val titleText = header?.title?.takeIf { it.isNotBlank() }
            ?: AutoTranslate.cachedShortText(workListTitleKey(workId))?.takeIf { it.isNotBlank() }
            ?: title
        val catchText = header?.catchphrase?.takeIf { it.isNotBlank() }
            ?: AutoTranslate.cachedShortText(workCatchphraseTextKey(workId))?.takeIf { it.isNotBlank() }
            ?: catchphrase
        val introText = header?.introduction?.takeIf { it.isNotBlank() }
            ?: AutoTranslate.cachedBodyText(workIntroBodyKey(workId))?.takeIf { it.isNotBlank() }
            ?: introduction
        WorkHeaderDisplay(title = titleText, catchphrase = catchText, introduction = introText)
    }
}
