package com.Yunmeng.love.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.Yunmeng.love.core.database.entity.OutlineNodeEntity
import kotlinx.coroutines.flow.Flow

/**
 * 大纲节点访问层。
 *
 * 树结构在内存里组装：这里统一按 [OutlineNodeEntity.rank] 升序取出全作品的节点，
 * 调用方按 parentId 分组。因为排序键在同一作品内全局递增分配，
 * 同一父节点下的相对顺序与全局顺序一致，分组后不需要再排一次。
 */
@Dao
interface OutlineNodeDao {

    @Query("SELECT * FROM outline_nodes WHERE novel_id = :novelId ORDER BY sort_rank ASC")
    fun observeByNovel(novelId: Long): Flow<List<OutlineNodeEntity>>

    @Query("SELECT * FROM outline_nodes WHERE novel_id = :novelId ORDER BY sort_rank ASC")
    suspend fun listByNovel(novelId: Long): List<OutlineNodeEntity>

    @Query("SELECT * FROM outline_nodes WHERE id = :id")
    suspend fun findById(id: Long): OutlineNodeEntity?

    /** 同一父节点下的兄弟，按排序键升序。parentId 为 null 时取顶层。 */
    @Query(
        "SELECT * FROM outline_nodes WHERE novel_id = :novelId " +
            "AND ((:parentId IS NULL AND parent_id IS NULL) OR parent_id = :parentId) ORDER BY sort_rank ASC",
    )
    suspend fun siblings(novelId: Long, parentId: Long?): List<OutlineNodeEntity>

    @Query("SELECT COUNT(*) FROM outline_nodes WHERE novel_id = :novelId")
    suspend fun countOf(novelId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(node: OutlineNodeEntity): Long

    @Update
    suspend fun update(node: OutlineNodeEntity)

    /** 只改层级与排序键，避免覆盖正文编辑中的标题与梗概。 */
    @Query("UPDATE outline_nodes SET parent_id = :parentId, sort_rank = :rank, updated_at = :now WHERE id = :id")
    suspend fun moveNode(id: Long, parentId: Long?, rank: String, now: Long): Int

    @Query("UPDATE outline_nodes SET collapsed = :collapsed WHERE id = :id")
    suspend fun setCollapsed(id: Long, collapsed: Boolean)

    @Query("DELETE FROM outline_nodes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM outline_nodes WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM outline_nodes WHERE novel_id = :novelId")
    suspend fun deleteByNovel(novelId: Long)

    /** 云同步导入需要新分配 id 时使用：插入并回传自增主键。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReturningId(node: OutlineNodeEntity): Long
}
