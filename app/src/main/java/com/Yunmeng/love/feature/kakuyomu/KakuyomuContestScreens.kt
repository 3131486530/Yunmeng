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
import androidx.compose.ui.platform.LocalUriHandler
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

/** 赛事海报是横图，按 16:9 裁切，列表里不占太多高度。 */
private const val POSTER_ASPECT = 1.78f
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
    onOpenDetail: (slug: String, title: String, closed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuContestsViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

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
                if (state.years.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "year-all") {
                            FilterChip(
                                selected = state.year == 0,
                                onClick = { viewModel.setYear(0) },
                                label = { Text(stringResource(R.string.kakuyomu_contest_year_all)) },
                            )
                        }
                        items(state.years, key = { "year-$it" }) { year ->
                            FilterChip(
                                selected = state.year == year,
                                onClick = { viewModel.setYear(year) },
                                label = { Text(stringResource(R.string.kakuyomu_contest_year_header, year.toString())) },
                            )
                        }
                    }
                }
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
                                onOpenDetail = { onOpenDetail(contest.slug, contest.title, contest.closed) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                    }

                    item(key = "closed-header") {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        SectionHeaderRow(
                            title = stringResource(R.string.kakuyomu_contest_closed_title),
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
                                title = if (state.keywordActive) {
                                    stringResource(R.string.kakuyomu_contest_empty_keyword)
                                } else {
                                    stringResource(R.string.kakuyomu_contest_empty_closed)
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
                                        onOpenDetail = { onOpenDetail(contest.slug, contest.title, contest.closed) },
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
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "order-weekly") {
                        FilterChip(
                            selected = state.order == KakuyomuContestOrder.Weekly,
                            onClick = { viewModel.setOrder(KakuyomuContestOrder.Weekly) },
                            label = { Text(stringResource(R.string.kakuyomu_contest_order_weekly)) },
                        )
                    }
                    item(key = "order-latest") {
                        FilterChip(
                            selected = state.order == KakuyomuContestOrder.Latest,
                            onClick = { viewModel.setOrder(KakuyomuContestOrder.Latest) },
                            label = { Text(stringResource(R.string.kakuyomu_contest_order_latest)) },
                        )
                    }
                }
                if (state.categories.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "dept-all") {
                            FilterChip(
                                selected = state.category == 0,
                                onClick = { viewModel.setCategory(0) },
                                label = { Text(stringResource(R.string.kakuyomu_contest_department_all)) },
                            )
                        }
                        items(state.categories, key = { "dept-${it.number}" }) { category ->
                            FilterChip(
                                selected = state.category == category.number,
                                onClick = { viewModel.setCategory(category.number) },
                                label = { Text(kakuyomuContestDepartmentTextOf(category.name)) },
                            )
                        }
                    }
                }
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
                            item(key = "group-${group.label}") {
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
 * 报名前真正要看的一页：件数、截止、部门、奖金、资格、评选方法都按站点分节顺序摆。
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
    // 站点报名表只在网页里有，这里给一个直达入口，避免用户找不到
    val uriHandler = LocalUriHandler.current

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
                            items(detail.sections, key = { "section-${it.title}" }) { section ->
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    Text(
                                        text = section.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    section.lines.forEach { line ->
                                        Spacer(Modifier.height(4.dp))
                                        Text(text = line, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            item(key = "open-works") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(
                                        space = 12.dp,
                                        alignment = Alignment.CenterHorizontally,
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(
                                        onClick = {
                                            uriHandler.openUri("https://kakuyomu.jp/contests/${detail.slug}")
                                        },
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (detail.closed) {
                                                    R.string.kakuyomu_contest_open_site_closed
                                                } else {
                                                    R.string.kakuyomu_contest_open_site
                                                },
                                            ),
                                        )
                                    }
                                    TextButton(onClick = { onOpenWorks(detail.slug, detail.title, 0) }) {
                                        Text(stringResource(R.string.kakuyomu_contest_open_works))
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

/** 首页入口卡：和书籍化入口同一种卡片语言，图标换成奖杯。 */
@Composable
fun ContestEntryCard(onClick: () -> Unit) {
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
                    imageVector = Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(6.dp).size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.kakuyomu_contest_list_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.kakuyomu_contest_list_entry_hint),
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

/** 赛事卡片：整宽赛事图在上，状态、件数、宣传语在下面，再给「参赛作品」「赛事要项」两个去处。 */
@Composable
private fun ContestCard(
    contest: KakuyomuContest,
    onOpenWorks: () -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.clickable(onClick = onOpenWorks).padding(12.dp)) {
            // 赛事图整宽摆上面，跟赛事要项页同一个版式；标题、赛况、宣传语都排在图片下面。
            ContestPoster(url = contest.coverUrl)
            Spacer(Modifier.height(12.dp))
            Text(
                text = contest.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                contest.statuses.forEach { status ->
                    ContestStatusBadge(status)
                    Spacer(Modifier.width(6.dp))
                }
                if (contest.hasWorkCount) {
                    Text(
                        text = stringResource(R.string.kakuyomu_contest_work_count, contest.workCountText),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (contest.closed && contest.closedLabel.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.kakuyomu_contest_closed_label, contest.closedLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (contest.hasCatchphrase) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = contest.catchphrase,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onOpenWorks) {
                    Text(stringResource(R.string.kakuyomu_contest_open_works))
                }
                TextButton(onClick = onOpenDetail) {
                    Text(stringResource(R.string.kakuyomu_contest_open_detail))
                }
            }
        }
    }
}

/** 参赛作品行：名次在最左，标题与作者逐行，宣传语只在有空间时露出两行。 */
@Composable
private fun ContestWorkCard(
    work: KakuyomuContestWork,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (work.hasFresh) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(
                        text = "NEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (work.hasRank) {
                        Text(
                            text = work.rank.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = work.titleLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                val meta = listOf(
                    work.authorName,
                    kakuyomuGenreTextOf(work.genreLabel),
                    kakuyomuSerialStatusTextOf(work.serialStatusLabel),
                    work.episodeLabel,
                    work.reviewLabel,
                    work.updatedLabel,
                ).filter { it.isNotBlank() }.joinToString(separator = " · ")
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (work.hasCatchphrase) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = work.catchphrase,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 赛场图：width 传 null 时铺满可用宽度、按原图比例整张显示；没有图或地址不合法时留灰块，卡片高度不跳。 */
@Composable
private fun ContestPoster(url: String, width: Dp? = null, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val imageLoader = remember(context) { YunmengImageLoader.get(context) }
    val target = url.trim().takeIf { it.startsWith("http://") || it.startsWith("https://") }
    // 整宽时按原图比例完整显示，不裁边、不留灰底；有定宽的海报位仍按海报比例裁切铺满。
    val sizeModifier = if (width == null) {
        Modifier
            .fillMaxWidth()
            .then(if (target == null) Modifier.aspectRatio(POSTER_ASPECT) else Modifier)
    } else {
        Modifier.width(width).aspectRatio(POSTER_ASPECT)
    }
    Box(
        modifier = modifier
            .then(sizeModifier)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.EmojiEvents,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxSize(0.34f),
        )
        if (target != null) {
            AsyncImage(
                model = target,
                imageLoader = imageLoader,
                contentDescription = null,
                modifier = if (width == null) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
                contentScale = if (width == null) ContentScale.Fit else ContentScale.Crop,
            )
        }
    }
}

/** 状态角标：报名中用第三色、评选用第二色，和站点的两个色块一个意思，但不叠在一起。 */
@Composable
private fun ContestStatusBadge(status: KakuyomuContestStatus) {
    val (label, container, content) = when (status) {
        KakuyomuContestStatus.Applying -> Triple(
            stringResource(R.string.kakuyomu_contest_status_applying),
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        KakuyomuContestStatus.Selecting -> Triple(
            stringResource(R.string.kakuyomu_contest_status_selecting),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        KakuyomuContestStatus.Announced -> Triple(
            stringResource(R.string.kakuyomu_contest_status_announced),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Surface(color = container, shape = RoundedCornerShape(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun SectionHeaderRow(title: String, count: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = count,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ContestSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 关键词只在这台机器上筛已加载的赛事，站点没有搜索参数，所以边打边筛、不发请求
    KakuyomuCompactSearchField(
        value = value,
        onValueChange = onValueChange,
        placeholder = stringResource(R.string.kakuyomu_contest_search_hint),
        onClear = onClear,
        modifier = modifier,
    )
}

@Composable
private fun LoadingRow() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun ErrorRow(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.kakuyomu_contest_retry))
        }
    }
}

@Composable
private fun EmptyRow(title: String, hint: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (hint.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
