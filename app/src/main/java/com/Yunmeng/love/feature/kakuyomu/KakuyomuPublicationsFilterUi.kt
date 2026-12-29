package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationGenre
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationKind
import com.Yunmeng.love.ui.ExpressiveFilterSheet
import com.Yunmeng.love.ui.ExpressiveSectionTitle
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow
import com.Yunmeng.love.ui.ExpressiveFilterIconButton

/** 书籍化唯一筛选入口：题材、介质、发布状态与月份合并在同一个分类面板内。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GenreKindBar(
    genre: KakuyomuPublicationGenre,
    onGenre: (KakuyomuPublicationGenre) -> Unit,
    kind: KakuyomuPublicationKind?,
    onKind: (KakuyomuPublicationKind?) -> Unit,
    release: KakuyomuPublicationRelease,
    onRelease: (KakuyomuPublicationRelease) -> Unit,
    months: List<String>,
    month: String,
    onMonth: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExpressiveFilterIconButton(
        onClick = { expanded = true },
        contentDescription = stringResource(R.string.kakuyomu_filter_category),
        active = kind != null || release != KakuyomuPublicationRelease.All || month.isNotEmpty(),
        imageVector = Icons.Filled.Category,
    )
    ExpressiveFilterSheet(
        visible = expanded,
        title = stringResource(R.string.kakuyomu_filter_category),
        onDismissRequest = { expanded = false },
    ) {
        KakuyomuPublicationGenre.entries.forEach { item ->
            ExpressiveSheetChoiceRow(
                label = item.label,
                selected = genre == item,
                onClick = { onGenre(item) },
            )
        }
        ExpressiveSheetChoiceRow(
            label = stringResource(R.string.kakuyomu_publication_list_kind_all),
            selected = kind == null,
            onClick = { onKind(null) },
        )
        KakuyomuPublicationKind.entries.forEach { item ->
            ExpressiveSheetChoiceRow(
                label = item.label,
                selected = kind == item,
                onClick = { onKind(item) },
            )
        }
        ExpressiveSectionTitle(stringResource(R.string.kakuyomu_filter_release))
        KakuyomuPublicationRelease.entries.forEach { item ->
            ExpressiveSheetChoiceRow(
                label = stringResource(releaseLabelRes(item)),
                selected = release == item,
                onClick = { onRelease(item) },
            )
        }
        ExpressiveSectionTitle(stringResource(R.string.kakuyomu_filter_month))
        ExpressiveSheetChoiceRow(
            label = stringResource(R.string.kakuyomu_publication_list_month_all),
            selected = month.isEmpty(),
            onClick = {
                expanded = false
                onMonth("")
            },
        )
        months.forEach { key ->
            ExpressiveSheetChoiceRow(
                label = monthLabel(key),
                selected = month == key,
                onClick = {
                    expanded = false
                    onMonth(key)
                },
            )
        }
    }
}

@Composable
internal fun SearchBlock(
    draft: String,
    onDraftChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    history: List<String>,
    onPickHistory: (String) -> Unit,
    onForgetHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
) {
    // 历史只在敲搜索时露出来，平时收起，把高度留给下面的封面墙
    var focused by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        KakuyomuCompactSearchField(
            value = draft,
            onValueChange = onDraftChange,
            placeholder = stringResource(R.string.kakuyomu_publication_list_search_hint),
            modifier = Modifier.onFocusChanged { focused = it.isFocused || it.hasFocus },
            onSubmit = onSubmit,
            onClear = onClear,
        )
        if (focused && history.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.kakuyomu_publication_list_history_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.kakuyomu_publication_list_history_clear),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClearHistory)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listItems(history) { keyword ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.clickable { onPickHistory(keyword) },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(keyword, style = MaterialTheme.typography.labelMedium)
                            IconButton(onClick = { onForgetHistory(keyword) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 发布状态的文案键。 */
private fun releaseLabelRes(release: KakuyomuPublicationRelease): Int = when (release) {
    KakuyomuPublicationRelease.All -> R.string.kakuyomu_publication_list_release_all
    KakuyomuPublicationRelease.Released -> R.string.kakuyomu_publication_list_release_released
    KakuyomuPublicationRelease.Upcoming -> R.string.kakuyomu_publication_list_release_upcoming
}

@Composable
internal fun SummaryLine(state: KakuyomuPublicationsState) {
    val scope = state.genre.label + (state.kind?.let { "·" + it.label } ?: "")
    val tag = filterTagOf(state)
    val base = when {
        state.filtered -> stringResource(
            R.string.kakuyomu_publication_list_summary_filtered,
            tag,
            state.visible.size,
            if (state.totalCount > 0) state.totalCount else state.items.size,
        )
        state.totalCount > 0 -> stringResource(
            R.string.kakuyomu_publication_list_summary,
            scope,
            state.totalCount,
            state.items.size,
        )
        else -> stringResource(R.string.kakuyomu_publication_list_summary_empty, scope)
    }
    val hint = when (val days = state.soonestUpcomingDays) {
        null -> ""
        0 -> stringResource(R.string.kakuyomu_publication_list_hint_today)
        1 -> stringResource(R.string.kakuyomu_publication_list_hint_tomorrow)
        else -> stringResource(R.string.kakuyomu_publication_list_hint_days, days)
    }
    Text(
        text = base + hint,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
    )
}

/** 筛选标签按旧版顺序拼：介质、发售段、月份、关键词，都用「·」连。 */
@Composable
private fun filterTagOf(state: KakuyomuPublicationsState): String {
    val parts = mutableListOf<String>()
    state.kind?.let { parts.add(it.label) }
    when (state.release) {
        KakuyomuPublicationRelease.Released -> parts.add(stringResource(R.string.kakuyomu_publication_list_tag_released))
        KakuyomuPublicationRelease.Upcoming -> parts.add(stringResource(R.string.kakuyomu_publication_list_tag_upcoming))
        KakuyomuPublicationRelease.All -> Unit
    }
    if (state.month.isNotEmpty()) parts.add(monthLabel(state.month))
    if (state.keyword.isNotBlank()) {
        parts.add(stringResource(R.string.kakuyomu_publication_list_tag_keyword, state.keyword))
    }
    return parts.joinToString("·")
}

@Composable
internal fun monthLabel(key: String): String {
    if (key.isEmpty()) return ""
    if (key == KakuyomuPublicationsState.MONTH_UNKNOWN) {
        return stringResource(R.string.kakuyomu_publication_list_month_unknown)
    }
    val parts = key.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull()
    val month = parts.getOrNull(1)?.toIntOrNull()
    if (year == null || month == null) return key
    return stringResource(R.string.kakuyomu_publication_list_month_option, year, month)
}

@Composable
internal fun emptyFilteredHint(state: KakuyomuPublicationsState): String {
    val tag = filterTagOf(state)
    val keywordOrMonth = state.keyword.isNotBlank() || state.month.isNotEmpty()
    return when {
        keywordOrMonth -> stringResource(R.string.kakuyomu_publication_list_empty_filtered, state.items.size, tag)
        state.release == KakuyomuPublicationRelease.Released ->
            stringResource(R.string.kakuyomu_publication_list_empty_released, state.items.size)
        state.release == KakuyomuPublicationRelease.Upcoming ->
            stringResource(R.string.kakuyomu_publication_list_empty_upcoming, state.items.size)
        else -> stringResource(R.string.kakuyomu_publication_list_empty_filtered, state.items.size, tag)
    }
}
