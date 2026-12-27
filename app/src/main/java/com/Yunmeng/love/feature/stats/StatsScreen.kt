package com.Yunmeng.love.feature.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.stats.WritingDay
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow


/**
 * 统计页。
 *
 * 从书架右上角进入，展示作品数、章节数、总字数与今日新增字数，
 * 并按作品字数给出排行条，数据全部取自本地库。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: StatsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                StatsViewModel(
                    novelDao = application.container.novelDao,
                    chapterDao = application.container.chapterDao,
                    writingStatDao = application.container.writingStatDao,
                )
            }
        },
    )
    val stats by viewModel.stats.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.stats_title),
                onBack = onBack,
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    cacheWindow = LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp),
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StatTile(
                                value = stats.novelCount.toString(),
                                label = stringResource(R.string.workspace_stat_novels),
                                modifier = Modifier.weight(1f),
                            )
                            StatTile(
                                value = stats.chapterCount.toString(),
                                label = stringResource(R.string.workspace_stat_chapters),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StatTile(
                                value = stats.totalWordCount.toString(),
                                label = stringResource(R.string.workspace_stat_words),
                                modifier = Modifier.weight(1f),
                            )
                            StatTile(
                                value = stats.todayWordCount.toString(),
                                label = stringResource(R.string.stats_today_words),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    item {
                        WritingTrendCard(
                            trend = stats.trend,
                            streakDays = stats.streakDays,
                            averageWords = stats.averageWords,
                            bestDay = stats.bestDay,
                        )
                    }
                    item {
                        Text(
                            text = stringResource(R.string.stats_book_rank),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    if (stats.bookRank.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.stats_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    } else {
                        items(items = stats.bookRank, key = { it.novelId }) { row ->
                            BookRankRow(
                                rank = row,
                                maxWordCount = stats.bookRank.first().wordCount,
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }
}

/** 单个统计指标块。 */
@Composable
private fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 作品字数排行条目：书名、字数与相对进度条。 */
@Composable
private fun BookRankRow(
    rank: BookRank,
    maxWordCount: Int,
) {
    val ratio = if (maxWordCount <= 0) 0f else (rank.wordCount.toFloat() / maxWordCount).coerceIn(0f, 1f)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = rank.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.stats_word_count, rank.wordCount),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier.fillMaxWidth(),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
    }
}
/** 近两周写作趋势与节奏指标。 */
@Composable
private fun WritingTrendCard(
    trend: List<DailyWords>,
    streakDays: Int,
    averageWords: Int,
    bestDay: DailyWords?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(16.dp),
    ) {
        Text(
            text = stringResource(R.string.stats_trend),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.stats_trend_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))
        TrendChart(trend = trend)
        if (trend.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(
                    text = WritingDay.shortLabel(trend.first().dateKey),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = WritingDay.shortLabel(trend.last().dateKey),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrendMetric(
                value = stringResource(R.string.stats_streak_value, streakDays),
                label = stringResource(R.string.stats_streak),
                modifier = Modifier.weight(1f),
            )
            TrendMetric(
                value = stringResource(R.string.stats_average_value, averageWords),
                label = stringResource(R.string.stats_average),
                modifier = Modifier.weight(1f),
            )
            TrendMetric(
                value = stringResource(R.string.stats_best_value, bestDay?.words ?: 0),
                label = stringResource(R.string.stats_best),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Canvas 自绘柱状趋势图，按峰值归一化，空白天用细浅色柱占位。 */
@Composable
private fun TrendChart(trend: List<DailyWords>, modifier: Modifier = Modifier) {
    val barColor = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = modifier.fillMaxWidth().height(96.dp)) {
        if (trend.isEmpty() || size.width <= 0f) return@Canvas
        val maxWords = (trend.maxOfOrNull { it.words } ?: 0).coerceAtLeast(1)
        val slot = size.width / trend.size
        val gap = slot * 0.3f
        val barWidth = slot - gap
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val minBar = 3.dp.toPx()
        trend.forEachIndexed { index, day ->
            val ratio = day.words.toFloat() / maxWords
            val barHeight = if (day.words > 0) {
                (size.height * ratio).coerceAtLeast(6.dp.toPx())
            } else {
                minBar
            }
            drawRoundRect(
                color = if (day.words > 0) barColor else emptyColor,
                topLeft = Offset(x = index * slot + gap / 2f, y = size.height - barHeight),
                size = Size(width = barWidth, height = barHeight),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
private fun TrendMetric(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
