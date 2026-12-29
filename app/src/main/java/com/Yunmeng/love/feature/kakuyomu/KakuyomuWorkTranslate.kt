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
