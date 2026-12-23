package com.Yunmeng.love.feature.recycle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.R
import com.Yunmeng.love.core.cover.CoverStore
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.dao.ReadProgressDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 回收站里的一条章节记录。旧版把书名与分卷名冗余存在回收项里，
 * 原生版章节仍在原作品下，书名由作品表补，作品本身在回收站时标记出来。
 */
data class RecycleChapterRow(
    val chapter: ChapterEntity,
    val bookTitle: String,
    val bookInRecycleBin: Boolean,
)

/**
 * 回收站页面状态。
 *
 * 对应旧版 `RecycleBinController` + `RecycleItemService`：
 * 作品与章节（含设定项）统一在回收站里展示，支持单条恢复、单条彻底删除、批量操作与清空。
 */
class RecycleBinViewModel(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val readProgressDao: ReadProgressDao,
    private val coverStore: CoverStore,
) : ViewModel() {

    val books: StateFlow<List<NovelEntity>> = novelDao.observeRecycled()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    val chapters: StateFlow<List<RecycleChapterRow>> =
        combine(chapterDao.observeRecycled(), novelDao.observeAllIncludingDeleted()) { items, novels ->
            val byId = novels.associateBy { it.id }
            items.map { chapter ->
                val novel = byId[chapter.novelId]
                RecycleChapterRow(
                    chapter = chapter,
                    bookTitle = novel?.title.orEmpty(),
                    bookInRecycleBin = (novel?.deletedAt ?: 0L) != 0L,
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    private val _message = MutableStateFlow<Int?>(null)
    val message: StateFlow<Int?> = _message

    fun consumeMessage() {
        _message.value = null
    }

    // ================= 恢复 =================

    fun restoreBook(id: Long) {
        viewModelScope.launch {
            val restored = novelDao.restoreFromRecycleBin(id) > 0
            _message.value = if (restored) R.string.recycle_restore_done else R.string.recycle_op_failed
        }
    }

    fun restoreBooks(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val restored = novelDao.restoreFromRecycleBinBatch(ids.toList())
            _message.value = if (restored > 0) R.string.recycle_restore_done else R.string.recycle_op_failed
        }
    }

    /**
     * 恢复单个章节。所属作品还在回收站时不允许恢复：章节会随作品一起隐藏，
     * 与旧版 `describeBookRestoreBlocker` 的拦截一致。
     */
    fun restoreChapter(row: RecycleChapterRow) {
        if (row.bookInRecycleBin) {
            _message.value = R.string.recycle_restore_book_first
            return
        }
        viewModelScope.launch {
            val novelId = row.chapter.novelId
            val position = chapterDao.maxPosition(novelId) + 1
            val restored = chapterDao.markRestored(row.chapter.id, position) > 0
            if (restored) {
                refreshNovelStats(novelId)
                _message.value = R.string.recycle_restore_done
            } else {
                _message.value = R.string.recycle_op_failed
            }
        }
    }

    fun restoreChapters(rows: List<RecycleChapterRow>, ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val targets = rows.filter { ids.contains(it.chapter.id) }
            val blocked = targets.any { it.bookInRecycleBin }
            val nextPositions = mutableMapOf<Long, Int>()
            var restored = 0
            val touchedNovels = mutableSetOf<Long>()
            targets.filterNot { it.bookInRecycleBin }.forEach { row ->
                val novelId = row.chapter.novelId
                val position = nextPositions.getOrPut(novelId) { chapterDao.maxPosition(novelId) + 1 }
                if (chapterDao.markRestored(row.chapter.id, position) > 0) {
                    nextPositions[novelId] = position + 1
                    restored++
                    touchedNovels.add(novelId)
                }
            }
            touchedNovels.forEach { refreshNovelStats(it) }
            _message.value = when {
                restored > 0 -> R.string.recycle_restore_done
                blocked -> R.string.recycle_restore_book_first
                else -> R.string.recycle_op_failed
            }
        }
    }

    // ================= 彻底删除 =================

    fun deleteBookPermanently(id: Long) {
        viewModelScope.launch {
            // 封面文件先取名字，行删掉之后就查不到了。
            val coverName = novelDao.findByIdIncludingDeleted(id)?.coverUrl
            readProgressDao.delete(id)
            novelDao.deleteById(id)
            coverStore.delete(coverName)
            _message.value = R.string.recycle_delete_done
        }
    }

    fun deleteBooksPermanently(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val coverNames = ids.mapNotNull { novelDao.findByIdIncludingDeleted(it)?.coverUrl }
            ids.forEach { readProgressDao.delete(it) }
            novelDao.purgeRecycledBatch(ids.toList())
            coverNames.forEach { coverStore.delete(it) }
            _message.value = R.string.recycle_delete_done
        }
    }

    fun deleteChapterPermanently(row: RecycleChapterRow) {
        viewModelScope.launch {
            chapterDao.deleteById(row.chapter.id)
            refreshNovelStats(row.chapter.novelId)
            _message.value = R.string.recycle_delete_done
        }
    }

    fun deleteChaptersPermanently(rows: List<RecycleChapterRow>, ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val targets = rows.filter { ids.contains(it.chapter.id) }
            chapterDao.purgeRecycledBatch(ids.toList())
            targets.map { it.chapter.novelId }.distinct().forEach { refreshNovelStats(it) }
            _message.value = R.string.recycle_delete_done
        }
    }

    /** 清空回收站：先删回收站内作品（章节随外键级联），再删残留的章节回收项。 */
    fun emptyRecycleBin() {
        viewModelScope.launch {
            val coverNames = books.value.mapNotNull { it.coverUrl }
            books.value.forEach { readProgressDao.delete(it.id) }
            novelDao.purgeRecycled()
            coverNames.forEach { coverStore.delete(it) }
            chapterDao.purgeRecycled()
            _message.value = R.string.recycle_empty_done
        }
    }

    /** 章节数量与字数变化后同步作品的统计值，避免书架与写作台数字不一致。 */
    private suspend fun refreshNovelStats(novelId: Long) {
        val novel = novelDao.findByIdIncludingDeleted(novelId) ?: return
        novelDao.update(
            novel.copy(
                chapterCount = chapterDao.countOf(novelId),
                wordCount = chapterDao.totalWordCount(novelId),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }
}