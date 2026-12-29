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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import com.Yunmeng.love.core.kakuyomu.formatKakuyomuDate
import com.Yunmeng.love.core.kakuyomu.kakuyomuTagTextOf
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator


private const val INTRO_FOLD_THRESHOLD = 240
private const val INTRO_FOLDED_LINES = 8
private const val INTRO_LINE_HEIGHT = 1.7f
private const val CATALOG_FILTER_THRESHOLD = 12

/** 目录自动定位时目标话在视口里的纵向位置，与旧版 ensureVisible 的 0.2 对齐 */
private const val RESUME_ALIGN_RATIO = 0.2f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuWorkScreen(
    workId: String,
    initialTitle: String,
    initialRank: Int,
    onBack: () -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
    onOpenAuthor: (screenName: String, authorName: String) -> Unit,
    onOpenTag: (tag: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: KakuyomuWorkViewModel = viewModel(
        key = workId,
        factory = kakuyomuWorkViewModelFactory(workId = workId, store = application.container.kakuyomuLocal),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val favorite by viewModel.favorite.collectAsStateWithLifecycle()
    val publications by viewModel.publications.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    // 从阅读页回到作品页时，进度是在阅读页里写进去的，必须重读本地才能把「开始阅读」换成「继续阅读」；
    // 首次进入的 ON_RESUME 交给 ViewModel 的 init，不重复读。
    var resumedOnce by remember { mutableStateOf(false) }
    DisposableEffect(viewModel, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            if (resumedOnce) {
                viewModel.refreshLocal()
            } else {
                resumedOnce = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val favoritedHint = stringResource(R.string.kakuyomu_favorited_hint)
    val unfavoritedHint = stringResource(R.string.kakuyomu_unfavorited_hint)
    val undoLabel = stringResource(R.string.kakuyomu_undo)
    // 作品页只在这里翻译一次：标题、宣传语、简介一个请求翻完，正文区与顶栏都用译文。
    val detailOfHeader = (state as? KakuyomuWorkUiState.Content)?.detail
    val translatedHeader = rememberWorkHeaderDisplay(
        workId = workId,
        title = detailOfHeader?.title.orEmpty(),
        catchphrase = detailOfHeader?.catchphrase.orEmpty(),
        introduction = detailOfHeader?.introduction.orEmpty(),
    )
    val headerTitle = translatedHeader?.title?.ifBlank { initialTitle } ?: initialTitle

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val result = snackbarHostState.showSnackbar(
                message = if (event.favorited) favoritedHint else unfavoritedHint,
                actionLabel = if (event.favorited) null else undoLabel,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoFavoriteRemoval()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = headerTitle.ifBlank { stringResource(R.string.kakuyomu_work_title) },
                onBack = onBack,
                actions = {
                        if (state is KakuyomuWorkUiState.Content) {
                            IconButton(onClick = viewModel::toggleFavorite) {
                                Icon(
                                    imageVector = if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = stringResource(
                                        if (favorite) R.string.kakuyomu_unfavorite else R.string.kakuyomu_favorite,
                                    ),
                modifier = Modifier.size(22.dp),
                                    tint = if (favorite) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                },
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when (val current = state) {
                    is KakuyomuWorkUiState.Loading -> LoadingState(modifier = Modifier.padding(padding))
                    is KakuyomuWorkUiState.Failure -> FailureState(
                        message = current.message.ifBlank { stringResource(R.string.kakuyomu_work_failed) },
                        onRetry = viewModel::load,
                        modifier = Modifier.padding(padding),
                    )
                    is KakuyomuWorkUiState.Content -> KakuyomuWorkContent(
                        detail = current.detail.withHeader(translatedHeader),
                        initialRank = initialRank,
                        progress = progress,
                        publications = publications,
                        onOpenEpisode = onOpenEpisode,
                        onOpenPublication = onOpenPublication,
                        onOpenAuthor = onOpenAuthor,
                        onOpenTag = onOpenTag,
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator()
    }
}

@Composable
private fun FailureState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(onClick = onRetry) {
            Text(text = stringResource(R.string.kakuyomu_retry))
        }
    }
}

@Composable
private fun KakuyomuWorkContent(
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

private sealed interface CatalogRow {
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
private fun buildCatalog(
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
private fun computeCatalogHits(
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
private fun CatalogFilterBar(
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
private fun computeReadUntil(detail: KakuyomuWorkDetail, progress: KakuyomuProgress?): Int {
    val total = detail.episodes.size
    val index = progress?.index ?: return 0
    if (index <= 0) return 0
    return if (index >= total) total else index
}

/** 继续阅读的下标，没有进度时从第一话开始。 */
private fun computeResumeIndex(detail: KakuyomuWorkDetail, progress: KakuyomuProgress?): Int {
    val total = detail.episodes.size
    if (total == 0) return 0
    val index = progress?.index ?: return 0
    return index.coerceIn(0, total - 1)
}

/** 标题、宣传语、简介换成译文，其它字段保持原样；没有译文时原样返回。 */
private fun KakuyomuWorkDetail.withHeader(header: WorkHeaderDisplay?): KakuyomuWorkDetail {
    if (header == null) return this
    return copy(
        title = header.title.ifBlank { title },
        catchphrase = header.catchphrase,
        introduction = header.introduction,
    )
}
