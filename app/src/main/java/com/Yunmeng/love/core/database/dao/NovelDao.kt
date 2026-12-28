package com.Yunmeng.love.core.database.dao

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.Yunmeng.love.core.database.entity.NovelEntity
import kotlinx.coroutines.flow.Flow

/**
 * 书架与回收站共用的作品访问层。
 *
 * 语义约定：`deleted_at = 0` 表示作品仍在书架，非 0 表示移入回收站的时间戳。
 * 对应旧版 Flutter 的 `BookModel` 与 `RecycleBinModel`：旧版把整本书的目录搬进
 * 回收站目录并另存一条回收记录，原生版正文就在数据库里，因此用一列时间戳区分。
 */
@Dao
interface NovelDao {

    /** 书架列表：只取在架作品，置顶优先、最近更新在前。 */
    @Query("SELECT * FROM novels WHERE deleted_at = 0 ORDER BY is_pinned DESC, updated_at DESC")
    fun observeAll(): Flow<List<NovelEntity>>

    /** 全量作品（含回收站内），用于给章节回收项补书名。 */
    @Query("SELECT * FROM novels ORDER BY is_pinned DESC, updated_at DESC")
    fun observeAllIncludingDeleted(): Flow<List<NovelEntity>>

    @Query("SELECT * FROM novels WHERE id = :id AND deleted_at = 0")
    fun observeById(id: Long): Flow<NovelEntity?>

    @Query("SELECT * FROM novels WHERE id = :id AND deleted_at = 0")
    suspend fun findById(id: Long): NovelEntity?

    /** 含回收站内的作品，恢复与彻底删除时需要。 */
    @Query("SELECT * FROM novels WHERE id = :id")
    suspend fun findByIdIncludingDeleted(id: Long): NovelEntity?

    /** 回收站里的作品，最近删除的在前。 */
    @Query("SELECT * FROM novels WHERE deleted_at != 0 ORDER BY deleted_at DESC")
    fun observeRecycled(): Flow<List<NovelEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(novel: NovelEntity): Long

    @Update
    suspend fun update(novel: NovelEntity)

    @Delete
    suspend fun delete(novel: NovelEntity)

    /** 彻底删除：章节由外键级联一并删除。 */
    @Query("DELETE FROM novels WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE novels SET is_pinned = :pinned, updated_at = :now WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, now: Long)

    @Query("UPDATE novels SET cover_url = :coverName, updated_at = :now WHERE id = :id")
    suspend fun setCoverName(id: Long, coverName: String?, now: Long)

    /** 移入回收站，重复调用不会刷新已记录的删除时间。 */
    @Query("UPDATE novels SET deleted_at = :now WHERE id = :id AND deleted_at = 0")
    suspend fun moveToRecycleBin(id: Long, now: Long): Int

    @Query("UPDATE novels SET deleted_at = :now WHERE id IN (:ids) AND deleted_at = 0")
    suspend fun moveToRecycleBinBatch(ids: List<Long>, now: Long): Int

    @Query("UPDATE novels SET deleted_at = 0 WHERE id = :id")
    suspend fun restoreFromRecycleBin(id: Long): Int

    @Query("UPDATE novels SET deleted_at = 0 WHERE id IN (:ids)")
    suspend fun restoreFromRecycleBinBatch(ids: List<Long>): Int

    /** 清空回收站中的作品。 */
    @Query("DELETE FROM novels WHERE deleted_at != 0")
    suspend fun purgeRecycled(): Int

    @Query("DELETE FROM novels WHERE deleted_at != 0 AND id IN (:ids)")
    suspend fun purgeRecycledBatch(ids: List<Long>): Int
}