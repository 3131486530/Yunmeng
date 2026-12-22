package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlayArrow
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import com.Yunmeng.love.core.kakuyomu.formatKakuyomuDate

/** 目录里的一行：章节标题行，或一话的条目行。 */
private sealed interface CatalogRow {
    data class Chapter(val title: String) : CatalogRow
    data class Episode(val index: Int) : CatalogRow
}

/**
 * 作品详情页：作品信息 + 完整章节目录。
 *
 * 布局对齐旧版 kakuyomu_work_page.dart：顶部简介区（口号、元信息、最近更新、
 * 阅读入口、简介折叠、标签），下方按章节分组的目录列表，点任意一话进入正文。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuWorkScreen(
    workId: String,
    initialTitle: String,
    initialRank: Int,
    onBack: () -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: KakuyomuWorkViewModel = viewModel(factory = kakuyomuWorkViewModelFactory(workId)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = when (val current = state) {
        is KakuyomuWorkUiState.Success -> current.detail.title.ifBlank { initialTitle }
        else -> initialTitle
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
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
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (val current = state) {
                is KakuyomuWorkUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                is KakuyomuWorkUiState.Failure -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudOff,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.outline,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.kakuyomu_work_failed),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = current.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(onClick = viewModel::load) {
                            Text(stringResource(R.string.kakuyomu_retry))
                        }
                    }
                }

                is KakuyomuWorkUiState.Success -> {
                    KakuyomuWorkContent(
                        detail = current.detail,
                        initialRank = initialRank,
                        onOpenEpisode = onOpenEpisode,
                    )
                }
            }
        }
    }
}

@Composable
private fun KakuyomuWorkContent(
    detail: KakuyomuWorkDetail,
    initialRank: Int,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
) {
    var descending by rememberSaveable { mutableStateOf(false) }
    var introExpanded by rememberSaveable { mutableStateOf(false) }
    val rows = remember(detail, descending) { buildCatalog(detail, descending) }
    val openEpisode: (KakuyomuEpisode) -> Unit = { episode ->
        onOpenEpisode(detail.id, episode.id, episode.title)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 24.dp),
    ) {
        item {
            WorkHeader(
                detail = detail,
                initialRank = initialRank,
                descending = descending,
                introExpanded = introExpanded,
                onToggleIntro = { introExpanded = !introExpanded },
                onToggleOrder = { descending = !descending },
                onStartReading = { detail.episodes.firstOrNull()?.let(openEpisode) },
            )
        }
        itemsIndexed(items = rows, key = { index, row -> "${index}-${row}" }) { _, row ->
            when (row) {
                is CatalogRow.Chapter -> ChapterHeader(title = row.title)
                is CatalogRow.Episode -> {
                    val episode = detail.episodes[row.index]
                    EpisodeRow(episode = episode, onClick = { openEpisode(episode) })
                }
            }
        }
    }
}

/** 简介区：口号、元信息、最近更新、阅读入口、简介折叠、标签、目录标题。 */
@Composable
private fun WorkHeader(
    detail: KakuyomuWorkDetail,
    initialRank: Int,
    descending: Boolean,
    introExpanded: Boolean,
    onToggleIntro: () -> Unit,
    onToggleOrder: () -> Unit,
    onStartReading: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val metaStyle = MaterialTheme.typography.bodySmall
    val metaColor = scheme.onSurfaceVariant
    val updatedAt = formatKakuyomuDate(detail.updatedAt)
    val foldable = detail.introduction.length > INTRO_FOLD_THRESHOLD
    val folded = foldable && !introExpanded
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        if (detail.catchphrase.isNotEmpty()) {
            Text(
                text = detail.catchphrase,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        // 元信息：名次、作者、话数、字数，用「·」连成一行
        val meta = buildList {
            if (initialRank > 0) add(stringResource(R.string.kakuyomu_rank, initialRank))
            if (detail.authorName.isNotEmpty()) add(detail.authorName)
            add(stringResource(R.string.kakuyomu_episode_count, detail.episodeCount))
            add(stringResource(R.string.kakuyomu_char_count, detail.characterCount))
        }
        Text(
            text = meta.joinToString(separator = " · "),
            style = metaStyle,
            color = metaColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (updatedAt.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = scheme.primary,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.kakuyomu_recent_update, updatedAt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (detail.episodes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(onClick = onStartReading) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.kakuyomu_start_reading))
            }
        }
        if (detail.introduction.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = detail.introduction,
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = MaterialTheme.typography.bodyMedium.fontSize * INTRO_LINE_HEIGHT,
                maxLines = if (folded) INTRO_FOLDED_LINES else Int.MAX_VALUE,
                overflow = if (folded) TextOverflow.Ellipsis else TextOverflow.Clip,
            )
            if (foldable) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onToggleIntro) {
                        Icon(
                            imageVector = if (introExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            stringResource(
                                if (introExpanded) R.string.kakuyomu_intro_collapse
                                else R.string.kakuyomu_intro_expand,
                            ),
                        )
                    }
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
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSecondaryContainer,
                        modifier = Modifier
                            .background(scheme.secondaryContainer, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.kakuyomu_catalog),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (detail.chapters.size > 1) {
                    stringResource(
                        R.string.kakuyomu_catalog_count_multi,
                        detail.chapters.size,
                        detail.episodes.size,
                    )
                } else {
                    stringResource(R.string.kakuyomu_catalog_count_single, detail.episodes.size)
                },
                style = metaStyle,
                color = metaColor,
            )
            Spacer(modifier = Modifier.weight(1f))
            if (detail.episodes.size > 1) {
                TextButton(onClick = onToggleOrder) {
                    Icon(
                        imageVector = Icons.Filled.SwapVert,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        stringResource(
                            if (descending) R.string.kakuyomu_order_desc
                            else R.string.kakuyomu_order_asc,
                        ),
                    )
                }
            }
        }
    }
}

/** 章节标题行：左侧竖条 + 标题，与旧版一致。 */
@Composable
private fun ChapterHeader(title: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp, start = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 一话：标题与发布时间，点击进入正文。 */
@Composable
private fun EpisodeRow(episode: KakuyomuEpisode, onClick: () -> Unit) {
    val publishedAt = formatKakuyomuDate(episode.publishedAt)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (publishedAt.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = publishedAt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 目录条目：把章节标题插到该章第一话前面。
 *
 * 倒序时章节标题出现在该章最后一话之前，两种情况读起来都是「章节标题 + 该章的话」。
 */
private fun buildCatalog(detail: KakuyomuWorkDetail, descending: Boolean): List<CatalogRow> {
    val chapterOf = mutableMapOf<Int, String>()
    var cursor = 0
    detail.chapters.forEach { group ->
        group.episodes.forEach { _ ->
            group.title?.let { title -> chapterOf.putIfAbsent(cursor, title) }
            cursor++
        }
    }
    val indices = if (descending) {
        detail.episodes.indices.reversed().toList()
    } else {
        detail.episodes.indices.toList()
    }
    val rows = mutableListOf<CatalogRow>()
    var lastTitle: String? = null
    indices.forEach { index ->
        val title = chapterOf[index]
        if (title != null && title != lastTitle) {
            rows += CatalogRow.Chapter(title)
            lastTitle = title
        }
        rows += CatalogRow.Episode(index)
    }
    return rows
}

/** 简介折叠阈值：字数超过这个值才出「展开全文」，与旧版一致。 */
private const val INTRO_FOLD_THRESHOLD = 240

/** 折叠后显示的行数。 */
private const val INTRO_FOLDED_LINES = 8

/** 简介行高倍数。 */
private const val INTRO_LINE_HEIGHT = 1.7f