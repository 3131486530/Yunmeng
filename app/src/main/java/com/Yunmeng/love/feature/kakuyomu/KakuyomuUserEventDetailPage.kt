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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.core.translate.AutoTranslate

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
    val detail = state.detail
    val eventId = detail?.id.orEmpty()
    val revision = AutoTranslate.revision.intValue
    val descriptionText = remember(detail, revision) {
        userEventBodyText(eventId, "desc", detail?.description.orEmpty())
    }
    val howToApplyText = remember(detail, revision) {
        userEventBodyText(eventId, "how", detail?.howToApply.orEmpty())
    }
    val noticeTexts = remember(detail, revision) {
        detail?.notices.orEmpty().mapIndexed { index, notice ->
            userEventBodyText(eventId, "notice$index", notice)
        }
    }
    // 标题与状态单独提到批首：进详情第一眼就是这两条，排在几十条参加作品后面会显得最慢
    val eventTitleTexts = userEventDetailCardTexts(state.event, emptyList())
    CardTextTranslator(
        (eventTitleTexts + userEventHeadTexts(state.detail) +
            userEventDetailCardTexts(null, state.works)).distinctBy { it.first },
        priorityCount = eventTitleTexts.size,
    )
    // 企划内容（说明整段）单独一小批先发：和参加方法、注意事项混在同一个请求里时，
    // 这一整批要一起等模型回，看着就是「其它都翻完了，企划内容还在排队」
    val descriptionTexts = userEventBodyTexts(detail).filter { it.first == userEventBodyKey(eventId, "desc") }
    BodyTextTranslator(descriptionTexts)
    BodyTextTranslator(userEventBodyTexts(detail).filterNot { it.first in descriptionTexts.map { item -> item.first } })

    // 列表页已经翻过摘要，正文整段还没到时先用摘要译文顶着，别让用户盯着日文原文等
    val briefFallback = remember(eventId, revision) {
        // 短文本通道里存的是列表那次翻的摘要；正文通道还没落库时先拿它占位
        AutoTranslate.shortText(userEventBriefKey(eventId), "")
    }
    val descriptionShown = if (descriptionText == detail?.description.orEmpty() && briefFallback.isNotEmpty()) {
        briefFallback
    } else {
        descriptionText
    }

    // 顶部工具栏的企划标题和卡片标题共用同一个键：进页面时先出原文，译文落库就换字
    val headerEventTitle = rememberCardText(
        key = userEventTitleKey(state.event?.id ?: id),
        source = state.event?.title?.takeIf { it.isNotBlank() } ?: state.title,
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
                title = headerEventTitle.ifEmpty {
                    stringResource(R.string.kakuyomu_user_event_list_title)
                },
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
                        val description = descriptionShown
                        if (description.isNotEmpty()) {
                            item {
                                UserEventTextSection(
                                    title = stringResource(R.string.kakuyomu_user_event_detail_description),
                                    body = description,
                                )
                            }
                        }
                        val howToApply = howToApplyText
                        if (howToApply.isNotEmpty()) {
                            item {
                                UserEventTextSection(
                                    title = stringResource(R.string.kakuyomu_user_event_detail_how_to_apply),
                                    body = howToApply,
                                )
                            }
                        }
                        if (noticeTexts.isNotEmpty()) {
                            item {
                                UserEventNoticesSection(
                                    title = stringResource(R.string.kakuyomu_user_event_detail_notices),
                                    notices = noticeTexts,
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
