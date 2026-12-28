package com.Yunmeng.love.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.Yunmeng.love.core.database.entity.WritingStatEntity
import kotlinx.coroutines.flow.Flow

/** 每日写作量读写。 */
@Dao
interface WritingStatDao {

    @Query("SELECT * FROM writing_stats ORDER BY dateKey DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<WritingStatEntity>>

    @Query("SELECT * FROM writing_stats ORDER BY dateKey DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<WritingStatEntity>

    /**
     * 累加当日净增字数。
     *
     * 直接走 SQLite 的 UPSERT，避免「先查再插」的并发覆盖问题。
     */
    @Query(
        "INSERT INTO writing_stats (dateKey, wordsAdded, minutes, updatedAt) " +
            "VALUES (:dateKey, :words, 0, :now) " +
            "ON CONFLICT(dateKey) DO UPDATE SET wordsAdded = wordsAdded + :words, updatedAt = :now",
    )
    suspend fun addWords(dateKey: String, words: Int, now: Long)

    @Query("SELECT * FROM writing_stats WHERE dateKey = :dateKey")
    suspend fun findByKey(dateKey: String): WritingStatEntity?

    /** 云同步：导出全部每日写作量。 */
    @Query("SELECT * FROM writing_stats ORDER BY dateKey DESC")
    suspend fun listAll(): List<WritingStatEntity>

    /** 云同步：按 dateKey 覆盖写入。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<WritingStatEntity>)
}
