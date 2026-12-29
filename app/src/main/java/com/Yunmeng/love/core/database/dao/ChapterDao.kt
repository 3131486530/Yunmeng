package com.Yunmeng.love.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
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

    @Query("SELECT * FROM chapters WHERE deleted_at = 0 ORDER BY novel_id ASC, position ASC")
    fun observeAll(): Flow<List<ChapterEntity>>
    @Query("SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE deleted_at = 0 ORDER BY novel_id ASC, position ASC")
    fun observeAllMeta(): Flow<List<ChapterEntity>>

    @Query("SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE novel_id = :novelId AND deleted_at = 0 ORDER BY position ASC")
    fun observeByNovel(novelId: Long): Flow<List<ChapterEntity>>

    @Query("SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE novel_id = :novelId AND deleted_at = 0 ORDER BY position ASC")
    suspend fun listByNovel(novelId: Long): List<ChapterEntity>

    /** 同步导出需要完整正文，单独保留原查询，避免被列表接口的投影波及。 */
    @Query("SELECT * FROM chapters WHERE novel_id = :novelId AND deleted_at = 0 ORDER BY position ASC")
    suspend fun listByNovelWithContent(novelId: Long): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE id = :id AND deleted_at = 0")
    suspend fun findById(id: Long): ChapterEntity?

    /** 只取章节元信息，不含正文：正文可能远超游标窗口，写回时由调用方另行提供。 */
    @Query("SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE id = :id AND deleted_at = 0")
    suspend fun findMeta(id: Long): ChapterEntity?

    /** 正文长度，用于分段读取与超大章节识别。 */
    @Query("SELECT length(content) FROM chapters WHERE id = :id")
    suspend fun contentLength(id: Long): Int?

    /** 正文分段读取，start 从 1 开始，与 SQLite 的 substr 语义一致。 */
    @Query("SELECT substr(content, :start, :length) FROM chapters WHERE id = :id")
    suspend fun contentChunk(id: Long, start: Int, length: Int): String?

    /** 正文超过阈值的章节，导入大文件或历史数据可能命中。 */
    @Query("SELECT id FROM chapters WHERE length(content) > :threshold")
    suspend fun oversizedChapterIds(threshold: Int): List<Long>

    /** 含回收站内的章节，恢复与彻底删除时需要。 */
    @Query("SELECT * FROM chapters WHERE id = :id")
    suspend fun findByIdIncludingDeleted(id: Long): ChapterEntity?

    @Query("SELECT * FROM chapters WHERE novel_id = :novelId AND deleted_at = 0 ORDER BY position ASC LIMIT 1")
    suspend fun firstChapterOf(novelId: Long): ChapterEntity?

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

    @Query(
        "SELECT id, novel_id, title, position, word_count, created_at, updated_at, deleted_at, '' AS content FROM chapters WHERE deleted_at = 0 AND (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%') ORDER BY updated_at DESC LIMIT :limit",
    )
    suspend fun search(keyword: String, limit: Int): List<ChapterEntity>

    /** 云同步整块替换作品时，清空该作品下的全部章节（含回收站墓碑）。 */
    @Query("DELETE FROM chapters WHERE novel_id = :novelId")
    suspend fun deleteByNovel(novelId: Long)
}