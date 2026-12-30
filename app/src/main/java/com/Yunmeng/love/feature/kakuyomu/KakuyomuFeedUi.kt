@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

/** 轻小说首页榜单/搜索结果列表骨架与状态占位。 */
package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuWork
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi


/** 列表主体：加载中转圈，其余情况一律可下拉刷新。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedBody(
    state: KakuyomuUiState,
    onRefresh: () -> Unit,
    onOpenWork: (KakuyomuWork) -> Unit,
) {
    if (state.initialLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingIndicator()
        }
        return
    }
    val listState = rememberLazyListState()
    val visible = state.visible
    // 当前这一屏的标题与作者名一次批量翻完：卡片里不再逐条发请求，
    // 一屏只占一次额度，第一名也不会因为多张卡抢额度而漏翻或排在后面。
    val feedStart = listState.firstVisibleItemIndex.coerceIn(0, (visible.size - 1).coerceAtLeast(0))
    // 一屏按窗口取，不再固定 10 条：屏幕高的机器一屏超过 10 本时，多出来的几本会漏翻
    val feedWindow = translateWindow(visible, feedStart, TRANSLATE_WINDOW + 6)
    CardTextPrefetcher(workFeedCardTexts(feedWindow))
    // 简介是整段正文，单独走正文通道；和标题作者那批并行发出，不等短文本翻完
    BodyTextTranslator(workFeedIntroTexts(feedWindow))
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
            cacheWindow = LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp),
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
