@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
                        IconButton(onClick = viewModel::refresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.kakuyomu_contest_retry))
                        }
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
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(bottom = 88.dp),
                ) {
                    item(key = "open-header") {
                        SectionHeaderRow(
                            title = stringResource(R.string.kakuyomu_contest_open_title),
                            count = stringResource(
                                R.string.kakuyomu_contest_section_matched,
                                state.openMatched,
                                state.open.size,
                            ),
                        )
                    }
                    when {
                        state.openLoading -> item(key = "open-loading") { LoadingRow() }
                        state.openError.isNotEmpty() -> item(key = "open-error") {
                            ErrorRow(message = state.openError, onRetry = viewModel::retryOpen)
                        }
                        state.openEmpty -> item(key = "open-empty") {
                            EmptyRow(
                                title = if (state.keywordActive) {
                                    stringResource(R.string.kakuyomu_contest_empty_keyword)
                                } else {
                                    stringResource(R.string.kakuyomu_contest_empty_open)
                                },
                                hint = if (state.keywordActive) {
                                    stringResource(R.string.kakuyomu_contest_empty_keyword_hint)
                                } else {
                                    ""
                                },
                            )
                        }
                        else -> items(state.visibleOpen, key = { "open-${it.slug}" }) { contest ->
                            ContestCard(
                                contest = contest,
                                onOpenWorks = { onOpenWorks(contest.slug, contest.title, contest.closed) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                    }

                    item(key = "closed-header") {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        SectionHeaderRow(
                            title = if (state.year == 0) {
                                stringResource(R.string.kakuyomu_contest_closed_title)
                            } else {
                                stringResource(R.string.kakuyomu_contest_closed_title) + " ・ " +
                                    stringResource(R.string.kakuyomu_contest_year_header, state.year.toString())
                            },
                            count = stringResource(
                                R.string.kakuyomu_contest_section_matched,
                                state.closedMatched,
                                state.closed.size,
                            ),
                        )
                    }
                    when {
                        state.closedLoading -> item(key = "closed-loading") { LoadingRow() }
                        state.closedError.isNotEmpty() -> item(key = "closed-error") {
                            ErrorRow(message = state.closedError, onRetry = viewModel::retryClosed)
                        }
                        state.closedEmpty -> item(key = "closed-empty") {
                            EmptyRow(
                                title = when {
                                    state.keywordActive -> stringResource(R.string.kakuyomu_contest_empty_keyword)
                                    state.year != 0 -> stringResource(R.string.kakuyomu_contest_empty_year)
                                    else -> stringResource(R.string.kakuyomu_contest_empty_closed)
                                },
                                hint = "",
                            )
                        }
                        else -> state.closedGroups.forEach { group ->
                            val collapsed = state.isCollapsed(group.year)
                            item(key = "group-${group.year}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.toggleYearGroup(group.year) }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.kakuyomu_contest_year_header, group.year),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.kakuyomu_contest_section_matched, group.contests.size, group.contests.size),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = if (collapsed) "＋" else "－",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (!collapsed) {
                                items(group.contests, key = { "closed-${it.slug}" }) { contest ->
                                    ContestCard(
                                        contest = contest,
                                        onOpenWorks = { onOpenWorks(contest.slug, contest.title, true) },
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }

                    item(key = "closed-footer") {
                        ClosedFooter(
                            hasNext = state.closedHasNext,
                            loading = state.closedLoadingMore,
                            loaded = state.closed.size,
                            error = state.closedMoreError,
                            onLoadMore = viewModel::loadMoreClosed,
                        )
                    }
                }
            }
        }
    }
}

/** 结果公布页脚：站点没有给总数，只说要不要继续，别说「还剩几场」。 */
@Composable
private fun ClosedFooter(
    hasNext: Boolean,
    loading: Boolean,
    loaded: Int,
    error: String,
    onLoadMore: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (error.isNotEmpty()) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(4.dp))
        }
        when {
            loading -> CircularProgressIndicator(modifier = Modifier.size(22.dp))
            hasNext -> TextButton(onClick = onLoadMore) {
                Text(stringResource(R.string.kakuyomu_contest_load_more))
            }
            loaded > 0 -> Text(
                text = stringResource(R.string.kakuyomu_contest_load_all, loaded),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
