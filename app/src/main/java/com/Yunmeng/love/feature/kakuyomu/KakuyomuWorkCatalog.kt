@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import com.Yunmeng.love.core.kakuyomu.formatKakuyomuDate
import com.Yunmeng.love.core.kakuyomu.kakuyomuTagTextOf
import com.Yunmeng.love.core.translate.AutoTranslate
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/** 作品详情页目录数据：行模型、目录构建、命中过滤与阅读进度推算。 */

internal sealed interface CatalogRow {
    val key: String

    data class Chapter(val title: String, val chapterIndex: Int) : CatalogRow {
        override val key: String = "chapter-$chapterIndex"
    }

    data class Episode(val episode: KakuyomuEpisode, val index: Int) : CatalogRow {
        override val key: String = "episode-$index-${episode.id}"
    }
}

/**
 * 目录行：章节分组按顺序展开，话的下标始终按站点原始顺序算，
 * 排序只影响展示顺序，不影响已读判断与进度。
 */
internal fun buildCatalog(
    detail: KakuyomuWorkDetail,
    descending: Boolean,
    hits: Set<Int>?,
): List<CatalogRow> {
    val chapterOf = mutableMapOf<Int, String>()
    var cursor = 0
    detail.chapters.forEach { group ->
        val title = group.title
        group.episodes.forEach { _ ->
            if (!title.isNullOrBlank()) chapterOf.putIfAbsent(cursor, title)
            cursor += 1
        }
    }
    val order = if (descending) {
        (detail.episodes.size - 1 downTo 0).toList()
    } else {
        (0 until detail.episodes.size).toList()
    }
    val rows = mutableListOf<CatalogRow>()
    // 筛选时同一章的命中话可能被中间的非命中话隔开，用集合保证每章标题只出现一次
    val emittedChapters = mutableSetOf<String>()
    var lastTitle: String? = null
    order.forEach { index ->
        if (hits != null && index !in hits) return@forEach
        val title = chapterOf[index]
        if (title != null) {
            val show = if (hits == null) title != lastTitle else emittedChapters.add(title)
            if (show) {
                rows += CatalogRow.Chapter(title = title, chapterIndex = index)
                lastTitle = title
            }
        }
        rows += CatalogRow.Episode(episode = detail.episodes[index], index = index)
    }
    return rows
}

/**
 * 目录筛选命中的话下标；关键词与「只看未读」都没开时返回 null，表示不筛选。
 * 关键词只比对话标题原文，已读范围按进度下标算，读到的那一话仍算未读。
 */
internal fun computeCatalogHits(
    detail: KakuyomuWorkDetail,
    query: String,
    unreadOnly: Boolean,
    readUntil: Int,
): Set<Int>? {
    val keyword = query.trim().lowercase()
    if (keyword.isEmpty() && !unreadOnly) return null
    val hits = mutableSetOf<Int>()
    detail.episodes.forEachIndexed { index, episode ->
        if (unreadOnly && index < readUntil) return@forEachIndexed
        if (keyword.isNotEmpty() && !episode.title.lowercase().contains(keyword)) return@forEachIndexed
        hits += index
    }
    return hits
}

/** 目录筛选条：话数够多才出现，短篇没必要占位置。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CatalogFilterBar(
    total: Int,
    query: String,
    onQueryChange: (String) -> Unit,
    unreadOnly: Boolean,
    onToggleUnreadOnly: () -> Unit,
    showUnreadChip: Boolean,
    unreadCount: Int,
    noHit: Boolean,
) {
    val focusManager = LocalFocusManager.current
    Column {
        // 目录页固定区同样只占一行 40dp，话数多的时候列表才够滚
        KakuyomuCompactSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = stringResource(R.string.kakuyomu_catalog_filter_hint, total),
            onSubmit = { focusManager.clearFocus() },
            onClear = { onQueryChange("") },
        )
        if (showUnreadChip || noHit) {
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // 读到一半再翻目录，已读那一大段没必要占屏
                if (showUnreadChip) {
                    CatalogFilterChip(
                        label = stringResource(R.string.kakuyomu_catalog_unread_chip, unreadCount),
                        selected = unreadOnly,
                        onClick = onToggleUnreadOnly,
                    )
                }
            }
        }
        if (noHit) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when {
                    query.isBlank() -> stringResource(R.string.kakuyomu_catalog_empty_all_read)
                    unreadOnly -> stringResource(R.string.kakuyomu_catalog_empty_unread)
                    else -> stringResource(R.string.kakuyomu_catalog_empty_query)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** 目录筛选用的自绘 chip，与收藏页筛选条同一套观感。 */
@Composable
private fun CatalogFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            },
        ),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** 已读话数：进度下标为 0 表示刚开第一话，夹在 0 与总话数之间。 */
internal fun computeReadUntil(detail: KakuyomuWorkDetail, progress: KakuyomuProgress?): Int {
    val total = detail.episodes.size
    val index = progress?.index ?: return 0
    if (index <= 0) return 0
    return if (index >= total) total else index
}

/** 继续阅读的下标，没有进度时从第一话开始。 */
internal fun computeResumeIndex(detail: KakuyomuWorkDetail, progress: KakuyomuProgress?): Int {
    val total = detail.episodes.size
    if (total == 0) return 0
    val index = progress?.index ?: return 0
    return index.coerceIn(0, total - 1)
}

/** 标题、宣传语、简介换成译文，其它字段保持原样；没有译文时原样返回。 */
internal fun KakuyomuWorkDetail.withHeader(header: WorkHeaderDisplay?): KakuyomuWorkDetail {
    if (header == null) return this
    return copy(
        title = header.title.ifBlank { title },
        catchphrase = header.catchphrase.ifBlank { catchphrase },
        introduction = header.introduction.ifBlank { introduction },
    )
}
