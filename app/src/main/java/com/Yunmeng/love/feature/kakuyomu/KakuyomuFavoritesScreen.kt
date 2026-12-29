@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.Yunmeng.love.ui.ExpressiveAlertDialog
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
                        FavoriteTopBarActions(
                            total = state.total,
                            selectedSort = state.sort,
                            onlyUpdated = state.onlyUpdated,
                            sortLabels = sortLabels,
                            menuExpanded = menuExpanded,
                            onMenuExpandedChange = { menuExpanded = it },
                            onSelectSort = viewModel::setSort,
                            onToggleOnlyUpdated = viewModel::toggleOnlyUpdated,
                            onClearRequest = { showClearConfirm = true },
                        )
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
                        state.visible.isEmpty() -> FavoritesEmptyBranch(
                            onlyUpdated = state.onlyUpdated,
                            effectiveQuery = state.effectiveQuery,
                            onShowAll = { viewModel.setOnlyUpdated(false) },
                        )

                        else -> FavoriteListSection(
                            entries = state.visible,
                            refreshing = state.refreshing,
                            onRefresh = viewModel::refresh,
                            actionTarget = actionTarget,
                            onActionTargetChange = { actionTarget = it },
                            onOpenWork = onOpenWork,
                            onRemove = viewModel::remove,
                        )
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
