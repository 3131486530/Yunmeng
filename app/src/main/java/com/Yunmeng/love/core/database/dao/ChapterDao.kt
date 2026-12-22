package com.Yunmeng.love.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.Yunmeng.love.core.database.entity.ChapterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChapterDao {

    @Query("SELECT * FROM chapters WHERE novel_id = :novelId ORDER BY position ASC")
    fun observeByNovel(novelId: Long): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE id = :id")
    suspend fun findById(id: Long): ChapterEntity?

    @Query("SELECT * FROM chapters WHERE novel_id = :novelId ORDER BY position ASC LIMIT 1")
    suspend fun firstChapterOf(novelId: Long): ChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(chapter: ChapterEntity): Long

    @Update
    suspend fun update(chapter: ChapterEntity)

    @Query("DELETE FROM chapters WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM chapters WHERE novel_id = :novelId")
    suspend fun countOf(novelId: Long): Int
}