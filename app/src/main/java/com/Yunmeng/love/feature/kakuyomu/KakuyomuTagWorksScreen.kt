@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuWork
import com.Yunmeng.love.core.kakuyomu.kakuyomuTagTextOf
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember



/**
 * 标签作品页：从作品详情页点某个标签进来，列出站点这个标签下的作品。
 *
 * [tag] 是标签原文（日文原样），顶栏显示本地化后的文案，取不到就退回原文。
 */
@Composable
fun KakuyomuTagWorksScreen(
    tag: String,
    onBack: () -> Unit,
    onOpenWork: (workId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuTagWorksViewModel = viewModel(
        key = tag,
        factory = kakuyomuTagWorksViewModelFactory(tag = tag),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = kakuyomuTagTextOf(tag).ifBlank { tag }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = title,
                onBack = onBack,
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when (val current = state) {
                    is KakuyomuTagWorksUiState.Loading -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator()
                    }

                    is KakuyomuTagWorksUiState.Failure -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = current.message.ifBlank {
                                stringResource(R.string.kakuyomu_tag_works_failed)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = viewModel::retry) {
                            Text(text = stringResource(R.string.kakuyomu_retry))
                        }
                    }

                    is KakuyomuTagWorksUiState.Content -> TagWorksContent(
                        works = current.works,
                        hasNextPage = current.hasNextPage,
                        loadingMore = current.loadingMore,
                        moreError = current.moreError,
                        onLoadMore = viewModel::loadMore,
                        onOpenWork = onOpenWork,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                    )
                }
            }
        }
    }
}

@Composable
private fun TagWorksContent(
    works: List<KakuyomuWork>,
    hasNextPage: Boolean,
    loadingMore: Boolean,
    moreError: String,
    onLoadMore: () -> Unit,
    onOpenWork: (workId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    // 标签页以前一张卡各发一次标题请求，一屏十几张互相抢每分钟的额度；
    // 这里按当前一屏合成一批，滚到哪翻哪一屏，和其它列表页一致。
    val tagFirstVisible = rememberListFirstVisibleIndex(listState)
    CardTextPrefetcher(
        items = remember(works, tagFirstVisible) {
            workFeedCardTexts(translateWindow(works, tagFirstVisible, TRANSLATE_WINDOW + 4))
        },
    )
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        cacheWindow = LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp),
    ) {
        if (works.isEmpty()) {
            item(key = "tag-empty") {
                Box(
                    modifier = Modifier
                        .fillParentMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.kakuyomu_tag_works_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            item(key = "tag-count") {
                Text(
                    text = stringResource(R.string.kakuyomu_author_loaded, works.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(items = works, key = { work -> work.id }) { work ->
                WorkCard(
                    work = work,
                    read = false,
                    onClick = { onOpenWork(work.id) },
                )
            }
            item(key = "tag-footer") {
                TagWorksFooter(
                    hasNextPage = hasNextPage,
                    loadingMore = loadingMore,
                    moreError = moreError,
                    onLoadMore = onLoadMore,
                )
            }
        }
    }
}

/** 列表尾部：还有下一页就给按钮，正在取下一页就给转圈，到底了给一句说明。 */
@Composable
private fun TagWorksFooter(
    hasNextPage: Boolean,
    loadingMore: Boolean,
    moreError: String,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.kakuyomu_filling),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            moreError.isNotBlank() -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = moreError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onLoadMore) {
                    Text(text = stringResource(R.string.kakuyomu_retry))
                }
            }

            hasNextPage -> TextButton(onClick = onLoadMore) {
                Text(text = stringResource(R.string.kakuyomu_author_load_more))
            }

            else -> Text(
                text = stringResource(R.string.kakuyomu_author_no_more),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}