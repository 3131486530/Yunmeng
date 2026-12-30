package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R

/** 「报名中」一栏：栏头 + 加载/错误/空态 + 赛事卡片，取数状态由调用方传入。 */
internal fun LazyListScope.contestOpenSection(
    state: KakuyomuContestsState,
    onOpenWorks: (slug: String, title: String, closed: Boolean) -> Unit,
    onRetry: () -> Unit,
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
            ErrorRow(message = state.openError, onRetry = onRetry)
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
}

/** 「结果公布」一栏：栏头 + 按年份分段折叠 + 加载更多页脚。 */
internal fun LazyListScope.contestClosedSection(
    state: KakuyomuContestsState,
    onOpenWorks: (slug: String, title: String, closed: Boolean) -> Unit,
    onRetry: () -> Unit,
    onToggleYear: (yearKey: String) -> Unit,
    onLoadMore: () -> Unit,
) {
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
            ErrorRow(message = state.closedError, onRetry = onRetry)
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
                        .clickable { onToggleYear(group.year) }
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
        ContestClosedFooter(
            hasNext = state.closedHasNext,
            loading = state.closedLoadingMore,
            loaded = state.closed.size,
            error = state.closedMoreError,
            onLoadMore = onLoadMore,
        )
    }
}

/** 结果公布页脚：站点没有给总数，只说要不要继续，别说「还剩几场」。 */
@Composable
private fun ContestClosedFooter(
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
