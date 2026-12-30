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
    // 一屏企划卡片的标题、简介、截止说明合成一次请求，和正文翻译共用每分钟限额。
    // 当前这一栏（进行中/已结束）的头几张卡单独先发一批：点进详情时企划内容得已经翻好，
    // 否则那边正文还挂着日文原文干等
    val cardTexts = userEventCardTexts(
        state = state,
        firstVisible = rememberListFirstVisibleIndex(listState),
        visibleIds = rememberListVisibleKeys(listState),
    )
    CardTextTranslator(items = cardTexts, priorityCount = LIST_PRIORITY_TEXTS)
    // 卡片上的企划内容就是详情页那段说明：列表先按正文通道翻一次，
    // 点进详情直接命中同一份译文，不会再「进去换一份新的、返回列表又变」
    BodyTextTranslator(
        items = userEventCardBodyTexts(
            state = state,
            firstVisible = rememberListFirstVisibleIndex(listState),
            visibleIds = rememberListVisibleKeys(listState),
        ),
        // 当前这栏最上面几张卡的企划内容先翻：用户正要点的就是它们
        priorityCount = 4,
    )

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

/** 列表首屏优先送翻的短文本条数：约前三张卡的标题、简介、截止说明。 */
private const val LIST_PRIORITY_TEXTS = 9
