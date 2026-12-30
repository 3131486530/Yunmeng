@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuFavorite
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuItem
import com.Yunmeng.love.ui.ExpressiveMenuItemShape
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember

/**
 * 收藏列表主体：下拉刷新包住整列表，行内长按从底部展开「打开作品 / 取消收藏」菜单。
 */
@Composable
internal fun FavoriteListSection(
    entries: List<KakuyomuFavoriteEntry>,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    actionTarget: KakuyomuFavorite?,
    onActionTargetChange: (KakuyomuFavorite?) -> Unit,
    onOpenWork: (String) -> Unit,
    onRemove: (KakuyomuFavorite) -> Unit,
) {
    val listState = rememberLazyListState()
    // 只送当前一屏的收藏标题：整本收藏一起排队会把额度花在用户看不到的条目上
    val favoriteFirstVisible = rememberListFirstVisibleIndex(listState)
    CardTextTranslator(
        items = remember(entries, favoriteFirstVisible) {
            translateWindow(entries, favoriteFirstVisible, TRANSLATE_WINDOW + 6).map { entry ->
                favoriteTitleKey(entry.favorite.workId) to entry.favorite.title.trim()
            }
        },
    )
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            cacheWindow = LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp),
        ) {
            items(items = entries, key = { it.favorite.workId }) { entry ->
                Box {
                    SwipeableFavoriteRow(
                        onClick = { onOpenWork(entry.favorite.workId) },
                        onLongClick = { onActionTargetChange(entry.favorite) },
                        onSwipeRemove = { onRemove(entry.favorite) },
                    ) {
                        FavoriteRowContent(entry = entry, onRemove = { onRemove(entry.favorite) })
                    }
                    // 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。
                    ExpressiveMenuSheet(
                        expanded = actionTarget?.workId == entry.favorite.workId,
                        onDismissRequest = { onActionTargetChange(null) },
                    ) {
                        ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 2)) {
                            ExpressiveMenuItem(
                                onClick = {
                                    onActionTargetChange(null)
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
                                    onActionTargetChange(null)
                                    onRemove(entry.favorite)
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

/** 列表为空时的提示：先看「只看有更新」这道筛选，再落到搜索无结果。 */
@Composable
internal fun FavoritesEmptyBranch(
    onlyUpdated: Boolean,
    effectiveQuery: String,
    onShowAll: () -> Unit,
) {
    if (onlyUpdated) {
        FilteredEmptyState(onShowAll = onShowAll)
    } else {
        EmptyState(
            icon = Icons.Filled.SearchOff,
            title = stringResource(
                R.string.kakuyomu_favorites_no_result,
                effectiveQuery,
            ),
            description = null,
        )
    }
}
