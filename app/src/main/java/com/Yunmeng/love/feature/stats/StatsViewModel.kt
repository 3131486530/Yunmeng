package com.Yunmeng.love.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.dao.WritingStatDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.core.database.entity.WritingStatEntity
import com.Yunmeng.love.core.stats.WritingDay
import java.util.Calendar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** 作品字数排行条目。 */
data class BookRank(
    val novelId: Long,
    val title: String,
    val wordCount: Int,
)

/** 单日写作量，dateKey 形如 2026-12-24。 */
data class DailyWords(
    val dateKey: String,
    val words: Int,
)

/** 统计页快照。 */
data class StatsSnapshot(
    val novelCount: Int = 0,
    val chapterCount: Int = 0,
    val totalWordCount: Int = 0,
    val todayWordCount: Int = 0,
    val bookRank: List<BookRank> = emptyList(),
    val trend: List<DailyWords> = emptyList(),
    val streakDays: Int = 0,
    val averageWords: Int = 0,
    val bestDay: DailyWords? = null,
)

/**
 * 统计视图模型。
 *
 * 作品与章节指标实时聚合；每日写作量来自 writing_stats 快照表，
 * 由编辑器保存时累加净增字数，因此趋势线反映真实写作节奏而非章节更新。
 */
class StatsViewModel(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val writingStatDao: WritingStatDao,
) : ViewModel() {

    val stats: StateFlow<StatsSnapshot> = combine(
        novelDao.observeAll(),
        // 统计只用到字数与更新时间，查投影版：以前 SELECT * 会把整库章节正文读进内存，
        // 作品多了以后每次章节保存都会整库正文重读一遍。
        chapterDao.observeAllMeta(),
        writingStatDao.observeRecent(TREND_DAYS),
    ) { novels, chapters, dailyStats ->
        buildSnapshot(novels = novels, chapters = chapters, dailyStats = dailyStats)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StatsSnapshot(),
    )

    private fun buildSnapshot(
        novels: List<NovelEntity>,
        chapters: List<ChapterEntity>,
        dailyStats: List<WritingStatEntity>,
    ): StatsSnapshot {
        val grouped = chapters.groupBy { it.novelId }
        val todayStart = startOfToday()
        val rank = novels
            .map { novel ->
                val chapterWords = grouped[novel.id].orEmpty().sumOf { it.wordCount }
                BookRank(
                    novelId = novel.id,
                    title = novel.title,
                    wordCount = if (chapterWords > 0) chapterWords else novel.wordCount,
                )
            }
            .sortedByDescending { it.wordCount }

        val byKey = dailyStats.associate { it.dateKey to it.wordsAdded }
        val trend = WritingDay.recentKeys(TREND_DAYS).map { key ->
            DailyWords(dateKey = key, words = byKey[key] ?: 0)
        }
        val active = trend.filter { it.words > 0 }
        val trackedToday = byKey[WritingDay.todayKey()] ?: 0
        val chapterToday = chapters.filter { it.updatedAt >= todayStart }.sumOf { it.wordCount }

        return StatsSnapshot(
            novelCount = novels.size,
            chapterCount = chapters.size,
            totalWordCount = chapters.sumOf { it.wordCount },
            // 升级后优先用写作量快照；升级前的旧数据回退到章节更新时间口径。
            todayWordCount = if (trackedToday > 0) trackedToday else chapterToday,
            bookRank = rank,
            trend = trend,
            streakDays = streakOf(trend),
            averageWords = if (active.isEmpty()) 0 else active.sumOf { it.words } / active.size,
            bestDay = active.maxByOrNull { it.words },
        )
    }

    /** 连续写作天数：今天还没动笔不算断签，从昨天往回累计。 */
    private fun streakOf(trend: List<DailyWords>): Int {
        var index = trend.lastIndex
        if (index < 0) return 0
        if (trend[index].words <= 0) index--
        var streak = 0
        while (index >= 0 && trend[index].words > 0) {
            streak++
            index--
        }
        return streak
    }

    private fun startOfToday(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private companion object {
        const val TREND_DAYS = 14
    }
}
