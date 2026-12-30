package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R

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
