@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.Yunmeng.love.R
import com.Yunmeng.love.core.image.YunmengImageLoader
import com.Yunmeng.love.core.kakuyomu.KakuyomuContest
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestOrder
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestStatus
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestWork
import com.Yunmeng.love.core.kakuyomu.kakuyomuContestDepartmentTextOf
import com.Yunmeng.love.core.kakuyomu.kakuyomuGenreTextOf
import com.Yunmeng.love.core.kakuyomu.kakuyomuSerialStatusTextOf
import kotlinx.coroutines.launch
import androidx.compose.material3.MenuDefaults
import com.Yunmeng.love.ui.ExpressiveFilterSheet
import com.Yunmeng.love.ui.ExpressiveSectionTitle
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow
import com.Yunmeng.love.ui.ExpressiveTopMenu
import com.Yunmeng.love.ui.ExpressiveMenuSelectableItem
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveFilterIconButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator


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
                title = state.title.ifEmpty { stringResource(R.string.kakuyomu_contest_works_title) },
                onBack = onBack,
                actions = {
                        IconButton(onClick = onOpenDetail) {
                            Icon(Icons.Filled.Info, contentDescription = stringResource(R.string.kakuyomu_contest_open_detail))
                        }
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

/**
 * 赛事要项。
 *
 * 报名前真正要看的一页：件数、截止、募集部门按站点顺序摆；站点正文（奖金、资格、评选方法等）
 * 不再铺在这一页，留在站点页里看。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuContestDetailScreen(
    slug: String,
    initialTitle: String,
    closed: Boolean,
    onBack: () -> Unit,
    onOpenWorks: (slug: String, title: String, category: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuContestDetailViewModel = viewModel(
        key = "contest-detail-$slug",
        factory = KakuyomuContestDetailViewModelFactory(
            slug = slug,
            initialTitle = initialTitle,
            closed = closed,
        ),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier.fillMaxSize(),
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.kakuyomu_contest_detail_title),
                onBack = onBack,
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val detail = state.detail
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    when {
                        state.loading -> item(key = "loading") { LoadingRow() }
                        detail == null -> item(key = "error") {
                            ErrorRow(
                                message = state.error.ifEmpty { stringResource(R.string.kakuyomu_contest_detail_failed) },
                                onRetry = viewModel::retry,
                            )
                        }
                        else -> {
                            item(key = "head") {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    if (detail.coverUrl.isNotEmpty()) {
                                        ContestPoster(url = detail.coverUrl)
                                        Spacer(Modifier.height(12.dp))
                                    }
                                    Text(
                                        text = detail.title.ifEmpty { initialTitle },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        detail.statuses.forEach { status ->
                                            ContestStatusBadge(status)
                                            Spacer(Modifier.width(6.dp))
                                        }
                                        if (detail.hasWorkCount) {
                                            Text(
                                                text = stringResource(R.string.kakuyomu_contest_work_count, detail.workCountText),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (detail.hasDeadline) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = stringResource(R.string.kakuyomu_contest_detail_deadline, detail.deadlineLabel),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                    if (detail.hasHeadline) {
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = detail.headline,
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                    }
                                    detail.intro.forEach { line ->
                                        Spacer(Modifier.height(6.dp))
                                        Text(text = line, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            if (detail.hasDepartments) {
                                item(key = "departments-title") {
                                    Text(
                                        text = stringResource(R.string.kakuyomu_contest_detail_departments),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    )
                                }
                                item(key = "departments-hint") {
                                    Text(
                                        text = stringResource(R.string.kakuyomu_contest_detail_department_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                                items(detail.departments, key = { "dept-${it.number}" }) { department ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clickable { onOpenWorks(detail.slug, detail.title, department.number) }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = department.name,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                                if (department.description.isNotEmpty()) {
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        text = department.description,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
