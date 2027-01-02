@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.feature.editor.EditorIconButton
import com.Yunmeng.love.R
import kotlinx.coroutines.launch
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi

/** 赛事海报是横图，按 16:9 裁切，列表里不占太多高度。 */
internal const val POSTER_ASPECT = 1.78f
private const val WORK_LIST_POSTER_DP = 66

/**
 * 赛事总览。
 *
 * 两栏各自取数：进行中一栏按「还能报名 / 已在评选」排，结果公布按年份分段倒序。
 * 关键词只在本机已加载的赛事里筛，站点没有给赛事搜索参数，所以栏头写的是「命中 / 已加载」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuContestsScreen(
    onBack: () -> Unit,
    onOpenWorks: (slug: String, title: String, closed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuContestsViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // 年份只筛「结果公布」那一栏，点完直接把列表带到那一栏，否则停了在「报名中」看起来像没反应
    val closedHeaderIndex = 1 + when {
        state.openLoading || state.openError.isNotEmpty() || state.openEmpty -> 1
        else -> state.visibleOpen.size
    }
    fun pickYear(year: Int) {
        viewModel.setYear(year)
        scope.launch { listState.animateScrollToItem(closedHeaderIndex) }
    }

    var draft by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.keyword) { draft = state.keyword }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (listState.firstVisibleItemIndex > 8) {
                FloatingActionButton(onClick = { scope.launch { listState.animateScrollToItem(0) } }) {
                    Icon(Icons.Filled.VerticalAlignTop, contentDescription = null)
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.kakuyomu_contest_list_title),
                onBack = onBack,
                actions = {
                        EditorIconButton(
                            icon = Icons.Filled.Refresh,
                            label = stringResource(R.string.kakuyomu_contest_retry),
                            onClick = viewModel::refresh,
                            buttonSize = COMPACT_TOP_BAR_ROW_HEIGHT,
                        )
                        ContestYearFilter(
                            years = state.years,
                            year = state.year,
                            onPick = { pickYear(it) },
                        )
                },
            ) {
                // 搜索与年份筛选属于固定区，跟顶部一起常驻，不再随列表滚走
                ContestSearchField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        viewModel.setKeyword(it)
                    },
                    onClear = {
                        draft = ""
                        viewModel.clearKeyword()
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            // 整页赛事卡片的标题与宣传语合成一次请求，翻好的直接换字
            CardTextTranslator(
                items = contestCardTexts(
                    state = state,
                    firstVisible = rememberListFirstVisibleIndex(listState),
                    visibleKeys = rememberListVisibleKeys(listState),
                ),
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(bottom = 88.dp),
                ) {
                    contestOpenSection(
                        state = state,
                        onOpenWorks = onOpenWorks,
                        onRetry = viewModel::retryOpen,
                    )
                    contestClosedSection(
                        state = state,
                        onOpenWorks = onOpenWorks,
                        onRetry = viewModel::retryClosed,
                        onToggleYear = viewModel::toggleYearGroup,
                        onLoadMore = viewModel::loadMoreClosed,
                    )
                }
            }
        }
    }
}
