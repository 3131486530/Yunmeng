package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.material3.MenuDefaults
import com.Yunmeng.love.ui.ExpressiveTopMenu
import com.Yunmeng.love.ui.ExpressiveMenuSwitchItem
import com.Yunmeng.love.ui.ExpressiveMenuSelectableItem
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveFilterIconButton
import com.Yunmeng.love.ui.ExpressiveMenuItemShape



/**
 * 轻小说首页：对齐旧版 KakuyomuPage 的层次。
 *
 * 标题、收藏入口、搜索框、最近搜索与筛选条都固定在顶部，只有作品列表滚动；
 * 关键词为空看榜单，有关键词看搜索结果，筛选项按模式切换成排序或题材周期篇幅。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuScreen(
    modifier: Modifier = Modifier,
    onOpenWork: (KakuyomuWork) -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    onOpenPublications: () -> Unit = {},
    onOpenContests: () -> Unit = {},
    onOpenUserEvents: () -> Unit = {},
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

    // 输入框内容与已生效关键词分开：敲字时筛选条立刻切模式，回车才真正搜
    var draft by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.keyword) { draft = state.keyword }
    val searching = draft.trim().isNotEmpty()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.kakuyomu_title),
                actions = {
                    FilterBar(
                        searching = searching,
                        genre = state.genre,
                        period = state.period,
                        length = state.length,
                        order = state.order,
                        hideRead = state.hideRead,
                        onGenre = viewModel::setGenre,
                        onPeriod = viewModel::setPeriod,
                        onLength = viewModel::setLength,
                        onOrder = viewModel::setOrder,
                        onToggleHideRead = { viewModel.toggleHideRead() },
                    )
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 8.dp),
                ) {
                    EntryShortcutRow(
                        favoriteCount = state.favorites.size,
                        onOpenPublications = onOpenPublications,
                        onOpenContests = onOpenContests,
                        onOpenUserEvents = onOpenUserEvents,
                        onOpenFavorites = onOpenFavorites,
                    )
                    Spacer(Modifier.height(10.dp))
                    KakuyomuSearchField(
                        value = draft,
                        onValueChange = { draft = it },
                        onSubmit = { viewModel.submitSearch(draft) },
                        onClear = {
                            draft = ""
                            viewModel.clearSearch()
                        },
                    )
                    if (draft.isEmpty() && state.history.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        SearchHistoryRow(
                            history = state.history,
                            onPick = { keyword ->
                                draft = keyword
                                viewModel.submitSearch(keyword)
                            },
                            onClear = { viewModel.clearHistory() },
                        )
                    }
                }
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                FeedBody(
                    state = state,
                    onRefresh = { viewModel.refresh() },
                    onOpenWork = onOpenWork,
                )
            }
        }
    }
}

/** 搜索框：圆角输入框，左侧放大镜，右侧清空与提交。 */
@Composable
private fun KakuyomuSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
) {
    // 顶部固定区已经很挤，搜索框压到 40dp，把剩下的高度留给列表
    KakuyomuCompactSearchField(
        value = value,
        onValueChange = onValueChange,
        placeholder = stringResource(R.string.kakuyomu_search_hint),
        onSubmit = onSubmit,
        onClear = onClear,
    )
}

/** 最近搜索：标题行带清除，下面是可横滚的关键词。 */
@Composable
private fun SearchHistoryRow(
    history: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.kakuyomu_search_history),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClear) {
                Text(
                    text = stringResource(R.string.kakuyomu_search_history_clear),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            history.forEach { keyword ->
                HistoryChip(keyword = keyword, onClick = { onPick(keyword) })
            }
        }
    }
}

@Composable
private fun HistoryChip(keyword: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(modifier = Modifier.padding(end = 8.dp)) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = keyword,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 筛选条：搜索模式一条排序，榜单模式题材一行、周期与篇幅一行。
 *
 * 「只看未读」是本地开关，两种模式都挂在最后一条末尾。
 */
@Composable
private fun FilterBar(
    searching: Boolean,
    genre: KakuyomuRankingGenre,
    period: KakuyomuRankingPeriod,
    length: KakuyomuRankingLength,
    order: KakuyomuSearchOrder,
    hideRead: Boolean,
    onGenre: (KakuyomuRankingGenre) -> Unit,
    onPeriod: (KakuyomuRankingPeriod) -> Unit,
    onLength: (KakuyomuRankingLength) -> Unit,
    onOrder: (KakuyomuSearchOrder) -> Unit,
    onToggleHideRead: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExpressiveFilterIconButton(
        onClick = { expanded = true },
        contentDescription = stringResource(R.string.kakuyomu_filter_tooltip),
        active = hideRead,
    )
    ExpressiveTopMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        if (searching) {
            FilterGroupTitle(stringResource(R.string.kakuyomu_filter_order))
            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                val entries = KakuyomuSearchOrder.entries
                entries.forEachIndexed { index, item ->
                    ExpressiveMenuSelectableItem(
                        selected = order == item,
                        onClick = { onOrder(item) },
                        text = { Text(item.label) },
                        shapes = MenuDefaults.itemShape(index, entries.size),
                    )
                }
            }
        } else {
            FilterGroupTitle(stringResource(R.string.kakuyomu_filter_genre))
            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                val entries = KakuyomuRankingGenre.entries
                entries.forEachIndexed { index, item ->
                    ExpressiveMenuSelectableItem(
                        selected = genre == item,
                        onClick = { onGenre(item) },
                        text = { Text(item.label) },
                        shapes = MenuDefaults.itemShape(index, entries.size),
                    )
                }
            }
            FilterGroupTitle(stringResource(R.string.kakuyomu_filter_period))
            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                val entries = KakuyomuRankingPeriod.entries
                entries.forEachIndexed { index, item ->
                    ExpressiveMenuSelectableItem(
                        selected = period == item,
                        onClick = { onPeriod(item) },
                        text = { Text(item.label) },
                        shapes = MenuDefaults.itemShape(index, entries.size),
                    )
                }
            }
            FilterGroupTitle(stringResource(R.string.kakuyomu_filter_length))
            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                val entries = KakuyomuRankingLength.entries
                entries.forEachIndexed { index, item ->
                    ExpressiveMenuSelectableItem(
                        selected = length == item,
                        onClick = { onLength(item) },
                        text = { Text(item.label) },
                        shapes = MenuDefaults.itemShape(index, entries.size),
                    )
                }
            }
        }
        ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
            ExpressiveMenuSwitchItem(
                checked = hideRead,
                onCheckedChange = { onToggleHideRead() },
                text = { Text(stringResource(R.string.kakuyomu_hide_read)) },
                shape = ExpressiveMenuItemShape(0, 1),
            )
        }
    }
}

/** 弹窗内分组标题：块与块之间靠标题区分题材、周期与篇幅。 */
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
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

@Composable
private fun FilterChipItem(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Box(modifier = Modifier.padding(end = 8.dp)) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(if (selected) colors.secondaryContainer else Color.Transparent)
                .border(
                    width = 1.dp,
                    color = if (selected) colors.secondaryContainer else colors.outline.copy(alpha = 0.4f),
                    shape = shape,
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FilterSeparator() {
    Box(modifier = Modifier.padding(end = 8.dp)) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(16.dp)
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        )
    }
}

/** 列表主体：加载中转圈，其余情况一律可下拉刷新。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedBody(
    state: KakuyomuUiState,
    onRefresh: () -> Unit,
    onOpenWork: (KakuyomuWork) -> Unit,
) {
    if (state.initialLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    val listState = rememberLazyListState()
    val visible = state.visible
    PullToRefreshBox(
        isRefreshing = state.loading && state.works.isNotEmpty(),
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val error = state.error
            when {
                error != null && state.works.isEmpty() -> item {
                    ViewportSlot {
                        MessageBlock(message = error, retryable = true, onRetry = onRefresh)
                    }
                }

                state.works.isEmpty() -> item {
                    ViewportSlot {
                        MessageBlock(
                            message = stringResource(
                                if (state.searching) R.string.kakuyomu_search_empty else R.string.kakuyomu_rank_empty,
                            ),
                            retryable = false,
                            onRetry = onRefresh,
                        )
                    }
                }

                // 只看未读把这一页全滤掉：有下一页说明还在往后找，没有就说清楚怎么恢复
                visible.isEmpty() -> item {
                    ViewportSlot {
                        MessageBlock(
                            message = stringResource(
                                if (state.hasNextPage) R.string.kakuyomu_filling else R.string.kakuyomu_filtered_all,
                            ),
                            retryable = false,
                            onRetry = onRefresh,
                        )
                    }
                }

                else -> {
                    items(items = visible, key = { it.id }) { work ->
                        WorkCard(
                            work = work,
                            read = work.id in state.readWorkIds,
                            onClick = { onOpenWork(work) },
                        )
                    }
                    item { ListFooter(loadingMore = state.loadingMore, hasNextPage = state.hasNextPage) }
                }
            }
        }
    }
}

/** 空态与错误态也撑满一屏，保证仍能下拉刷新。 */
@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.ViewportSlot(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillParentMaxHeight()
            .fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun MessageBlock(message: String, retryable: Boolean, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (retryable) {
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(onClick = onRetry) {
                Text(stringResource(R.string.kakuyomu_retry))
            }
        }
    }
}

@Composable
private fun ListFooter(loadingMore: Boolean, hasNextPage: Boolean) {
    when {
        loadingMore -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }

        hasNextPage -> Spacer(Modifier.height(16.dp))

        else -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.kakuyomu_no_more),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 榜单条目：名次、标题、状态徽标一行，元信息与简介依次往下。 */
@Composable
fun WorkCard(work: KakuyomuWork, read: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val status = work.serialStatusLabel
    val hasStatus = status.isNotBlank() && status != "状態不明" && status != "状态不明"
    val episodeMeta = if (work.episodeCount > 0) {
        stringResource(R.string.kakuyomu_episode_count, work.episodeCount)
    } else {
        ""
    }
    val characterMeta = if (work.characterCount > 0) {
        stringResource(R.string.kakuyomu_character_count, work.characterCount)
    } else {
        ""
    }
    val updatedMeta = updatedDay(work.updatedAt)
        ?.let { day -> stringResource(R.string.kakuyomu_updated_prefix, day) }
        .orEmpty()
    val meta = listOf(
        work.author,
        kakuyomuGenreLabelOf(work.genre),
        episodeMeta,
        characterMeta,
        updatedMeta,
    ).filter { it.isNotBlank() }.joinToString(separator = " · ")

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.clickable(onClick = onClick).padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                if (work.rank > 0) {
                    RankBadge(rank = work.rank)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = work.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (read) {
                    Spacer(Modifier.width(8.dp))
                    ReadBadge()
                }
                if (hasStatus) {
                    Spacer(Modifier.width(8.dp))
                    StatusBadge(label = status)
                }
            }
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (work.introduction.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = work.introduction.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 榜单名次徽标：前三名用强调色区分，其余走中性色。 */
@Composable
private fun RankBadge(rank: Int) {
    val colors = MaterialTheme.colorScheme
    val top = rank <= 3
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (top) colors.tertiaryContainer else colors.secondaryContainer,
    ) {
        Text(
            text = stringResource(R.string.kakuyomu_rank_position, rank),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (top) colors.onTertiaryContainer else colors.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** 本地有阅读进度就标一个「已读」。 */
@Composable
private fun ReadBadge() {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Text(
            text = stringResource(R.string.kakuyomu_read_badge),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** 连载状态徽标：站点状态文案固定映射配色，未知状态走中性灰。 */
@Composable
private fun StatusBadge(label: String) {
    val color = kakuyomuStatusColor(label)
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

private fun kakuyomuStatusColor(label: String): Color = when (label) {
    "連載中", "连载中" -> Color(0xFF1B7F4B)
    "完結", "完结" -> Color(0xFF1B5E9B)
    "休載中", "休载中" -> Color(0xFF9A5B00)
    "公開終了", "公开结束" -> Color(0xFF6B6B6B)
    else -> Color(0xFF7A7A7A)
}

/**
 * 首页四个入口收成一行快捷键。
 *
 * 原来四张竖排大卡占掉两百多 dp，首页列表几乎没地方滚；改成一行图标卡，
 * 入口一个不少，固定区高度砍掉四分之三。
 */
@Composable
private fun EntryShortcutRow(
    favoriteCount: Int,
    onOpenPublications: () -> Unit,
    onOpenContests: () -> Unit,
    onOpenUserEvents: () -> Unit,
    onOpenFavorites: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EntryShortcut(
            icon = Icons.Filled.Notifications,
            label = stringResource(R.string.kakuyomu_user_event_list_title),
            onClick = onOpenUserEvents,
            modifier = Modifier.weight(1f),
        )
        EntryShortcut(
            icon = Icons.Filled.EmojiEvents,
            label = stringResource(R.string.kakuyomu_contest_list_title),
            onClick = onOpenContests,
            modifier = Modifier.weight(1f),
        )
        EntryShortcut(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            label = stringResource(R.string.kakuyomu_publication_list_title),
            onClick = onOpenPublications,
            modifier = Modifier.weight(1f),
        )
        EntryShortcut(
            icon = Icons.Filled.Star,
            label = stringResource(R.string.kakuyomu_favorites_title),
            onClick = onOpenFavorites,
            badge = favoriteCount,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 单个入口：图标在上、一行标题在下，收藏入口带数量。 */
@Composable
private fun EntryShortcut(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Int = 0,
) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = if (badge > 0) "$label $badge" else label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 书籍化作品入口：站点按题材分的书籍化列表，与榜单、收藏都不是一回事。 */
@Composable
fun PublicationEntryCard(onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(8.dp).size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.kakuyomu_publication_list_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.kakuyomu_publication_list_entry_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 收藏入口：有收藏时顺带说最近收藏了哪本。 */
@Composable
fun FavoriteEntryCard(count: Int, latestTitle: String, onClick: () -> Unit) {
    val subtitle = when {
        count <= 0 -> stringResource(R.string.kakuyomu_favorites_entry_empty)
        latestTitle.isBlank() -> stringResource(R.string.kakuyomu_favorites_entry_count, count)
        else -> stringResource(R.string.kakuyomu_favorites_entry_latest, count, latestTitle)
    }
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(8.dp).size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.kakuyomu_favorites_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 站点时间转「月/日」；认不出来就不显示。 */
private fun updatedDay(raw: String?): String? {
    val millis = parseKakuyomuTimestamp(raw) ?: return null
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return "${date.monthValue}/${date.dayOfMonth}"
}
