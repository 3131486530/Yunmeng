package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue

/**
 * 自主企划（旧版的用户动态）列表。
 *
 * 两栏在同一个页面切：開催中一次给全（站点不分页），終了按页往下翻。
 * 关键词只在本机已加载的数据里筛，站点没给企划搜索参数，所以栏头写「命中 / 已加载」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuUserEventsScreen(
    onBack: () -> Unit,
    onOpenDetail: (id: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuUserEventsViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val rows = if (state.tab == KakuyomuUserEventTab.Opened) state.visibleOpened else state.visibleClosed

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.kakuyomu_user_event_list_title),
                onBack = onBack,
                actions = {
                    UserEventTabFilter(
                        tab = state.tab,
                        onTab = {
                            viewModel.setTab(it)
                            scope.launch { listState.scrollToItem(0) }
                        },
                    )
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    UserEventSearchField(
                        keyword = state.keyword,
                        onKeywordChange = viewModel::setKeyword,
                        onClear = viewModel::clearKeyword,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(
                                R.string.kakuyomu_user_event_section_matched,
                                state.matched.toString(),
                                state.loaded.toString(),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.weight(1f))
                        // 刷新入口收成紧凑样式，别让一个 48dp 的按钮白占一行
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = viewModel::refresh)
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.kakuyomu_user_event_refresh),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    state.loading -> item { UserEventLoadingRow() }

                    state.error.isNotEmpty() -> item {
                        UserEventErrorRow(
                            message = state.error,
                            onRetry = viewModel::retryCurrent,
                        )
                    }

                    state.currentEmpty -> item {
                        UserEventEmptyRow(
                            title = when {
                                state.keywordActive -> stringResource(R.string.kakuyomu_user_event_empty_keyword)
                                state.tab == KakuyomuUserEventTab.Opened ->
                                    stringResource(R.string.kakuyomu_user_event_empty_opened)
                                else -> stringResource(R.string.kakuyomu_user_event_empty_closed)
                            },
                            hint = if (state.keywordActive) {
                                stringResource(R.string.kakuyomu_user_event_empty_keyword_hint)
                            } else {
                                ""
                            },
                        )
                    }

                    else -> {
                        items(items = rows, key = { it.id }) { event ->
                            UserEventCard(
                                event = event,
                                onClick = { onOpenDetail(event.id, event.title) },
                            )
                        }
                        if (state.tab == KakuyomuUserEventTab.Closed) {
                            item {
                                UserEventClosedFooter(
                                    hasNext = state.closedHasNext,
                                    loadingMore = state.closedLoadingMore,
                                    error = state.closedMoreError,
                                    total = state.closedTotal,
                                    loaded = state.closed.size,
                                    onLoadMore = viewModel::loadMoreClosed,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 詳細页：头部给企划状态与主办，正文只放企划说明，参加作品按站点顺序列。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuUserEventDetailScreen(
    id: String,
    initialTitle: String,
    onBack: () -> Unit,
    onOpenWork: (workId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuUserEventDetailViewModel = viewModel(
        key = "user-event-detail-$id",
        factory = KakuyomuUserEventDetailViewModelFactory(id = id, initialTitle = initialTitle),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            KakuyomuCompactTopBar(
                title = state.title.ifEmpty { stringResource(R.string.kakuyomu_user_event_list_title) },
                onBack = onBack,
            )
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when {
                    state.loading -> item { UserEventLoadingRow() }

                    state.error.isNotEmpty() -> item {
                        UserEventErrorRow(message = state.error, onRetry = viewModel::retry)
                    }

                    state.isEmpty -> item {
                        UserEventEmptyRow(
                            title = stringResource(R.string.kakuyomu_user_event_detail_failed),
                            hint = "",
                        )
                    }

                    else -> {
                        item {
                            UserEventHeadCard(
                                event = state.event,
                                organizerName = state.detail?.organizerName.orEmpty(),
                                createdNote = state.detail?.createdNote.orEmpty(),
                            )
                        }
                        val description = state.detail?.description.orEmpty()
                        if (description.isNotEmpty()) {
                            item {
                                UserEventTextSection(
                                    title = stringResource(R.string.kakuyomu_user_event_detail_description),
                                    body = description,
                                )
                            }
                        }
                        val howToApply = state.detail?.howToApply.orEmpty()
                        if (howToApply.isNotEmpty()) {
                            item {
                                UserEventTextSection(
                                    title = stringResource(R.string.kakuyomu_user_event_detail_how_to_apply),
                                    body = howToApply,
                                )
                            }
                        }
                        val notices = state.detail?.notices.orEmpty()
                        if (notices.isNotEmpty()) {
                            item {
                                UserEventNoticesSection(
                                    title = stringResource(R.string.kakuyomu_user_event_detail_notices),
                                    notices = notices,
                                )
                            }
                        }
                        item {
                            UserEventSectionTitle(
                                title = stringResource(R.string.kakuyomu_user_event_detail_works),
                                trailing = stringResource(
                                    R.string.kakuyomu_user_event_detail_works_count,
                                    state.works.size.toString(),
                                ),
                            )
                        }
                        if (state.works.isEmpty()) {
                            item {
                                Text(
                                    text = stringResource(R.string.kakuyomu_user_event_detail_empty_works),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            items(items = state.works, key = { it.workId }) { work ->
                                UserEventWorkCard(
                                    work = work,
                                    onClick = { onOpenWork(work.workId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
