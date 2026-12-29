@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

/** 轻小说首页顶部搜索与筛选区的可复用控件。 */
package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuRankingGenre
import com.Yunmeng.love.core.kakuyomu.KakuyomuRankingLength
import com.Yunmeng.love.core.kakuyomu.KakuyomuRankingPeriod
import com.Yunmeng.love.core.kakuyomu.KakuyomuSearchOrder
import com.Yunmeng.love.ui.ExpressiveFilterSheet
import com.Yunmeng.love.ui.ExpressiveSectionTitle
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow
import com.Yunmeng.love.ui.ExpressiveSwitchRow
import com.Yunmeng.love.ui.ExpressiveFilterIconButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi


/** 搜索框：圆角输入框，左侧放大镜，右侧清空与提交。 */
@Composable
internal fun KakuyomuSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
) {
    // 顶部固定区已经很挤，搜索框压到 40dp，把剩下的高度留给列表
    KakuyomuCompactSearchField(
        value = value,
        onValueChange = onValueChange,
        placeholder = stringResource(R.string.kakuyomu_search_hint),
        onSubmit = onSubmit,
        onClear = onClear,
    )
}


/** 最近搜索：标题行带清除，下面是可横滚的关键词。 */
@Composable
internal fun SearchHistoryRow(
    history: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.kakuyomu_search_history),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClear) {
                Text(
                    text = stringResource(R.string.kakuyomu_search_history_clear),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            history.forEach { keyword ->
                HistoryChip(keyword = keyword, onClick = { onPick(keyword) })
            }
        }
    }
}


@Composable
private fun HistoryChip(keyword: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(modifier = Modifier.padding(end = 8.dp)) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = keyword,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 筛选条：搜索模式一条排序，榜单模式题材一行、周期与篇幅一行。
 *
 * 「只看未读」是本地开关，两种模式都挂在最后一条末尾。
 */


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilterBar(
    searching: Boolean,
    genre: KakuyomuRankingGenre,
    period: KakuyomuRankingPeriod,
    length: KakuyomuRankingLength,
    order: KakuyomuSearchOrder,
    hideRead: Boolean,
    onGenre: (KakuyomuRankingGenre) -> Unit,
    onPeriod: (KakuyomuRankingPeriod) -> Unit,
    onLength: (KakuyomuRankingLength) -> Unit,
    onOrder: (KakuyomuSearchOrder) -> Unit,
    onToggleHideRead: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExpressiveFilterIconButton(
        onClick = { expanded = true },
        contentDescription = stringResource(R.string.kakuyomu_filter_tooltip),
        active = hideRead,
    )
    ExpressiveFilterSheet(
        visible = expanded,
        title = stringResource(R.string.kakuyomu_filter_tooltip),
        onDismissRequest = { expanded = false },
    ) {
        if (searching) {
            ExpressiveSectionTitle(stringResource(R.string.kakuyomu_filter_order))
            KakuyomuSearchOrder.entries.forEach { item ->
                ExpressiveSheetChoiceRow(
                    label = item.label,
                    selected = order == item,
                    onClick = { onOrder(item) },
                )
            }
        } else {
            ExpressiveSectionTitle(stringResource(R.string.kakuyomu_filter_genre))
            KakuyomuRankingGenre.entries.forEach { item ->
                ExpressiveSheetChoiceRow(
                    label = item.label,
                    selected = genre == item,
                    onClick = { onGenre(item) },
                )
            }
            ExpressiveSectionTitle(stringResource(R.string.kakuyomu_filter_period))
            KakuyomuRankingPeriod.entries.forEach { item ->
                ExpressiveSheetChoiceRow(
                    label = item.label,
                    selected = period == item,
                    onClick = { onPeriod(item) },
                )
            }
            ExpressiveSectionTitle(stringResource(R.string.kakuyomu_filter_length))
            KakuyomuRankingLength.entries.forEach { item ->
                ExpressiveSheetChoiceRow(
                    label = item.label,
                    selected = length == item,
                    onClick = { onLength(item) },
                )
            }
        }
        ExpressiveSwitchRow(
            label = stringResource(R.string.kakuyomu_hide_read),
            checked = hideRead,
            onCheckedChange = { onToggleHideRead() },
        )
    }
}


@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}


@Composable
private fun FilterChipItem(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Box(modifier = Modifier.padding(end = 8.dp)) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(if (selected) colors.secondaryContainer else Color.Transparent)
                .border(
                    width = 1.dp,
                    color = if (selected) colors.secondaryContainer else colors.outline.copy(alpha = 0.4f),
                    shape = shape,
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}


@Composable
private fun FilterSeparator() {
    Box(modifier = Modifier.padding(end = 8.dp)) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(16.dp)
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        )
    }
}
