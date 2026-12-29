package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R

@Composable
internal fun LoadMoreFooter(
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
internal fun SkeletonBody(modifier: Modifier = Modifier) {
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
internal fun FailureBody(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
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
internal fun CenterHint(text: String, modifier: Modifier = Modifier) {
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
