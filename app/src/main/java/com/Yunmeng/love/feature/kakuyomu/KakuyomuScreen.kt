package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuRankingGenre
import com.Yunmeng.love.core.kakuyomu.KakuyomuRankingLength
import com.Yunmeng.love.core.kakuyomu.KakuyomuRankingPeriod
import com.Yunmeng.love.core.kakuyomu.KakuyomuSearchOrder
import com.Yunmeng.love.core.kakuyomu.KakuyomuWork
import com.Yunmeng.love.core.kakuyomu.kakuyomuGenreLabelOf
import java.time.Instant
import java.time.ZoneId

/**
 * 轻小说首页：搜索、筛选、最近搜索、只看未读与滚动续页。
 *
 * 搜索框固定在标题下方，筛选条跟着列表滚，与旧版 KakuyomuPage 的层次一致；
 * 关键词为空看榜单，有关键词看搜索结果，两边的筛选条按模式切换。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuScreen(
    modifier: Modifier = Modifier,
    onOpenWork: (KakuyomuWork) -> Unit = {},
    onOpenFavorites: () -> Unit = {},
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: KakuyomuViewModel = viewModel(
        factory = kakuyomuViewModelFactory(store = application.container.kakuyomuLocal),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshReadIds()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.kakuyomu_title)) },
                actions = {
                    IconButton(onClick = onOpenFavorites) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(R.string.kakuyomu_favorites_title),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            KakuyomuSearchField(
                keyword = state.keyword,
                onSearch = viewModel::submitSearch,
                onClear = viewModel::clearSearch,
            )
            if (!state.searching && state.history.isNotEmpty()) {
                SearchHistoryRow(
                    history = state.history,
                    onPick = viewModel::submitSearch,
                    onForget = viewModel::forgetKeyword,
                    onClearAll = viewModel::clearHistory,
                )
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when {
                    state.initialLoading -> LoadingBlock()
                    state.failed -> FailureBlock(onRetry = viewModel::refresh)
                    else -> FeedList(
                        state = state,
                        onOpenWork = onOpenWork,
                        onOpenFavorites = onOpenFavorites,
                        onRefresh = viewModel::refresh,
                        onLoadMore = viewModel::loadMore,
                        onGenre = viewModel::setGenre,
                        onPeriod = viewModel::setPeriod,
                        onLength = viewModel::setLength,
                        onOrder = viewModel::setOrder,
                        onToggleHideRead = viewModel::toggleHideRead,
                    )
                }
            }
        }
    }
}

@Composable
private fun KakuyomuSearchField(
    keyword: String,
    onSearch: (String) -> Unit,
    onClear: () -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(keyword) }
    LaunchedEffect(keyword) { draft = keyword }

    OutlinedTextField(
        value = draft,
        onValueChange = { draft = it },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        singleLine = true,
        placeholder = { Text(stringResource(R.string.kakuyomu_search_hint)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (draft.isNotEmpty()) {
                IconButton(onClick = { draft = ""; onClear() }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.kakuyomu_search_clear))
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch(draft) }),
    )
}

/** 最近搜索：点词回填并重新搜索，长按删除单条，右侧一键清空。 */
@Composable
private fun SearchHistoryRow(
    history: List<String>,
    onPick: (String) -> Unit,
    onForget: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.kakuyomu_search_history),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onClearAll) {
                Text(stringResource(R.string.kakuyomu_search_history_clear))
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            history.forEach { word ->
                AssistChip(
                    onClick = { onPick(word) },
                    label = { Text(word, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.kakuyomu_search_history_clear),
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onForget(word) },
                        )
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedList(
    state: KakuyomuUiState,
    onOpenWork: (KakuyomuWork) -> Unit,
    onOpenFavorites: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onGenre: (KakuyomuRankingGenre) -> Unit,
    onPeriod: (KakuyomuRankingPeriod) -> Unit,
    onLength: (KakuyomuRankingLength) -> Unit,
    onOrder: (KakuyomuSearchOrder) -> Unit,
    onToggleHideRead: () -> Unit,
) {
    val listState = rememberLazyListState()
    val reachedEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(reachedEnd) {
        if (reachedEnd) onLoadMore()
    }

    PullToRefreshBox(
        isRefreshing = state.loading && state.works.isNotEmpty(),
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            item { FavoriteEntryCard(onClick = onOpenFavorites) }
            item {
                FilterBar(
                    state = state,
                    onGenre = onGenre,
                    onPeriod = onPeriod,
                    onLength = onLength,
                    onOrder = onOrder,
                    onToggleHideRead = onToggleHideRead,
                )
            }
            item {
                Text(
                    text = if (state.searching) {
                        stringResource(R.string.kakuyomu_search_result_title)
                    } else {
                        stringResource(R.string.kakuyomu_rank_title, state.genre.label, state.period.label)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items(items = state.visible, key = { it.id }) { work ->
                RankRow(work = work, read = work.id in state.readWorkIds, onClick = { onOpenWork(work) })
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 68.dp)
                        .height(0.5.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }
            item {
                ListFooter(
                    state = state,
                    onRetry = onRefresh,
                    onToggleHideRead = onToggleHideRead,
                )
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun FilterBar(
    state: KakuyomuUiState,
    onGenre: (KakuyomuRankingGenre) -> Unit,
    onPeriod: (KakuyomuRankingPeriod) -> Unit,
    onLength: (KakuyomuRankingLength) -> Unit,
    onOrder: (KakuyomuSearchOrder) -> Unit,
    onToggleHideRead: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterMenuChip(
            title = stringResource(R.string.kakuyomu_filter_genre),
            current = state.genre.label,
            options = KakuyomuRankingGenre.entries.map { genre -> genre.label to { onGenre(genre) } },
        )
        FilterMenuChip(
            title = stringResource(R.string.kakuyomu_filter_period),
            current = state.period.label,
            options = KakuyomuRankingPeriod.entries.map { period -> period.label to { onPeriod(period) } },
        )
        if (state.searching) {
            FilterMenuChip(
                title = stringResource(R.string.kakuyomu_filter_order),
                current = state.order.label,
                options = KakuyomuSearchOrder.entries.map { order -> order.label to { onOrder(order) } },
            )
        } else {
            FilterMenuChip(
                title = stringResource(R.string.kakuyomu_filter_length),
                current = state.length.label,
                options = KakuyomuRankingLength.entries.map { length -> length.label to { onLength(length) } },
            )
        }
        FilterChip(
            selected = state.hideRead,
            onClick = onToggleHideRead,
            label = { Text(stringResource(R.string.kakuyomu_hide_read)) },
        )
    }
}

@Composable
private fun FilterMenuChip(
    title: String,
    current: String,
    options: List<Pair<String, () -> Unit>>,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(stringResource(R.string.kakuyomu_filter_value, title, current)) },
            trailingIcon = {
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
            },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        expanded = false
                        action()
                    },
                )
            }
        }
    }
}

@Composable
private fun ListFooter(
    state: KakuyomuUiState,
    onRetry: () -> Unit,
    onToggleHideRead: () -> Unit,
) {
    val hint = when {
        state.loadingMore -> stringResource(R.string.kakuyomu_filling)
        state.hideRead && state.filteredAll && state.hasNextPage -> stringResource(R.string.kakuyomu_filling)
        state.hideRead && state.filteredAll -> stringResource(R.string.kakuyomu_filtered_all)
        state.works.isEmpty() && state.searching -> stringResource(R.string.kakuyomu_search_empty)
        state.works.isEmpty() -> stringResource(R.string.kakuyomu_rank_empty)
        state.error != null -> state.error.orEmpty()
        !state.hasNextPage -> stringResource(R.string.kakuyomu_no_more)
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (state.loadingMore) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (state.hideRead && state.filteredAll) {
            TextButton(onClick = onToggleHideRead) {
                Text(stringResource(R.string.kakuyomu_hide_read))
            }
        }
        if (state.error != null && state.works.isNotEmpty()) {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.kakuyomu_retry))
            }
        }
    }
}

@Composable
private fun LoadingBlock() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(modifier = Modifier.height(16.dp))
        Text(stringResource(R.string.kakuyomu_loading))
    }
}

@Composable
private fun FailureBlock(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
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
        Text(stringResource(R.string.kakuyomu_failed), style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        IconButton(onClick = onRetry) {
            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.kakuyomu_retry))
        }
        Text(stringResource(R.string.kakuyomu_retry), style = MaterialTheme.typography.labelLarge)
    }
}

/** 一行作品：名次、标题、作者与题材、更新日期，右侧已读标记。 */
@Composable
fun RankRow(work: KakuyomuWork, read: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = if (work.rank > 0) work.rank.toString() else "·",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (work.rank in 1..3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(36.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = work.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOf(
                work.author,
                kakuyomuGenreLabelOf(work.genre),
                work.serialStatusLabel,
            ).filter { it.isNotBlank() }.joinToString(separator = " · ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val episodeMeta = if (work.episodeCount > 0) {
                stringResource(R.string.kakuyomu_episode_meta, work.episodeCount, work.characterCount)
            } else {
                ""
            }
            val updatedMeta = updatedDay(work.updatedAt)
                ?.let { day -> stringResource(R.string.kakuyomu_updated_prefix, day) }
                .orEmpty()
            val detail = listOf(episodeMeta, updatedMeta)
                .filter { it.isNotEmpty() }
                .joinToString(separator = " · ")
            if (detail.isNotEmpty()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (read) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.kakuyomu_read_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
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

/** 收藏入口：有收藏时顺带说最近收藏了哪本。 */
@Composable
fun FavoriteEntryCard(onClick: () -> Unit) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val favorites by application.container.kakuyomuLocal.favoritesFlow()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val latest = favorites.maxByOrNull { it.savedAt }
    val subtitle = when {
        favorites.isEmpty() -> stringResource(R.string.kakuyomu_entry_empty)
        latest == null -> stringResource(R.string.kakuyomu_entry_count, favorites.size)
        else -> stringResource(R.string.kakuyomu_entry_latest, favorites.size, displayTitleOf(latest))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.kakuyomu_favorites_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/** 站点时间转「月/日」；认不出来就不显示。 */
private fun updatedDay(raw: String?): String? {
    val millis = parseKakuyomuTimestamp(raw) ?: return null
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return "${date.monthValue}/${date.dayOfMonth}"
}