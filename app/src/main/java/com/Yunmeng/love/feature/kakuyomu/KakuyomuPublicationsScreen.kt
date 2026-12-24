package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationGenre
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationKind
import com.Yunmeng.love.core.kakuyomu.kakuyomuReleaseStateLabelOf
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuPopup
import com.Yunmeng.love.ui.ExpressiveMenuSelectableItem
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import com.Yunmeng.love.ui.ExpressiveTopMenu
import com.Yunmeng.love.ui.ExpressiveFilterIconButton



/** 封面墙列数：三列一屏能多看见几部，书名两行放得下。 */
private const val WALL_COLUMNS = 3
private const val WALL_SPACING_DP = 10

/**
 * 书籍化作品列表：按题材与介质分页翻站点，关键词、发售段、月份都在已加载的条目里筛。
 *
 * 计数行一律用站点给的 totalCount：本地只加载了几十件，不能拿来当分类总数。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuPublicationsScreen(
    onBack: () -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: KakuyomuPublicationsViewModel = viewModel(
        factory = kakuyomuPublicationsViewModelFactory(store = application.container.kakuyomuLocal),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val wall = state.view == KakuyomuPublicationView.Wall

    // 输入框内容与已生效关键词分开：敲字只改输入框，回车才在已加载条目里筛
    var draft by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.keyword) { draft = state.keyword }

    val scrolled = if (wall) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
    val showBackToTop = scrolled > 12

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (showBackToTop) {
                FloatingActionButton(
                    onClick = {
                        scope.launch {
                            if (wall) gridState.animateScrollToItem(0) else listState.animateScrollToItem(0)
                        }
                    },
                ) {
                    Icon(Icons.Filled.VerticalAlignTop, contentDescription = stringResource(R.string.kakuyomu_publication_list_back_to_top))
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.kakuyomu_publication_list_title),
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.setView(if (wall) KakuyomuPublicationView.Compact else KakuyomuPublicationView.Wall)
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = if (wall) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                            contentDescription = stringResource(
                                if (wall) R.string.kakuyomu_publication_list_view_compact else R.string.kakuyomu_publication_list_view_wall,
                            ),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = viewModel::refresh,
                        enabled = !state.refreshing && !state.loading,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    GenreKindBar(
                    genre = state.genre,
                    onGenre = viewModel::setGenre,
                    kind = state.kind,
                    onKind = viewModel::setKind,
                )
                FilterRow(
                    release = state.release,
                    onRelease = viewModel::setRelease,
                    months = state.months,
                    month = state.month,
                    onMonth = viewModel::setMonth,
                )
                },
            ) {
                SearchBlock(
                    draft = draft,
                    onDraftChange = { draft = it },
                    onSubmit = { viewModel.submitKeyword(draft) },
                    onClear = {
                        draft = ""
                        viewModel.clearKeyword()
                    },
                    history = state.history,
                    onPickHistory = {
                        draft = it
                        viewModel.submitKeyword(it)
                    },
                    onForgetHistory = viewModel::forgetKeyword,
                    onClearHistory = viewModel::clearHistory,
                )
                SummaryLine(state = state)
            }
            PublicationBody(
                state = state,
                gridState = gridState,
                listState = listState,
                onOpen = onOpenPublication,
                onLoadMore = viewModel::loadMore,
                onRetry = viewModel::retry,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 题材与介质并成一行：两行 chip 会把固定区撑高，封面墙就没地方滚了。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GenreKindBar(
    genre: KakuyomuPublicationGenre,
    onGenre: (KakuyomuPublicationGenre) -> Unit,
    kind: KakuyomuPublicationKind?,
    onKind: (KakuyomuPublicationKind?) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExpressiveFilterIconButton(
        onClick = { expanded = true },
        contentDescription = stringResource(R.string.kakuyomu_filter_genre),
        active = kind != null,
    )
    ExpressiveTopMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        FilterGroupTitle(stringResource(R.string.kakuyomu_filter_genre))
        ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
            val entries = KakuyomuPublicationGenre.entries
            entries.forEachIndexed { index, item ->
                ExpressiveMenuSelectableItem(
                    selected = genre == item,
                    onClick = { onGenre(item) },
                    text = { Text(item.label) },
                    shapes = MenuDefaults.itemShape(index, entries.size),
                )
            }
        }
        FilterGroupTitle(stringResource(R.string.kakuyomu_filter_kind))
        ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
            val total = KakuyomuPublicationKind.entries.size + 1
            ExpressiveMenuSelectableItem(
                selected = kind == null,
                onClick = { onKind(null) },
                text = { Text(stringResource(R.string.kakuyomu_publication_list_kind_all)) },
                shapes = MenuDefaults.itemShape(0, total),
            )
            KakuyomuPublicationKind.entries.forEachIndexed { index, item ->
                ExpressiveMenuSelectableItem(
                    selected = kind == item,
                    onClick = { onKind(item) },
                    text = { Text(item.label) },
                    shapes = MenuDefaults.itemShape(index + 1, total),
                )
            }
        }
    }
}

@Composable
private fun SearchBlock(
    draft: String,
    onDraftChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    history: List<String>,
    onPickHistory: (String) -> Unit,
    onForgetHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
) {
    // 历史只在敲搜索时露出来，平时收起，把高度留给下面的封面墙
    var focused by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        KakuyomuCompactSearchField(
            value = draft,
            onValueChange = onDraftChange,
            placeholder = stringResource(R.string.kakuyomu_publication_list_search_hint),
            modifier = Modifier.onFocusChanged { focused = it.isFocused || it.hasFocus },
            onSubmit = onSubmit,
            onClear = onClear,
        )
        if (focused && history.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.kakuyomu_publication_list_history_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.kakuyomu_publication_list_history_clear),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClearHistory)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listItems(history) { keyword ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.clickable { onPickHistory(keyword) },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(keyword, style = MaterialTheme.typography.labelMedium)
                            IconButton(onClick = { onForgetHistory(keyword) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterRow(
    release: KakuyomuPublicationRelease,
    onRelease: (KakuyomuPublicationRelease) -> Unit,
    months: List<String>,
    month: String,
    onMonth: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExpressiveFilterIconButton(
        onClick = { expanded = true },
        contentDescription = stringResource(R.string.kakuyomu_filter_release),
        active = month.isNotEmpty(),
    )
    ExpressiveTopMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        FilterGroupTitle(stringResource(R.string.kakuyomu_filter_release))
        ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
            val entries = KakuyomuPublicationRelease.entries
            entries.forEachIndexed { index, item ->
                ExpressiveMenuSelectableItem(
                    selected = release == item,
                    onClick = { onRelease(item) },
                    text = { Text(stringResource(releaseLabelRes(item))) },
                    shapes = MenuDefaults.itemShape(index, entries.size),
                )
            }
        }
        FilterGroupTitle(stringResource(R.string.kakuyomu_filter_month))
        ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
            val monthItemCount = months.size + 1
            ExpressiveMenuSelectableItem(
                selected = month.isEmpty(),
                onClick = {
                    expanded = false
                    onMonth("")
                },
                text = { Text(stringResource(R.string.kakuyomu_publication_list_month_all)) },
                shapes = MenuDefaults.itemShape(0, monthItemCount),
            )
            months.forEachIndexed { index, key ->
                ExpressiveMenuSelectableItem(
                    selected = month == key,
                    onClick = {
                        expanded = false
                        onMonth(key)
                    },
                    text = { Text(monthLabel(key)) },
                    shapes = MenuDefaults.itemShape(index + 1, monthItemCount),
                )
            }
        }
    }
}

/** 发布状态的文案键。 */
private fun releaseLabelRes(release: KakuyomuPublicationRelease): Int = when (release) {
    KakuyomuPublicationRelease.All -> R.string.kakuyomu_publication_list_release_all
    KakuyomuPublicationRelease.Released -> R.string.kakuyomu_publication_list_release_released
    KakuyomuPublicationRelease.Upcoming -> R.string.kakuyomu_publication_list_release_upcoming
}

/** 弹窗内分组标题：题材、介质、状态与月份各成一块。 */
@Composable
private fun FilterGroupTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, top = 8.dp),
    )
}

@Composable
private fun SummaryLine(state: KakuyomuPublicationsState) {
    val scope = state.genre.label + (state.kind?.let { "·" + it.label } ?: "")
    val tag = filterTagOf(state)
    val base = when {
        state.filtered -> stringResource(
            R.string.kakuyomu_publication_list_summary_filtered,
            tag,
            state.visible.size,
            if (state.totalCount > 0) state.totalCount else state.items.size,
        )
        state.totalCount > 0 -> stringResource(
            R.string.kakuyomu_publication_list_summary,
            scope,
            state.totalCount,
            state.items.size,
        )
        else -> stringResource(R.string.kakuyomu_publication_list_summary_empty, scope)
    }
    val hint = when (val days = state.soonestUpcomingDays) {
        null -> ""
        0 -> stringResource(R.string.kakuyomu_publication_list_hint_today)
        1 -> stringResource(R.string.kakuyomu_publication_list_hint_tomorrow)
        else -> stringResource(R.string.kakuyomu_publication_list_hint_days, days)
    }
    Text(
        text = base + hint,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
    )
}

@Composable
private fun PublicationBody(
    state: KakuyomuPublicationsState,
    gridState: LazyGridState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onOpen: (slug: String, title: String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sections = remember(state.visible) { sectionsOf(state.visible) }

    // 滑到底自动续页：只有滚动位置或列表长度真的变了才触发一次，
    // 否则「加载回来仍停在底部」会自己触发自己，预约中这类可见条目很少的分类就会无限翻页。
    // 列表长度也算进锚点：条目少到一屏装得下时首项索引恒为 0，只盯首项会让底部一直挂着没人点的按钮。
    val latest = rememberUpdatedState(state)
    val loadMoreLatest = rememberUpdatedState(onLoadMore)
    LaunchedEffect(state.view) {
        var lastAnchor: Pair<Int, Int>? = null
        val scrollInfo = {
            if (latest.value.view == KakuyomuPublicationView.Wall) {
                val info = gridState.layoutInfo
                Triple(
                    info.visibleItemsInfo.firstOrNull()?.index ?: 0,
                    info.visibleItemsInfo.lastOrNull()?.index ?: -1,
                    info.totalItemsCount,
                )
            } else {
                val info = listState.layoutInfo
                Triple(
                    info.visibleItemsInfo.firstOrNull()?.index ?: 0,
                    info.visibleItemsInfo.lastOrNull()?.index ?: -1,
                    info.totalItemsCount,
                )
            }
        }
        snapshotFlow { scrollInfo() }.collectLatest { (first, last, total) ->
            val nearEnd = last >= 0 && total > 0 && last >= total - 2
            val current = latest.value
            val anchor = first to total
            if (nearEnd && anchor != lastAnchor && current.canLoadMore && !current.loadingMore) {
                lastAnchor = anchor
                loadMoreLatest.value()
            }
        }
    }

    when {
        state.loading && state.items.isEmpty() -> SkeletonBody(modifier)
        state.error.isNotEmpty() && state.items.isEmpty() -> FailureBody(state.error, onRetry, modifier)
        state.items.isEmpty() -> CenterHint(stringResource(R.string.kakuyomu_publication_list_empty_category), modifier)
        state.visible.isEmpty() -> CenterHint(emptyFilteredHint(state), modifier)
        state.view == KakuyomuPublicationView.Wall -> LazyVerticalGrid(
            columns = GridCells.Fixed(WALL_COLUMNS),
            state = gridState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(WALL_SPACING_DP.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            sections.forEach { section ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    MonthHeader(label = monthLabel(section.key), count = section.items.size)
                }
                gridItems(section.items, key = { it.slug }) { publication ->
                    WallTile(publication = publication, onClick = { onOpen(publication.slug, publication.title) })
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                LoadMoreFooter(state = state, onLoadMore = onLoadMore, onRetry = onRetry)
            }
        }
        else -> LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        ) {
            sections.forEach { section ->
                item(key = "month_" + section.key) {
                    MonthHeader(label = monthLabel(section.key), count = section.items.size)
                }
                listItems(section.items, key = { it.slug }) { publication ->
                    CompactRow(publication = publication, onClick = { onOpen(publication.slug, publication.title) })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
            item(key = "footer") {
                LoadMoreFooter(state = state, onLoadMore = onLoadMore, onRetry = onRetry)
            }
        }
    }
}

/** 筛选标签按旧版顺序拼：介质、发售段、月份、关键词，都用「·」连。 */
@Composable
private fun filterTagOf(state: KakuyomuPublicationsState): String {
    val parts = mutableListOf<String>()
    state.kind?.let { parts.add(it.label) }
    when (state.release) {
        KakuyomuPublicationRelease.Released -> parts.add(stringResource(R.string.kakuyomu_publication_list_tag_released))
        KakuyomuPublicationRelease.Upcoming -> parts.add(stringResource(R.string.kakuyomu_publication_list_tag_upcoming))
        KakuyomuPublicationRelease.All -> Unit
    }
    if (state.month.isNotEmpty()) parts.add(monthLabel(state.month))
    if (state.keyword.isNotBlank()) {
        parts.add(stringResource(R.string.kakuyomu_publication_list_tag_keyword, state.keyword))
    }
    return parts.joinToString("·")
}

@Composable
private fun monthLabel(key: String): String {
    if (key.isEmpty()) return ""
    if (key == KakuyomuPublicationsState.MONTH_UNKNOWN) {
        return stringResource(R.string.kakuyomu_publication_list_month_unknown)
    }
    val parts = key.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull()
    val month = parts.getOrNull(1)?.toIntOrNull()
    if (year == null || month == null) return key
    return stringResource(R.string.kakuyomu_publication_list_month_option, year, month)
}

@Composable
private fun emptyFilteredHint(state: KakuyomuPublicationsState): String {
    val tag = filterTagOf(state)
    val keywordOrMonth = state.keyword.isNotBlank() || state.month.isNotEmpty()
    return when {
        keywordOrMonth -> stringResource(R.string.kakuyomu_publication_list_empty_filtered, state.items.size, tag)
        state.release == KakuyomuPublicationRelease.Released ->
            stringResource(R.string.kakuyomu_publication_list_empty_released, state.items.size)
        state.release == KakuyomuPublicationRelease.Upcoming ->
            stringResource(R.string.kakuyomu_publication_list_empty_upcoming, state.items.size)
        else -> stringResource(R.string.kakuyomu_publication_list_empty_filtered, state.items.size, tag)
    }
}

@Composable
private fun MonthHeader(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.kakuyomu_publication_list_month_count, count),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WallTile(publication: KakuyomuPublication, onClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tileWidth = maxWidth
            Box {
                KakuyomuCoverImage(
                    width = tileWidth,
                    url = publication.coverUrl,
                    contentDescription = publication.title,
                    retryable = true,
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                    contentColor = Color.White,
                    modifier = Modifier.padding(6.dp),
                ) {
                    Text(
                        text = publication.kind.label,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = publication.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (publication.authorsText.isNotBlank()) {
            Text(
                text = publication.authorsText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val releaseLabel = kakuyomuReleaseStateLabelOf(publication.releasedDate)
        if (releaseLabel.isNotEmpty()) {
            Text(
                text = releaseLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (publication.isUpcoming) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CompactRow(publication: KakuyomuPublication, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            // 小封面固定 52dp 宽，同一列的书名起点才对得齐
            KakuyomuCoverImage(
                width = 52.dp,
                cornerRadius = 4.dp,
                url = publication.coverUrl,
                contentDescription = publication.title,
                retryable = true,
            )
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                contentColor = Color.White,
                modifier = Modifier.padding(3.dp),
            ) {
                Text(
                    text = publication.kind.label,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = publication.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (publication.authorsText.isNotBlank()) {
                Text(
                    text = publication.authorsText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (publication.catchphrase.isNotBlank()) {
                Text(
                    text = publication.catchphrase,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val releaseLabel = kakuyomuReleaseStateLabelOf(publication.releasedDate)
            if (releaseLabel.isNotEmpty()) {
                Text(
                    text = releaseLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (publication.isUpcoming) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LoadMoreFooter(
    state: KakuyomuPublicationsState,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            state.loadingMore -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.kakuyomu_publication_list_footer_more), style = MaterialTheme.typography.bodySmall)
            }
            state.moreError.isNotEmpty() -> {
                Text(state.moreError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.kakuyomu_publication_list_retry)) }
            }
            state.showLoadMoreButton -> {
                // 自动续页交给列表滚动监听：这里自己发起会在「加载完仍停在底部」时反复触发，点了才翻
                TextButton(onClick = onLoadMore) {
                    Text(stringResource(R.string.kakuyomu_publication_list_footer_more))
                }
            }
            // 没有下一页就给结论，别再留一个点了没反应的按钮；
            // 筛态下筛出的都已经在列表里，也直接说清筛出几件，不摆按钮。
            state.items.isNotEmpty() -> Text(
                text = if (state.filtered) {
                    stringResource(R.string.kakuyomu_publication_list_footer_filtered, state.visible.size)
                } else {
                    stringResource(
                        R.string.kakuyomu_publication_list_footer_all,
                        if (state.totalCount > 0) state.totalCount else state.items.size,
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SkeletonBody(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(WALL_SPACING_DP.dp)) {
                repeat(WALL_COLUMNS) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(150.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(6.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun FailureBody(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = message, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onRetry) { Text(stringResource(R.string.kakuyomu_publication_list_retry)) }
    }
}

@Composable
private fun CenterHint(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** 按月切段：同一发售月连续排在一起，段头写月份与件数。 */
private data class PublicationSection(
    val key: String,
    val items: List<KakuyomuPublication>,
)

private fun sectionsOf(items: List<KakuyomuPublication>): List<PublicationSection> {
    if (items.isEmpty()) return emptyList()
    val sections = mutableListOf<PublicationSection>()
    var currentKey = KakuyomuPublicationsState.monthKeyOf(items.first())
    var bucket = mutableListOf<KakuyomuPublication>()
    items.forEach { item ->
        val key = KakuyomuPublicationsState.monthKeyOf(item)
        if (key != currentKey) {
            sections.add(PublicationSection(currentKey, bucket))
            bucket = mutableListOf()
            currentKey = key
        }
        bucket.add(item)
    }
    if (bucket.isNotEmpty()) sections.add(PublicationSection(currentKey, bucket))
    return sections
}