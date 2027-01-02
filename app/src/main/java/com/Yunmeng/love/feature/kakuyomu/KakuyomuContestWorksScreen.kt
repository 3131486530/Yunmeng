@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.feature.editor.EditorIconButton
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestOrder
import com.Yunmeng.love.core.kakuyomu.kakuyomuContestDepartmentTextOf
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi

/**
 * 参赛作品榜。
 *
 * 一页 100 条、名次跨页连续：周间排名只重画名次徽标，新着順按更新日切段。
 * 部門与排序都吸在列表里，切一下就重新取第一页，旧响应回来得晚会被丢掉。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuContestWorksScreen(
    slug: String,
    initialTitle: String,
    startCategory: Int,
    onBack: () -> Unit,
    onOpenWork: (workId: String) -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuContestWorksViewModel = viewModel(
        key = "contest-works-$slug",
        factory = KakuyomuContestWorksViewModelFactory(
            slug = slug,
            initialTitle = initialTitle,
            startCategory = startCategory,
            startOrder = KakuyomuContestOrder.Weekly,
        ),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var draft by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.keyword) { draft = state.keyword }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier.fillMaxSize(),
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                // 顶栏的赛事名和赛事总览卡片同一个键：外面翻好的译名这里直接换字，不再另翻一份
                title = rememberCardText(contestTitleKey(slug), state.title)
                    .ifEmpty { stringResource(R.string.kakuyomu_contest_works_title) },
                onBack = onBack,
                actions = {
                        EditorIconButton(
                            icon = Icons.Filled.Info,
                            label = stringResource(R.string.kakuyomu_contest_open_detail),
                            onClick = onOpenDetail,
                            buttonSize = COMPACT_TOP_BAR_ROW_HEIGHT,
                        )
                        ContestWorksFilter(
                            order = state.order,
                            onOrder = { viewModel.setOrder(it) },
                            category = state.category,
                            departments = state.categories.map { it.number to it.name },
                            onCategory = { viewModel.setCategory(it) },
                        )
                },
            ) {
                // 搜索、排序与部门芯片属于固定区，跟顶部一起常驻，不再随列表滚走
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
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            // 当前这批参赛作品的作品名、奖项与宣传语合成一次请求；赛事名同批送出，
            // 从别处直接进来（榜单缓存里没有这个赛事）时顶栏也不会一直停在日文
            CardTextTranslator(
                items = listOf(contestTitleKey(slug) to state.title) +
                    contestWorkCardTexts(state.visible, rememberListFirstVisibleIndex(listState)),
                priorityCount = 1,
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    item(key = "count") {
                        Text(
                            text = if (state.categoryName.isEmpty()) {
                                stringResource(R.string.kakuyomu_contest_works_count, state.workCountText)
                            } else {
                                stringResource(R.string.kakuyomu_contest_works_count, state.workCountText) + " ・ " + kakuyomuContestDepartmentTextOf(state.categoryName)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                    when {
                        state.loading -> item(key = "loading") { LoadingRow() }
                        state.error.isNotEmpty() -> item(key = "error") {
                            ErrorRow(message = state.error, onRetry = viewModel::retry)
                        }
                        state.empty -> item(key = "empty") {
                            EmptyRow(
                                title = if (state.keywordActive) {
                                    stringResource(R.string.kakuyomu_contest_works_empty_keyword, state.works.size)
                                } else {
                                    stringResource(R.string.kakuyomu_contest_works_empty)
                                },
                                hint = "",
                            )
                        }
                        state.ranked -> items(state.visible, key = { "work-${it.workId}" }) { work ->
                            ContestWorkCard(
                                work = work,
                                onClick = { onOpenWork(work.workId) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                        else -> state.groups.forEach { group ->
                            if (group.label.isNotEmpty()) item(key = "group-${group.label}") {
                                Text(
                                    text = group.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            items(group.works, key = { "work-${it.workId}" }) { work ->
                                ContestWorkCard(
                                    work = work,
                                    onClick = { onOpenWork(work.workId) },
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    item(key = "footer") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (state.lastRank > 0) {
                                Text(
                                    text = stringResource(
                                        R.string.kakuyomu_contest_works_rank_range,
                                        state.firstRank.toString(),
                                        state.lastRank.toString(),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                            if (state.moreError.isNotEmpty()) {
                                Text(
                                    text = state.moreError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                            when {
                                state.loadingMore -> CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                state.hasNextPage -> TextButton(onClick = viewModel::loadMore) {
                                    Text(stringResource(R.string.kakuyomu_contest_works_load_more))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
