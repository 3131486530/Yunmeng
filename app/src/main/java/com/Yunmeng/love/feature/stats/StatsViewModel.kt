package com.Yunmeng.love.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Calendar

/** 作品字数排行条目。 */
data class BookRank(
    val novelId: Long,
    val title: String,
    val wordCount: Int,
)

/** 统计页快照。 */
data class StatsSnapshot(
    val novelCount: Int = 0,
    val chapterCount: Int = 0,
    val totalWordCount: Int = 0,
    val todayWordCount: Int = 0,
    val bookRank: List<BookRank> = emptyList(),
)

/**
 * 统计视图模型。
 *
 * 所有指标都由作品表与章节表实时聚合，不做额外落库，
 * 作品字数以章节字数为准，章节缺失时回退作品记录上的冗余字段。
 */
class StatsViewModel(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
) : ViewModel() {

    val stats: StateFlow<StatsSnapshot> = combine(
        novelDao.observeAll(),
        chapterDao.observeAll(),
    ) { novels, chapters ->
        buildSnapshot(novels = novels, chapters = chapters)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StatsSnapshot(),
    )

    private fun buildSnapshot(
        novels: List<NovelEntity>,
        chapters: List<ChapterEntity>,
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
        return StatsSnapshot(
            novelCount = novels.size,
            chapterCount = chapters.size,
            totalWordCount = chapters.sumOf { it.wordCount },
            todayWordCount = chapters.filter { it.updatedAt >= todayStart }.sumOf { it.wordCount },
            bookRank = rank,
        )
    }

    private fun startOfToday(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}