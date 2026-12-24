package com.Yunmeng.love.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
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

    @Query("SELECT * FROM chapters WHERE novel_id = :novelId AND deleted_at = 0 ORDER BY position ASC")
    fun observeByNovel(novelId: Long): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE novel_id = :novelId AND deleted_at = 0 ORDER BY position ASC")
    suspend fun listByNovel(novelId: Long): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE id = :id AND deleted_at = 0")
    suspend fun findById(id: Long): ChapterEntity?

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
    @Query("SELECT * FROM chapters WHERE deleted_at != 0 ORDER BY deleted_at DESC")
    fun observeRecycled(): Flow<List<ChapterEntity>>

    @Query("DELETE FROM chapters WHERE deleted_at != 0")
    suspend fun purgeRecycled(): Int

    @Query("DELETE FROM chapters WHERE deleted_at != 0 AND id IN (:ids)")
    suspend fun purgeRecycledBatch(ids: List<Long>): Int

    @Query(
        "SELECT * FROM chapters WHERE deleted_at = 0 AND (title LIKE '%' || :keyword || '%' " +
            "OR content LIKE '%' || :keyword || '%') ORDER BY updated_at DESC LIMIT :limit",
    )
    suspend fun search(keyword: String, limit: Int): List<ChapterEntity>

    /** 云同步整块替换作品时，清空该作品下的全部章节（含回收站墓碑）。 */
    @Query("DELETE FROM chapters WHERE novel_id = :novelId")
    suspend fun deleteByNovel(novelId: Long)
}