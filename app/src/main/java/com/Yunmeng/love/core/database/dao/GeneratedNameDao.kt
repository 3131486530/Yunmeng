package com.Yunmeng.love.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.Yunmeng.love.core.database.entity.GeneratedNameEntity
import kotlinx.coroutines.flow.Flow

/** 随机取名结果读写。 */
@Dao
interface GeneratedNameDao {

    @Query("SELECT * FROM generated_names ORDER BY favorite DESC, createdAt DESC, id DESC")
    fun observeAll(): Flow<List<GeneratedNameEntity>>

    @Query("SELECT name FROM generated_names")
    suspend fun listNames(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entities: List<GeneratedNameEntity>)

    @Query("UPDATE generated_names SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM generated_names WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM generated_names WHERE favorite = 0")
    suspend fun clearUnfavorited()
}
