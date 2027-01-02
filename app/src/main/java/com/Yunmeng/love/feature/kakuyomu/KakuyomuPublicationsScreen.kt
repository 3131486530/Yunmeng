package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import com.Yunmeng.love.feature.editor.EditorIconButton
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationGenre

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
    /** 从书籍详情点题材行进来时带着题材，落页就切到这一栏，不用再手动选。 */
    initialGenre: KakuyomuPublicationGenre = KakuyomuPublicationGenre.All,
    /** 从书籍详情点「书系」行进来时带着书系分类 id 与名字，落页按书系筛。 */
    initialLabelId: String = "",
    initialLabelName: String = "",
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    // 书系与题材是两种不同实例，key 要带上书系，别让两个页签共用一个 ViewModel
    val viewModel: KakuyomuPublicationsViewModel = viewModel(
        key = "kakuyomu-publications-" + initialGenre.value + "-" + initialLabelId,
        factory = kakuyomuPublicationsViewModelFactory(
            store = application.container.kakuyomuLocal,
            labelId = initialLabelId,
            labelName = initialLabelName,
        ),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val wall = state.view == KakuyomuPublicationView.Wall

    // 带题材进来时先切栏；同题材已在显示就不动，避免多打一次列表请求
    LaunchedEffect(initialGenre) {
        if (initialGenre != KakuyomuPublicationGenre.All) viewModel.setGenre(initialGenre)
    }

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
                title = state.labelName.ifEmpty { state.genre.label },
                onBack = onBack,
                actions = {
                                        EditorIconButton(
                        icon = if (wall) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                        label = stringResource(
                                if (wall) R.string.kakuyomu_publication_list_view_compact else R.string.kakuyomu_publication_list_view_wall,
                            ),
                        onClick = {
                            viewModel.setView(if (wall) KakuyomuPublicationView.Compact else KakuyomuPublicationView.Wall)
                        },
                        buttonSize = COMPACT_TOP_BAR_ROW_HEIGHT,
                    )
                                        EditorIconButton(
                        icon = Icons.Filled.Refresh,
                        label = stringResource(R.string.action_refresh),
                        onClick = viewModel::refresh,
                        enabled = !state.refreshing && !state.loading,
                        buttonSize = COMPACT_TOP_BAR_ROW_HEIGHT,
                    )
                    GenreKindBar(
                        genre = state.genre,
                        onGenre = viewModel::setGenre,
                        kind = state.kind,
                        onKind = viewModel::setKind,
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
    // 只送当前这一屏的书名、发售状态与作者行：整页几百本一起排队，
    // 排在后面的几本要等一分钟一轮才轮到，看起来就像「作者没翻」。
    val listStart = rememberListFirstVisibleIndex(listState)
    val gridStart = rememberGridFirstVisibleIndex(gridState)
    val translateStart = if (state.view == KakuyomuPublicationView.Wall) gridStart else listStart
    CardTextTranslator(
        items = remember(state.visible, sections, translateStart) {
            publicationCardTexts(publicationTranslateWindow(state.visible, sections, translateStart))
        },
    )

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
