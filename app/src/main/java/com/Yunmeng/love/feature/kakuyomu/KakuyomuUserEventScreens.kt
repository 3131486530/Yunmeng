@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEvent
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEventWork
import com.Yunmeng.love.core.kakuyomu.kakuyomuGenreTextOf
import com.Yunmeng.love.core.kakuyomu.kakuyomuSerialStatusTextOf
import kotlinx.coroutines.launch
import androidx.compose.material3.MenuDefaults
import com.Yunmeng.love.ui.ExpressiveFilterSheet
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow
import com.Yunmeng.love.ui.ExpressiveTopMenu
import com.Yunmeng.love.ui.ExpressiveMenuSelectableItem
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveFilterIconButton
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator



/** 卡片上企划说明最多两行，长说明留给详情页。 */
private const val EVENT_DESCRIPTION_LINES = 2
private const val WORK_INTRODUCTION_LINES = 2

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

/** 首页入口卡：与赛事入口同一种卡片语言，图标换成喇叭，表示用户自己办的企划。 */
@Composable
fun UserEventEntryCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Campaign,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(6.dp).size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.kakuyomu_user_event_list_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.kakuyomu_user_event_list_entry_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 企划卡片：标题、状态、件数、截止与说明摘要，点整张卡进详情。 */
@Composable
private fun UserEventCard(event: KakuyomuUserEvent, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (event.hasStatusLabel) {
                    Spacer(Modifier.width(8.dp))
                    UserEventStatusBadge(label = event.statusLabel, ended = event.ended)
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (event.hasWorkCount) {
                    Text(
                        text = stringResource(
                            R.string.kakuyomu_user_event_work_count,
                            event.workCount.toString(),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (event.hasDeadline) {
                    Text(
                        text = stringResource(
                            R.string.kakuyomu_user_event_deadline,
                            event.deadlineNote,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (event.hasDescription) {
                Text(
                    text = event.briefDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = EVENT_DESCRIPTION_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 详情头部：标题、状态、主办、作成时间、件数与截止。 */
@Composable
private fun UserEventHeadCard(
    event: KakuyomuUserEvent?,
    organizerName: String,
    createdNote: String,
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = event?.title.orEmpty(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (event != null && event.hasStatusLabel) {
                    UserEventStatusBadge(label = event.statusLabel, ended = event.ended)
                }
                if (event != null && event.hasWorkCount) {
                    Text(
                        text = stringResource(
                            R.string.kakuyomu_user_event_work_count,
                            event.workCount.toString(),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (organizerName.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.kakuyomu_user_event_detail_organizer, organizerName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (event != null && event.hasDeadline) {
                Text(
                    text = stringResource(R.string.kakuyomu_user_event_deadline, event.deadlineNote),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (createdNote.isNotEmpty()) {
                Text(
                    text = createdNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 参加作品卡片：标题、作者、题材与状态、集数字数、简介两行。 */
@Composable
private fun UserEventWorkCard(work: KakuyomuUserEventWork, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = work.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildList {
                if (work.hasAuthor) add(work.authorName)
                if (work.genreLabel.isNotEmpty()) add(kakuyomuGenreTextOf(work.genreLabel))
                if (work.serialStatusLabel.isNotEmpty()) add(kakuyomuSerialStatusTextOf(work.serialStatusLabel))
                if (work.episodeCount > 0) {
                    add(stringResource(R.string.kakuyomu_user_event_work_episodes, work.episodeCount.toString()))
                }
                if (work.reviewPoints.isNotEmpty()) add(work.reviewPoints)
            }
            if (meta.isNotEmpty()) {
                Text(
                    text = meta.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (work.hasIntroduction) {
                Text(
                    text = work.briefIntroduction,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = WORK_INTRODUCTION_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 状态徽章：開催中用强调色，終了用中性底，避免已结束的企划抢眼。 */
@Composable
private fun UserEventStatusBadge(label: String, ended: Boolean) {
    Surface(
        color = if (ended) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        shape = RoundedCornerShape(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (ended) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun UserEventTextSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        UserEventSectionTitle(title = title)
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun UserEventNoticesSection(title: String, notices: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        UserEventSectionTitle(title = title)
        notices.forEach { notice ->
            Text(
                text = "· $notice",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UserEventSectionTitle(title: String, trailing: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (trailing.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 页脚：还有下一页就给按钮，翻页失败只在页脚说明，已经看到的企划不消失。 */
@Composable
private fun UserEventClosedFooter(
    hasNext: Boolean,
    loadingMore: Boolean,
    error: String,
    total: Int,
    loaded: Int,
    onLoadMore: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (error.isNotEmpty()) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        when {
            loadingMore -> CircularProgressIndicator(modifier = Modifier.size(20.dp))
            hasNext -> TextButton(onClick = onLoadMore) {
                Text(stringResource(R.string.kakuyomu_user_event_load_more))
            }
            total > 0 -> Text(
                text = stringResource(
                    R.string.kakuyomu_user_event_section_matched,
                    loaded.toString(),
                    total.toString(),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UserEventSearchField(
    keyword: String,
    onKeywordChange: (String) -> Unit,
    onClear: () -> Unit,
) {
    // 与首页、赛事页同款 40dp 紧凑搜索框，固定区别再被吃掉一行高度
    KakuyomuCompactSearchField(
        value = keyword,
        onValueChange = onKeywordChange,
        placeholder = stringResource(R.string.kakuyomu_user_event_search_hint),
        onClear = onClear,
    )
}

@Composable
private fun UserEventLoadingRow() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        LoadingIndicator()
    }
}

@Composable
private fun UserEventErrorRow(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.kakuyomu_user_event_retry))
        }
    }
}

@Composable
private fun UserEventEmptyRow(title: String, hint: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (hint.isNotEmpty()) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 顶栏状态筛选：点击后在顶部工具栏下方展开状态弹窗。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UserEventTabFilter(
    tab: KakuyomuUserEventTab,
    onTab: (KakuyomuUserEventTab) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExpressiveFilterIconButton(
        onClick = { expanded = true },
        contentDescription = stringResource(R.string.kakuyomu_filter_tab),
    )
    ExpressiveFilterSheet(
        visible = expanded,
        title = stringResource(R.string.kakuyomu_filter_tab),
        onDismissRequest = { expanded = false },
    ) {
        KakuyomuUserEventTab.entries.forEach { item ->
            ExpressiveSheetChoiceRow(
                label = stringResource(userEventTabLabelRes(item)),
                selected = tab == item,
                onClick = {
                    expanded = false
                    onTab(item)
                },
            )
        }
    }
}

/** 活动状态文案键。 */
private fun userEventTabLabelRes(tab: KakuyomuUserEventTab): Int = when (tab) {
    KakuyomuUserEventTab.Opened -> R.string.kakuyomu_user_event_tab_opened
    KakuyomuUserEventTab.Closed -> R.string.kakuyomu_user_event_tab_closed
}
