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

/** 作品头部的展示文本：标题、宣传语、简介。 */
data class WorkHeaderDisplay(
    val title: String,
    val catchphrase: String,
    val introduction: String,
)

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
    // 半截的头部缓存（只有标题、宣传语或简介还是空）不能当成翻完了：
    // 之前榜单只翻标题时写过这种缓存，直接沿用会让作品页的介绍区一直是原文。
    val complete = translated?.let { headerCovers(it, catchphrase, introduction) } == true
    LaunchedEffect(workId, settings, title, catchphrase, introduction) {
        if (complete) return@LaunchedEffect
        if (!settings.configured || title.isBlank() || !needs) return@LaunchedEffect
        // 先从磁盘恢复上次的头部译文
        AutoTranslate.preloadHeader(workId)
        AutoTranslate.cachedHeader(workId)?.let { hit ->
            translated = hit
            if (headerCovers(hit, catchphrase, introduction)) return@LaunchedEffect
        }
        val key = "header:$workId"
        if (!AutoTranslate.beginPrefetch(key)) return@LaunchedEffect
        try {
            val client = application.container.translateClient
            // 三段一次翻不完时（简介太长、模型漏段）再降级成分段翻，
            // 免得整块头部失败只剩目录有译文。
            val result = AutoTranslate.translateHeader(
                client = client,
                settings = settings,
                title = title,
                catchphrase = catchphrase,
                introduction = introduction,
            ).getOrNull() ?: AutoTranslate.translateHeaderInParts(
                client = client,
                settings = settings,
                workId = workId,
                title = title,
                catchphrase = catchphrase,
                introduction = introduction,
            ).getOrNull()
            if (result != null) {
                AutoTranslate.storeHeader(workId, result)
                translated = result
            }
        } finally {
            AutoTranslate.endPrefetch(key)
        }
    }
    // 读 revision：译文落库后，同页用到头部的几块区域一起换字
    val revision = AutoTranslate.revision.intValue
    val resolved = remember(workId, revision, translated) {
        AutoTranslate.cachedHeader(workId) ?: translated
    }
    return resolved?.let {
        WorkHeaderDisplay(
            title = it.title.ifBlank { title },
            catchphrase = it.catchphrase.ifBlank { catchphrase },
            introduction = it.introduction.ifBlank { introduction },
        )
    }
}

/** 这段头部译文是否覆盖了页面上真有内容的字段：缺一段就算没翻完，需要补翻。 */
private fun headerCovers(
    header: AutoTranslate.TranslatedHeader,
    catchphrase: String,
    introduction: String,
): Boolean {
    if (header.title.isBlank()) return false
    if (catchphrase.isNotBlank() && header.catchphrase.isBlank()) return false
    if (introduction.isNotBlank() && header.introduction.isBlank()) return false
    return true
}
