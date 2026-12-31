package com.Yunmeng.love.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.Yunmeng.love.core.database.entity.ChapterBlockEntity
import com.Yunmeng.love.core.database.entity.ChapterEntity
import kotlinx.coroutines.flow.Flow

/**
 * 章节访问层。
 *
 * 语义约定：`deleted_at = 0` 表示章节仍在作品内，非 0 表示移入回收站的时间戳。
 * 章节移入回收站时会把 [ChapterEntity.position] 改写为当前作品内的最小值减一（负数），
 * 既让 `(novel_id, position)` 唯一索引腾出原位置，也不影响在架章节的排序；
 * 恢复时重新取在架最大位置加一，避免与已被占用的位置冲突。
 */
@Dao
interface ChapterDao {

    /**
     * 改写章节在作品内的位置，拖动手动排序用。
     *
     * `(novel_id, position)` 是唯一索引，逐行直接写到目标序号会在中途撞上还被占用的位置，
     * 所以调用方先整批落到负数临时区，再整批落到 0..n。
     */
    @Query("UPDATE chapters SET position = :position WHERE id = :id")
    suspend fun updatePosition(id: Long, position: Int)

    /** 全书章节元信息，正文列用空串占位，避免列表查询把正文读进游标。 */
    @Query("SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE deleted_at = 0 ORDER BY novel_id ASC, position ASC")
    fun observeAllMeta(): Flow<List<ChapterEntity>>

    @Query("SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE novel_id = :novelId AND deleted_at = 0 ORDER BY position ASC")
    fun observeByNovel(novelId: Long): Flow<List<ChapterEntity>>

    @Query("SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE novel_id = :novelId AND deleted_at = 0 ORDER BY position ASC")
    suspend fun listByNovel(novelId: Long): List<ChapterEntity>

    /** 只取章节元信息，不含正文：正文可能远超游标窗口，写回时由调用方另行提供。 */
    @Query("SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE id = :id AND deleted_at = 0")
    suspend fun findMeta(id: Long): ChapterEntity?

    /** 正文长度，用于分段读取与超大章节识别。 */
    @Query("SELECT length(content) FROM chapters WHERE id = :id")
    suspend fun contentLength(id: Long): Int?

    /** 正文分段读取，start 从 1 开始，与 SQLite 的 substr 语义一致。 */
    @Query("SELECT substr(content, :start, :length) FROM chapters WHERE id = :id")
    suspend fun contentChunk(id: Long, start: Int, length: Int): String?

    /**
     * 含回收站内的章节，只取元信息：删除、恢复与同步合并都只看 novel_id / deleted_at，
     * 读全列会在正文数 MB 的超大章节上触发 CursorWindow 上限。
     */
    @Query("SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE id = :id")
    suspend fun findMetaIncludingDeleted(id: Long): ChapterEntity?

    /** 作品首章元信息，正文由分段读取另外取。 */
    @Query("SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE novel_id = :novelId AND deleted_at = 0 ORDER BY position ASC LIMIT 1")
    suspend fun firstChapterMetaOf(novelId: Long): ChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(chapter: ChapterEntity): Long

    @Update
    suspend fun update(chapter: ChapterEntity)

    @Query("DELETE FROM chapters WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM chapters WHERE novel_id = :novelId AND deleted_at = 0")
    suspend fun countOf(novelId: Long): Int

    @Query("SELECT COALESCE(SUM(word_count), 0) FROM chapters WHERE novel_id = :novelId AND deleted_at = 0")
    suspend fun totalWordCount(novelId: Long): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM chapters WHERE novel_id = :novelId AND deleted_at = 0")
    suspend fun maxPosition(novelId: Long): Int

    /** 作品内的最小位置（含回收站行，回收站行位置为负数），移入回收站时据此生成不冲突的位置。 */
    @Query("SELECT COALESCE(MIN(position), 0) FROM chapters WHERE novel_id = :novelId")
    suspend fun minPosition(novelId: Long): Int

    /** 把章节标记为已删除，并写入新的（负数）位置。 */
    @Query("UPDATE chapters SET position = :position, deleted_at = :now WHERE id = :id AND deleted_at = 0")
    suspend fun markDeleted(id: Long, position: Int, now: Long): Int

    /** 把章节移出回收站，并写入在架位置。 */
    @Query("UPDATE chapters SET position = :position, deleted_at = 0 WHERE id = :id")
    suspend fun markRestored(id: Long, position: Int): Int

    /** 回收站中的章节，最近删除的在前。 */
    @Query("SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE deleted_at != 0 ORDER BY deleted_at DESC")
    fun observeRecycled(): Flow<List<ChapterEntity>>

    @Query("DELETE FROM chapters WHERE deleted_at != 0")
    suspend fun purgeRecycled(): Int

    @Query("DELETE FROM chapters WHERE deleted_at != 0 AND id IN (:ids)")
    suspend fun purgeRecycledBatch(ids: List<Long>): Int

    /**
     * 全文检索标题与正文。
     *
     * 正文改成块表存放后 content 列只是导出快照，新写的章节正文只在 chapter_blocks 里，
     * 所以块表也要一起搜；没切过块的旧章节仍走 content 列，两条路都不落空。
     */
    @Query(
        "SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE deleted_at = 0 AND (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%' OR EXISTS (SELECT 1 FROM chapter_blocks b WHERE b.chapter_id = chapters.id AND b.text LIKE '%' || :keyword || '%')) ORDER BY updated_at DESC LIMIT :limit",
    )
    suspend fun search(keyword: String, limit: Int): List<ChapterEntity>

    // ---- 块化正文 ----

    /**
     * 只改标题。
     *
     * 正文以块表为准，章节行上的 content 只剩导入导出的快照用途；
     * 改标题若走整行 update，会拿元信息里的空 content 把快照列抹掉。
     */
    @Query("UPDATE chapters SET title = :title, updated_at = :now WHERE id = :id")
    suspend fun updateTitle(id: Long, title: String, now: Long)

    /** 这章切了多少块；0 表示还没切块，正文仍在 content 列。 */
    @Query("SELECT COUNT(*) FROM chapter_blocks WHERE chapter_id = :chapterId")
    suspend fun blockCount(chapterId: Long): Int

    /** 按顺序键分页读块：单块几千字，分批读不会顶到游标窗口上限。 */
    @Query("SELECT * FROM chapter_blocks WHERE chapter_id = :chapterId AND pos > :afterPos ORDER BY pos ASC LIMIT :limit")
    suspend fun blocksAfter(chapterId: Long, afterPos: Long, limit: Int): List<ChapterBlockEntity>

    /** 新块入库，返回各块的主键，供编辑器的块模型回填。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlocks(blocks: List<ChapterBlockEntity>): List<Long>

    /** 只改写这一块的正文与字数：常规输入一次只动一到两块。 */
    @Query("UPDATE chapter_blocks SET text = :text, char_count = :charCount, word_count = :wordCount, updated_at = :now WHERE id = :id")
    suspend fun updateBlockText(id: Long, text: String, charCount: Int, wordCount: Int, now: Long)

    /** 整章重建时清掉旧块（首次切片、整理段落、替换全部）。 */
    @Query("DELETE FROM chapter_blocks WHERE chapter_id = :chapterId")
    suspend fun deleteBlocks(chapterId: Long)

    @Query("DELETE FROM chapter_blocks WHERE id IN (:ids)")
    suspend fun deleteBlocksByIds(ids: List<Long>)

    /**
     * 只更新章节字数与时间。
     *
     * 正文已经按块写好，章节行不必再回写整章 content：一次 UPDATE 只改两个字段，
     * 千万字章节也不会出现「按一次键就写几十兆」的写放大。
     */
    @Query("UPDATE chapters SET word_count = :wordCount, updated_at = :now WHERE id = :id")
    suspend fun updateWordCount(id: Long, wordCount: Int, now: Long)

    /** 云同步整块替换作品时，清空该作品下的全部章节（含回收站墓碑）。 */
    @Query("DELETE FROM chapters WHERE novel_id = :novelId")
    suspend fun deleteByNovel(novelId: Long)
}