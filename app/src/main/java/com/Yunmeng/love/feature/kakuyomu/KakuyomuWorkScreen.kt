package com.Yunmeng.love.feature.kakuyomu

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import com.Yunmeng.love.core.kakuyomu.formatKakuyomuDate

private const val INTRO_FOLD_THRESHOLD = 240
private const val INTRO_FOLDED_LINES = 8
private const val INTRO_LINE_HEIGHT = 1.7f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuWorkScreen(
    workId: String,
    initialTitle: String,
    initialRank: Int,
    onBack: () -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: KakuyomuWorkViewModel = viewModel(
        factory = kakuyomuWorkViewModelFactory(workId = workId, store = application.container.kakuyomuLocal),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val favorite by viewModel.favorite.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val favoritedHint = stringResource(R.string.kakuyomu_favorited_hint)
    val unfavoritedHint = stringResource(R.string.kakuyomu_unfavorited_hint)
    val undoLabel = stringResource(R.string.kakuyomu_undo)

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
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    val title = when (val current = state) {
                        is KakuyomuWorkUiState.Content -> current.detail.title.ifBlank { initialTitle }
                        else -> initialTitle
                    }
                    Text(
                        text = title.ifBlank { stringResource(R.string.kakuyomu_work_title) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.kakuyomu_back),
                        )
                    }
                },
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
        },
    ) { padding ->
        when (val current = state) {
            is KakuyomuWorkUiState.Loading -> LoadingState(modifier = Modifier.padding(padding))
            is KakuyomuWorkUiState.Failure -> FailureState(
                message = current.message.ifBlank { stringResource(R.string.kakuyomu_work_failed) },
                onRetry = viewModel::load,
                modifier = Modifier.padding(padding),
            )
            is KakuyomuWorkUiState.Content -> KakuyomuWorkContent(
                detail = current.detail,
                initialRank = initialRank,
                progress = progress,
                onOpenEpisode = onOpenEpisode,
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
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
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var descending by remember(detail.id) { mutableStateOf(true) }
    val rows = remember(detail, descending) { buildCatalog(detail = detail, descending = descending) }
    val readUntil = computeReadUntil(detail = detail, progress = progress)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 24.dp),
    ) {
        item(key = "header") {
            WorkHeader(
                detail = detail,
                initialRank = initialRank,
                progress = progress,
                descending = descending,
                onToggleOrder = { descending = !descending },
                onOpenEpisode = onOpenEpisode,
            )
        }
        items(items = rows, key = { row -> row.key }) { row ->
            when (row) {
                is CatalogRow.Chapter -> ChapterHeader(title = row.title)
                is CatalogRow.Episode -> EpisodeRow(
                    episode = row.episode,
                    read = row.index in 0 until readUntil,
                    onClick = { onOpenEpisode(detail.id, row.episode.id, row.episode.title) },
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
    onToggleOrder: () -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
) {
    var introExpanded by remember(detail.id) { mutableStateOf(false) }
    val resumeIndex = computeResumeIndex(detail = detail, progress = progress)
    val total = detail.episodes.size
    val readUntil = computeReadUntil(detail = detail, progress = progress)
    val hasProgress = progress != null

    Column(modifier = Modifier.padding(bottom = 4.dp)) {
        if (detail.catchphrase.isNotBlank()) {
            Text(
                text = detail.catchphrase,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        val meta = buildList {
            if (initialRank > 0) add(stringResource(R.string.kakuyomu_rank, initialRank))
            if (detail.authorName.isNotBlank()) add(detail.authorName)
            if (detail.episodeCount > 0) add(stringResource(R.string.kakuyomu_episode_count, detail.episodeCount))
            if (detail.characterCount > 0) add(stringResource(R.string.kakuyomu_char_count, detail.characterCount))
        }
        if (meta.isNotEmpty()) {
            Text(
                text = meta.joinToString(" · "),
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
                            onOpenEpisode(detail.id, first.id, first.title)
                        },
                    ) {
                        Text(text = stringResource(R.string.kakuyomu_start_from_beginning))
                    }
                }
                Button(
                    onClick = {
                        val target = detail.episodes[resumeIndex]
                        onOpenEpisode(detail.id, target.id, target.title)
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
        if (detail.tags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                detail.tags.forEach { tag ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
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
                text = if (detail.chapters.size > 1) {
                    stringResource(R.string.kakuyomu_catalog_count_multi, detail.chapters.size, total)
                } else {
                    stringResource(R.string.kakuyomu_catalog_count_single, total)
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onToggleOrder) {
                Text(
                    text = stringResource(
                        if (descending) R.string.kakuyomu_order_desc else R.string.kakuyomu_order_asc,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (hasProgress && total > 1) {
            LinearProgressIndicator(
                progress = { readUntil.toFloat() / total.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.kakuyomu_read_progress, readUntil, total),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    onClick: () -> Unit,
) {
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
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.bodyMedium,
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
private fun buildCatalog(detail: KakuyomuWorkDetail, descending: Boolean): List<CatalogRow> {
    val indexById = mutableMapOf<String, Int>()
    var running = 0
    detail.chapters.forEach { group ->
        group.episodes.forEach { episode ->
            indexById[episode.id] = running
            running += 1
        }
    }
    val groups = if (descending) detail.chapters.asReversed() else detail.chapters
    val rows = mutableListOf<CatalogRow>()
    groups.forEachIndexed { position, group ->
        val episodes = if (descending) group.episodes.asReversed() else group.episodes
        if (episodes.isEmpty()) return@forEachIndexed
        val chapterIndex = if (descending) groups.size - 1 - position else position
        if (!group.title.isNullOrBlank()) rows += CatalogRow.Chapter(title = group.title, chapterIndex = chapterIndex)
        episodes.forEach { episode ->
            rows += CatalogRow.Episode(episode = episode, index = indexById[episode.id] ?: -1)
        }
    }
    return rows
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
