@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.ui.ExpressiveFilterSheet
import com.Yunmeng.love.ui.ExpressiveSheetActionRow
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow
import com.Yunmeng.love.ui.ExpressiveSwitchRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi

/**
 * 收藏页顶栏右侧的计数、排序与筛选面板：四种排列、只看有更新，以及清空入口。
 *
 * 面板从屏幕底部展开，选中即写回 ViewModel 并收起。
 */
@Composable
internal fun FavoriteTopBarActions(
    total: Int,
    selectedSort: KakuyomuFavoritesSort,
    onlyUpdated: Boolean,
    sortLabels: Map<KakuyomuFavoritesSort, String>,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onSelectSort: (KakuyomuFavoritesSort) -> Unit,
    onToggleOnlyUpdated: () -> Unit,
    onClearRequest: () -> Unit,
) {
            if (total > 0) {
                Text(
                    text = stringResource(R.string.kakuyomu_favorites_count, total),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(end = 4.dp),
                )
            }
            Box {
                IconButton(
                    onClick = { onMenuExpandedChange(true) },
                    enabled = total > 0,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = stringResource(R.string.kakuyomu_favorites_sort_tooltip),
                    )
                }
                ExpressiveFilterSheet(
                    visible = menuExpanded,
                    title = stringResource(R.string.kakuyomu_favorites_sort_tooltip),
                    onDismissRequest = { onMenuExpandedChange(false) },
                ) {
                    KakuyomuFavoritesSort.entries.forEach { sort ->
                        ExpressiveSheetChoiceRow(
                            label = sortLabels.getValue(sort),
                            selected = selectedSort == sort,
                            onClick = {
                                onMenuExpandedChange(false)
                                onSelectSort(sort)
                            },
                        )
                    }
                    ExpressiveSwitchRow(
                        label = stringResource(R.string.kakuyomu_favorites_only_updated),
                        checked = onlyUpdated,
                        onCheckedChange = {
                            onMenuExpandedChange(false)
                            onToggleOnlyUpdated()
                        },
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    ExpressiveSheetActionRow(
                        label = stringResource(R.string.kakuyomu_favorites_clear),
                        onClick = {
                            onMenuExpandedChange(false)
                            onClearRequest()
                        },
                        icon = Icons.Filled.Delete,
                        contentColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
}
