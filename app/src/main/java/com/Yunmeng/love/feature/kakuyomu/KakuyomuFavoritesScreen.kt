package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuFavorite
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import com.Yunmeng.love.ui.ExpressiveAlertDialog
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuGroupGap
import com.Yunmeng.love.ui.ExpressiveMenuItem
import com.Yunmeng.love.ui.ExpressiveMenuItemShape
import com.Yunmeng.love.ui.ExpressiveMenuPopup
import com.Yunmeng.love.ui.ExpressiveMenuSelectableItem
import com.Yunmeng.love.ui.ExpressiveMenuSwitchItem
import com.Yunmeng.love.ui.ExpressiveMenuPanel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import com.Yunmeng.love.ui.ExpressiveTopMenu





/** 左滑取消收藏的触发距离。 */
private val DismissThreshold = 96.dp

/** 有更新小圆点。 */
private val UpdateDotSize = 8.dp

/**
 * 我的收藏：本地收藏列表，与旧版一致给四种排列、只看有更新、搜索、左滑取消与撤销。
 *
 * 收藏只是本地的书签，不代表站点账号状态，所以这里不请求站点接口，只读本地存盘与本地进度。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuFavoritesScreen(
    onBack: () -> Unit,
    onOpenWork: (String) -> Unit,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: KakuyomuFavoritesViewModel = viewModel(
        factory = kakuyomuFavoritesViewModelFactory(store = application.container.kakuyomuLocal),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    // 从作品页回来时进度可能刚被写过，重新读一遍再显示；首次进入的 ON_RESUME 跳过
    var enteredOnce by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            if (enteredOnce) {
                viewModel.refresh()
            } else {
                enteredOnce = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<KakuyomuFavorite?>(null) }

    val undoLabel = stringResource(R.string.kakuyomu_undo)
    val removedTemplate = stringResource(R.string.kakuyomu_favorites_removed)
    val clearedTemplate = stringResource(R.string.kakuyomu_favorites_cleared)
    val noProgressHint = stringResource(R.string.kakuyomu_favorites_no_progress_hint)
    val sortLabels = mapOf(
        KakuyomuFavoritesSort.SavedDesc to stringResource(R.string.kakuyomu_favorites_sort_saved),
        KakuyomuFavoritesSort.UpdatedDesc to stringResource(R.string.kakuyomu_favorites_sort_updated),
        KakuyomuFavoritesSort.TitleAsc to stringResource(R.string.kakuyomu_favorites_sort_title),
        KakuyomuFavoritesSort.ReadDesc to stringResource(R.string.kakuyomu_favorites_sort_read),
    )

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is KakuyomuFavoritesEvent.Removed -> {
                    val result = snackbarHostState.showSnackbar(
                        message = removedTemplate.format(event.title),
                        actionLabel = undoLabel,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoRemoval()
                }

                is KakuyomuFavoritesEvent.Cleared ->
                    snackbarHostState.showSnackbar(clearedTemplate.format(event.count))

                KakuyomuFavoritesEvent.NoReadingHistory ->
                    snackbarHostState.showSnackbar(noProgressHint)
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.kakuyomu_favorites_title),
                onBack = onBack,
                actions = {
                        if (state.total > 0) {
                            Text(
                                text = stringResource(R.string.kakuyomu_favorites_count, state.total),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 4.dp),
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                enabled = state.total > 0,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = stringResource(R.string.kakuyomu_favorites_sort_tooltip),
                                )
                            }
                            // Expressive 菜单：排序与「只看更新」放在同一块内，清除单独一块。
                            val sortItemCount = KakuyomuFavoritesSort.entries.size
                            ExpressiveTopMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 2)) {
                                    KakuyomuFavoritesSort.entries.forEachIndexed { index, sort ->
                                        ExpressiveMenuSelectableItem(
                                            selected = state.sort == sort,
                                            onClick = {
                                                menuExpanded = false
                                                viewModel.setSort(sort)
                                            },
                                            text = { Text(sortLabels.getValue(sort)) },
                                            shapes = MenuDefaults.itemShape(index, sortItemCount),
                                        )
                                    }
                                    ExpressiveMenuSwitchItem(
                                        checked = state.onlyUpdated,
                                        onCheckedChange = {
                                            menuExpanded = false
                                            viewModel.toggleOnlyUpdated()
                                        },
                                        text = { Text(stringResource(R.string.kakuyomu_favorites_only_updated)) },
                                        shape = ExpressiveMenuItemShape(sortItemCount, sortItemCount + 1),
                                    )
                                }
                                ExpressiveMenuGroupGap()
                                ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(1, 2)) {
                                    ExpressiveMenuItem(
                                        onClick = {
                                            menuExpanded = false
                                            showClearConfirm = true
                                        },
                                        text = {
                                            Text(
                                                text = stringResource(R.string.kakuyomu_favorites_clear),
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        shape = ExpressiveMenuItemShape(0, 1),
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Delete,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                },
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (state.showSearch) {
                        // 与首页同款 40dp 紧凑搜索框，收藏列表的可滚区域不再被顶栏吃掉
                        KakuyomuCompactSearchField(
                            value = state.query,
                            onValueChange = viewModel::setQuery,
                            placeholder = stringResource(R.string.kakuyomu_favorites_search_hint),
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp),
                            onClear = { viewModel.setQuery("") },
                        )
                    }
                    SummaryRow(
                        total = state.total,
                        updates = state.updateCount,
                        onlyUpdated = state.onlyUpdated,
                        onToggleOnlyUpdated = viewModel::toggleOnlyUpdated,
                    )
                    when {
                        !state.loaded -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }

                        state.total == 0 -> EmptyState(
                            icon = Icons.Outlined.StarBorder,
                            title = stringResource(R.string.kakuyomu_favorites_empty_title),
                            description = stringResource(R.string.kakuyomu_favorites_empty_desc),
                        )

                        // 与旧版一致：先看「只看有更新」这道筛选，再落到搜索无结果
                        state.visible.isEmpty() -> {
                            if (state.onlyUpdated) {
                                FilteredEmptyState(onShowAll = { viewModel.setOnlyUpdated(false) })
                            } else {
                                EmptyState(
                                    icon = Icons.Filled.SearchOff,
                                    title = stringResource(
                                        R.string.kakuyomu_favorites_no_result,
                                        state.effectiveQuery,
                                    ),
                                    description = null,
                                )
                            }
                        }

                        else -> PullToRefreshBox(
                            isRefreshing = state.refreshing,
                            onRefresh = viewModel::refresh,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    bottom = 32.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(items = state.visible, key = { it.favorite.workId }) { entry ->
                                    Box {
                                        SwipeableFavoriteRow(
                                            onClick = { onOpenWork(entry.favorite.workId) },
                                            onLongClick = { actionTarget = entry.favorite },
                                            onSwipeRemove = { viewModel.remove(entry.favorite) },
                                        ) {
                                            FavoriteRowContent(entry = entry, onRemove = { viewModel.remove(entry.favorite) })
                                        }
                                        // 长按作品弹出的操作面板与书架「更多」菜单同属一个浮层形态，
                                        // 锚定在被长按的那一行悬浮展开，不再从底部滑出。
                                        ExpressiveMenuPanel(
                                            expanded = actionTarget?.workId == entry.favorite.workId,
                                            onDismissRequest = { actionTarget = null },
                                        ) {
                                            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 2)) {
                                                ExpressiveMenuItem(
                                                    onClick = {
                                                        actionTarget = null
                                                        onOpenWork(entry.favorite.workId)
                                                    },
                                                    text = {
                                                        Text(stringResource(R.string.kakuyomu_favorites_open_work))
                                                    },
                                                    shape = ExpressiveMenuItemShape(0, 2),
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Filled.Star,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    },
                                                )
                                                ExpressiveMenuItem(
                                                    onClick = {
                                                        actionTarget = null
                                                        viewModel.remove(entry.favorite)
                                                    },
                                                    text = {
                                                        Text(
                                                            text = stringResource(R.string.kakuyomu_unfavorite),
                                                            color = MaterialTheme.colorScheme.error,
                                                        )
                                                    },
                                                    shape = ExpressiveMenuItemShape(1, 2),
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Filled.Delete,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp),
                                                            tint = MaterialTheme.colorScheme.error,
                                                        )
                                                    },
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

    if (showClearConfirm) {
        ExpressiveAlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.kakuyomu_favorites_clear)) },
            text = {
                Text(stringResource(R.string.kakuyomu_favorites_clear_confirm, state.total))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        viewModel.clearAll()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.kakuyomu_favorites_clear),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.kakuyomu_favorites_cancel))
                }
            },
        )
    }
}

@Composable
private fun SummaryRow(
    total: Int,
    updates: Int,
    onlyUpdated: Boolean,
    onToggleOnlyUpdated: () -> Unit,
) {
    if (total == 0) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.kakuyomu_favorites_summary, total),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (updates > 0) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.kakuyomu_favorites_updates, updates),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable(onClick = onToggleOnlyUpdated),
            )
        }
        if (onlyUpdated) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.kakuyomu_favorites_only_updated_suffix),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FavoriteRowContent(
    entry: KakuyomuFavoriteEntry,
    onRemove: () -> Unit,
) {
    val favorite = entry.favorite
    val meta = buildList {
        val author = favorite.authorName.trim()
        if (author.isNotEmpty()) add(author)
        entry.updatedAtMillis?.let {
            add(stringResource(R.string.kakuyomu_favorites_updated_at, formatFavoriteDate(it)))
        }
        if (entry.hasUpdate) add(stringResource(R.string.kakuyomu_favorites_has_update))
        add(stringResource(R.string.kakuyomu_favorites_saved_at, formatFavoriteDate(favorite.savedAt)))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = displayTitleOf(favorite),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (entry.hasUpdate) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(UpdateDotSize)
                            .background(MaterialTheme.colorScheme.error, CircleShape),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = meta.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            entry.progress?.let { progress ->
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdded,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = progressLine(progress),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = stringResource(R.string.kakuyomu_unfavorite),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun progressLine(progress: KakuyomuProgress): String {
    val day = formatRelativeDay(progress.readAt)
    return stringResource(R.string.kakuyomu_favorites_read_at, progress.index + 1, day)
}

/** 左滑露出删除底色，滑过阈值就取消收藏，没滑够弹回原位。 */
@Composable
private fun SwipeableFavoriteRow(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipeRemove: () -> Unit,
    content: @Composable () -> Unit,
) {
    var offset by remember { mutableStateOf(0f) }
    val thresholdPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        DismissThreshold.toPx()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.errorContainer),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Icon(
            imageVector = Icons.Filled.Delete,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(end = 24.dp),
        )
        Box(
            modifier = Modifier
                .offset { IntOffset(offset.roundToInt(), 0) }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, dragAmount ->
                            offset = (offset + dragAmount).coerceIn(-thresholdPx * 2, 0f)
                        },
                        onDragEnd = {
                            if (offset <= -thresholdPx) onSwipeRemove()
                            offset = 0f
                        },
                        onDragCancel = { offset = 0f },
                    )
                }
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        ) {
            content()
        }
    }
}

@Composable
private fun EmptyState(
    icon: ImageVector,
    title: String,
    description: String?,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.padding(top = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (description != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FilteredEmptyState(onShowAll: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.padding(top = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.kakuyomu_favorites_filtered_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.kakuyomu_favorites_filtered_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onShowAll) {
                Text(stringResource(R.string.kakuyomu_favorites_show_all))
            }
        }
    }
}

/** 收藏页日期统一写成 yyyy-MM-dd，与旧版一致。 */
private fun formatFavoriteDate(millis: Long): String {
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val month = date.monthValue.toString().padStart(2, '0')
    val day = date.dayOfMonth.toString().padStart(2, '0')
    return "${date.year}-$month-$day"
}

/** 读到哪一话的时间：今天 / 昨天 / N 天前 / 具体日期。 */
private fun formatRelativeDay(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    val days = java.time.temporal.ChronoUnit.DAYS.between(date, today)
    return when {
        days <= 0L -> "今天"
        days == 1L -> "昨天"
        days < 7L -> "$days 天前"
        else -> formatFavoriteDate(millis)
    }
}