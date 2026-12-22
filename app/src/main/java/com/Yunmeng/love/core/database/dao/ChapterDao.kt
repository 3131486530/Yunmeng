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

    @Query("SELECT * FROM chapters ORDER BY novel_id ASC, position ASC")
    fun observeAll(): Flow<List<ChapterEntity>>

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

    @Query("SELECT COALESCE(SUM(word_count), 0) FROM chapters WHERE novel_id = :novelId")
    suspend fun totalWordCount(novelId: Long): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM chapters WHERE novel_id = :novelId")
    suspend fun maxPosition(novelId: Long): Int

    @Query("UPDATE chapters SET position = position - 1 WHERE novel_id = :novelId AND position > :position")
    suspend fun shiftPositionsAfter(novelId: Long, position: Int)
    @Query("SELECT * FROM chapters WHERE title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%' ORDER BY updated_at DESC LIMIT :limit")
    suspend fun search(keyword: String, limit: Int): List<ChapterEntity>
}
