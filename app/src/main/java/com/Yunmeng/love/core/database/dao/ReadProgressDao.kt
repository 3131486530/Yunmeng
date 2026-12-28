package com.Yunmeng.love.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.Yunmeng.love.core.database.entity.ReadProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadProgressDao {

    @Query("SELECT * FROM read_progress WHERE novel_id = :novelId")
    fun observe(novelId: Long): Flow<ReadProgressEntity?>

    @Query("SELECT * FROM read_progress WHERE novel_id = :novelId")
    suspend fun find(novelId: Long): ReadProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: ReadProgressEntity)

    @Query("DELETE FROM read_progress WHERE novel_id = :novelId")
    suspend fun delete(novelId: Long)
}
