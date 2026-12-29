@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.ui.ExpressiveFilterSheet
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow
import com.Yunmeng.love.ui.ExpressiveFilterIconButton
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.LoadingIndicator

@Composable
internal fun UserEventSearchField(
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
internal fun UserEventLoadingRow() {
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
internal fun UserEventErrorRow(message: String, onRetry: () -> Unit) {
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
internal fun UserEventEmptyRow(title: String, hint: String) {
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
internal fun UserEventTabFilter(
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
