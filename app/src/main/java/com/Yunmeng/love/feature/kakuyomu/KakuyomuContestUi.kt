@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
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
import com.Yunmeng.love.ui.ExpressiveFilterIconButton
import com.Yunmeng.love.ui.ExpressiveFilterSheet
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuSelectableItem
import com.Yunmeng.love.ui.ExpressiveSectionTitle
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow
import com.Yunmeng.love.ui.ExpressiveTopMenu
import kotlinx.coroutines.launch

/** 比赛相关共享卡片、列表行与筛选控件。 */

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

/** 赛事卡片：整宽赛事图在上，状态、件数、宣传语在下面；整张卡片点开就是参赛作品榜，要项走榜页右上角。 */
@Composable
internal fun ContestCard(
    contest: KakuyomuContest,
    onOpenWorks: () -> Unit,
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
        }
    }
}

/** 参赛作品行：名次在最左，标题与作者逐行，宣传语只在有空间时露出两行。 */
@Composable
internal fun ContestWorkCard(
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
                if (work.hasAward) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = work.awardLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary,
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
internal fun ContestPoster(url: String, width: Dp? = null, modifier: Modifier = Modifier) {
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
internal fun ContestStatusBadge(status: KakuyomuContestStatus) {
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
internal fun SectionHeaderRow(title: String, count: String) {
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
internal fun ContestSearchField(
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
internal fun LoadingRow() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        LoadingIndicator()
    }
}

@Composable
internal fun ErrorRow(message: String, onRetry: () -> Unit) {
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
internal fun EmptyRow(title: String, hint: String) {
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

/** 顶栏年份筛选：点击后在顶部工具栏下方展开年份弹窗。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContestYearFilter(
    years: List<Int>,
    year: Int,
    onPick: (Int) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExpressiveFilterIconButton(
        onClick = { expanded = true },
        contentDescription = stringResource(R.string.kakuyomu_filter_year),
        active = year != 0,
    )
    ExpressiveFilterSheet(
        visible = expanded,
        title = stringResource(R.string.kakuyomu_filter_year),
        onDismissRequest = { expanded = false },
    ) {
        ExpressiveSheetChoiceRow(
            label = stringResource(R.string.kakuyomu_contest_year_all),
            selected = year == 0,
            onClick = {
                expanded = false
                onPick(0)
            },
        )
        years.forEach { item ->
            ExpressiveSheetChoiceRow(
                label = stringResource(R.string.kakuyomu_contest_year_header, item.toString()),
                selected = year == item,
                onClick = {
                    expanded = false
                    onPick(item)
                },
            )
        }
    }
}

/** 顶栏排序与部门筛选：点击后在顶部工具栏下方展开弹窗。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContestWorksFilter(
    order: KakuyomuContestOrder,
    onOrder: (KakuyomuContestOrder) -> Unit,
    category: Int,
    departments: List<Pair<Int, String>>,
    onCategory: (Int) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExpressiveFilterIconButton(
        onClick = { expanded = true },
        contentDescription = stringResource(R.string.kakuyomu_filter_order),
        active = category != 0,
    )
    ExpressiveFilterSheet(
        visible = expanded,
        title = stringResource(R.string.kakuyomu_filter_order),
        onDismissRequest = { expanded = false },
    ) {
        ExpressiveSectionTitle(stringResource(R.string.kakuyomu_filter_order))
        KakuyomuContestOrder.entries.forEach { item ->
            ExpressiveSheetChoiceRow(
                label = stringResource(contestOrderLabelRes(item)),
                selected = order == item,
                onClick = { onOrder(item) },
            )
        }
        if (departments.isNotEmpty()) {
            ExpressiveSectionTitle(stringResource(R.string.kakuyomu_filter_department))
            ExpressiveSheetChoiceRow(
                label = stringResource(R.string.kakuyomu_contest_department_all),
                selected = category == 0,
                onClick = {
                    expanded = false
                    onCategory(0)
                },
            )
            departments.forEach { item ->
                ExpressiveSheetChoiceRow(
                    label = kakuyomuContestDepartmentTextOf(item.second),
                    selected = category == item.first,
                    onClick = {
                        expanded = false
                        onCategory(item.first)
                    },
                )
            }
        }
    }
}

/** 排序文案键。 */
internal fun contestOrderLabelRes(order: KakuyomuContestOrder): Int = when (order) {
    KakuyomuContestOrder.Weekly -> R.string.kakuyomu_contest_order_weekly
    KakuyomuContestOrder.Latest -> R.string.kakuyomu_contest_order_latest
}
