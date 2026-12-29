@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuFavorite
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveFilterSheet
import com.Yunmeng.love.ui.ExpressiveSheetActionRow
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow
import com.Yunmeng.love.ui.ExpressiveSwitchRow
import com.Yunmeng.love.ui.ExpressiveAlertDialog
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuItem
import com.Yunmeng.love.ui.ExpressiveMenuItemShape
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator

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
    // 从作品页回来时进度可能刚被写过，每次都重读一遍；首次进入也要读，
    // 「首次跳过、第二次才刷新」在返回场景下恰好漏掉需要刷新的那一次。
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            viewModel.refreshQuiet()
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
                            ExpressiveFilterSheet(
                                visible = menuExpanded,
                                title = stringResource(R.string.kakuyomu_favorites_sort_tooltip),
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                KakuyomuFavoritesSort.entries.forEach { sort ->
                                    ExpressiveSheetChoiceRow(
                                        label = sortLabels.getValue(sort),
                                        selected = state.sort == sort,
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.setSort(sort)
                                        },
                                    )
                                }
                                ExpressiveSwitchRow(
                                    label = stringResource(R.string.kakuyomu_favorites_only_updated),
                                    checked = state.onlyUpdated,
                                    onCheckedChange = {
                                        menuExpanded = false
                                        viewModel.toggleOnlyUpdated()
                                    },
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                                ExpressiveSheetActionRow(
                                    label = stringResource(R.string.kakuyomu_favorites_clear),
                                    onClick = {
                                        menuExpanded = false
                                        showClearConfirm = true
                                    },
                                    icon = Icons.Filled.Delete,
                                    contentColor = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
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
                            LoadingIndicator()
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
                                cacheWindow = LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp),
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
                                        // 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。
                                        ExpressiveMenuSheet(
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
