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

/** 作品详情页内容区：目录列表、作品头部与章节行。 */

private const val INTRO_FOLD_THRESHOLD = 240
private const val INTRO_FOLDED_LINES = 8
private const val INTRO_LINE_HEIGHT = 1.7f
private const val CATALOG_FILTER_THRESHOLD = 12

/** 目录自动定位时目标话在视口里的纵向位置，与旧版 ensureVisible 的 0.2 对齐 */
private const val RESUME_ALIGN_RATIO = 0.2f

@Composable
internal fun KakuyomuWorkContent(
    detail: KakuyomuWorkDetail,
    initialRank: Int,
    progress: KakuyomuProgress?,
    publications: List<KakuyomuPublication>,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
    onOpenAuthor: (screenName: String, authorName: String) -> Unit,
    onOpenTag: (tag: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var descending by remember(detail.id) { mutableStateOf(false) }
    var catalogQuery by remember(detail.id) { mutableStateOf("") }
    var unreadOnly by remember(detail.id) { mutableStateOf(false) }
    val readUntil = computeReadUntil(detail = detail, progress = progress)
    val resumeIndex = computeResumeIndex(detail = detail, progress = progress)
    val hits = remember(detail, catalogQuery, unreadOnly, readUntil) {
        computeCatalogHits(
            detail = detail,
            query = catalogQuery,
            unreadOnly = unreadOnly,
            readUntil = readUntil,
        )
    }
    val rows = remember(detail, descending, hits) {
        buildCatalog(detail = detail, descending = descending, hits = hits)
    }
    val listState = rememberLazyListState()
    // 进页面后只自动定位一次；筛选状态下不滚动，此时用户找的是标题而不是上次读到哪
    var resumeScrollDone by remember(detail.id) { mutableStateOf(false) }
    val latestRows by rememberUpdatedState(rows)
    LaunchedEffect(detail.id, resumeIndex, catalogQuery) {
        if (resumeScrollDone) return@LaunchedEffect
        if (resumeIndex <= 0) return@LaunchedEffect
        val target = resumeIndex
        if (catalogQuery.isNotBlank()) return@LaunchedEffect
        val rowIndex = latestRows.indexOfFirst { row ->
            row is CatalogRow.Episode && row.index == target
        }
        if (rowIndex < 0) return@LaunchedEffect
        // 等目录首帧量出视口高度，再把目标话放到视口上部
        val viewport = snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
        resumeScrollDone = true
        listState.scrollToItem(
            index = rowIndex + 1,
            scrollOffset = -(viewport * RESUME_ALIGN_RATIO).roundToInt(),
        )
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 32.dp),
        cacheWindow = LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp),
    ) {
        item(key = "header") {
            WorkHeader(
                detail = detail,
                initialRank = initialRank,
                progress = progress,
                descending = descending,
                resumeIndex = resumeIndex,
                catalogQuery = catalogQuery,
                onQueryChange = { catalogQuery = it },
                unreadOnly = unreadOnly,
                onToggleUnreadOnly = { unreadOnly = !unreadOnly },
                hits = hits,
                onToggleOrder = { descending = !descending },
                onOpenEpisode = onOpenEpisode,
                publications = publications,
                onOpenPublication = onOpenPublication,
                onOpenAuthor = onOpenAuthor,
                onOpenTag = onOpenTag,
            )
        }
        items(items = rows, key = { row -> row.key }) { row ->
            when (row) {
                is CatalogRow.Chapter -> ChapterHeader(title = row.title)
                is CatalogRow.Episode -> EpisodeRow(
                    episode = row.episode,
                    read = row.index in 0 until readUntil,
                    resume = progress != null && row.episode.id == progress.episodeId,
                    onClick = {
                        onOpenEpisode(
                            detail.id,
                            row.episode.id,
                            AutoTranslate.episodeTitle(row.episode.id, row.episode.title),
                        )
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkHeader(
    detail: KakuyomuWorkDetail,
    initialRank: Int,
    progress: KakuyomuProgress?,
    descending: Boolean,
    resumeIndex: Int,
    catalogQuery: String,
    onQueryChange: (String) -> Unit,
    unreadOnly: Boolean,
    onToggleUnreadOnly: () -> Unit,
    hits: Set<Int>?,
    onToggleOrder: () -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    publications: List<KakuyomuPublication>,
    onOpenPublication: (slug: String, title: String) -> Unit,
    onOpenAuthor: (screenName: String, authorName: String) -> Unit,
    onOpenTag: (tag: String) -> Unit,
) {
    var introExpanded by remember(detail.id) { mutableStateOf(false) }
    val total = detail.episodes.size
    val readUntil = computeReadUntil(detail = detail, progress = progress)
    val hasProgress = progress != null
    // 筛选时计数换成命中数，让人知道还剩几条
    val catalogCountText = when {
        hits == null -> if (detail.chapters.size > 1) {
            stringResource(R.string.kakuyomu_catalog_count_multi, detail.chapters.size, total)
        } else {
            stringResource(R.string.kakuyomu_catalog_count_single, total)
        }
        catalogQuery.isBlank() -> stringResource(R.string.kakuyomu_catalog_hits_unread, hits.size, total)
        else -> stringResource(R.string.kakuyomu_catalog_hits_query, hits.size, total)
    }

    Column(modifier = Modifier.padding(bottom = 4.dp)) {
        if (detail.catchphrase.isNotBlank()) {
            Text(
                text = detail.catchphrase,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        // 作者名可点进作者主页；取不到账号时退回纯文本，与旧版一致
        val authorScreenName = detail.authorScreenName.trim()
        val authorLinkColor = MaterialTheme.colorScheme.primary
        val meta = buildList {
            if (initialRank > 0) add(stringResource(R.string.kakuyomu_rank, initialRank) to false)
            if (detail.authorName.isNotBlank()) add(detail.authorName to authorScreenName.isNotEmpty())
            if (detail.episodeCount > 0) add(stringResource(R.string.kakuyomu_episode_count, detail.episodeCount) to false)
            if (detail.characterCount > 0) add(stringResource(R.string.kakuyomu_char_count, detail.characterCount) to false)
        }
        if (meta.isNotEmpty()) {
            val metaText = buildAnnotatedString {
                meta.forEachIndexed { index, item ->
                    if (index > 0) append(" · ")
                    if (item.second) {
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "author",
                                styles = TextLinkStyles(style = SpanStyle(color = authorLinkColor)),
                                linkInteractionListener = {
                                    onOpenAuthor(authorScreenName, detail.authorName)
                                },
                            ),
                        ) {
                            append(item.first)
                        }
                    } else {
                        append(item.first)
                    }
                }
            }
            Text(
                text = metaText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        if (!detail.updatedAt.isNullOrBlank()) {
            Text(
                text = stringResource(R.string.kakuyomu_recent_update, formatKakuyomuDate(detail.updatedAt.orEmpty())),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (total > 0) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasProgress && resumeIndex > 0) {
                    OutlinedButton(
                        onClick = {
                            val first = detail.episodes.first()
                            onOpenEpisode(
                                detail.id,
                                first.id,
                                AutoTranslate.episodeTitle(first.id, first.title),
                            )
                        },
                    ) {
                        Text(text = stringResource(R.string.kakuyomu_start_from_beginning))
                    }
                }
                Button(
                    onClick = {
                        val target = detail.episodes[resumeIndex]
                        onOpenEpisode(
                            detail.id,
                            target.id,
                            AutoTranslate.episodeTitle(target.id, target.title),
                        )
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (hasProgress) {
                            stringResource(R.string.kakuyomu_continue_reading, resumeIndex + 1)
                        } else {
                            stringResource(R.string.kakuyomu_start_reading)
                        },
                    )
                }
            }
        }
        if (detail.introduction.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            val foldable = detail.introduction.length > INTRO_FOLD_THRESHOLD
            val folded = foldable && !introExpanded
            Text(
                text = detail.introduction,
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = MaterialTheme.typography.bodyMedium.fontSize * INTRO_LINE_HEIGHT,
                maxLines = if (folded) INTRO_FOLDED_LINES else Int.MAX_VALUE,
                overflow = if (folded) TextOverflow.Ellipsis else TextOverflow.Clip,
            )
            if (foldable) {
                TextButton(onClick = { introExpanded = !introExpanded }) {
                    Text(
                        text = stringResource(
                            if (introExpanded) R.string.kakuyomu_intro_collapse else R.string.kakuyomu_intro_expand,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        // 显示本地化文案，点击跳转用站点原文（标签页路径按原文拼接才能命中）
        val tagLabels = detail.tags
            .map { raw -> raw to kakuyomuTagTextOf(raw) }
            .filter { (_, label) -> label.isNotEmpty() }
        if (tagLabels.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tagLabels.forEach { (raw, label) ->
                    Surface(
                        onClick = { onOpenTag(raw) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
        if (publications.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            KakuyomuPublicationSection(
                publications = publications,
                onOpenPublication = { publication ->
                    onOpenPublication(publication.slug, publication.title)
                },
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.kakuyomu_catalog),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = catalogCountText,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (total > 1) {
                TextButton(
                    onClick = onToggleOrder,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Icon(
                        imageVector = if (descending) {
                            Icons.Filled.ArrowDownward
                        } else {
                            Icons.Filled.ArrowUpward
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            if (descending) R.string.kakuyomu_order_desc else R.string.kakuyomu_order_asc,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (hasProgress && total > 1) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { readUntil.toFloat() / total.toFloat() },
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.kakuyomu_read_progress, readUntil, total),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (total > CATALOG_FILTER_THRESHOLD) {
            Spacer(modifier = Modifier.height(6.dp))
            CatalogFilterBar(
                total = total,
                query = catalogQuery,
                onQueryChange = onQueryChange,
                unreadOnly = unreadOnly,
                onToggleUnreadOnly = onToggleUnreadOnly,
                showUnreadChip = readUntil > 0,
                unreadCount = (total - readUntil).coerceAtLeast(0),
                noHit = hits != null && hits.isEmpty(),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun ChapterHeader(title: String) {
    Row(
        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EpisodeRow(
    episode: KakuyomuEpisode,
    read: Boolean,
    resume: Boolean,
    onClick: () -> Unit,
) {
    // 阅读模式里翻好的标题直接拿到目录用，回到目录不再看到原文。
    val revision = AutoTranslate.revision.intValue
    val title = remember(episode.id, episode.title, revision) {
        AutoTranslate.episodeTitle(episode.id, episode.title)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (read) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (read) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!episode.publishedAt.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatKakuyomuDate(episode.publishedAt.orEmpty()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (resume) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.kakuyomu_last_read_badge),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
