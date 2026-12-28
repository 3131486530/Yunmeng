package com.Yunmeng.love.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.Yunmeng.love.core.database.entity.GraphEdgeEntity
import com.Yunmeng.love.core.database.entity.GraphNodeEntity
import kotlinx.coroutines.flow.Flow

/** 白板/图谱：节点与连线两张表放在一个 DAO 里，删除节点时要连带清理它的连线。 */
@Dao
interface GraphDao {

    // 画布只需要标题与位置，备注不进列表：单个节点的备注可能超过 CursorWindow 的 2MB 上限，
    // 一次把整表备注读进游标会直接抛 SQLiteBlobTooBigException。
    @Query(
        "SELECT id, novel_id, title, '' AS body, x, y, color_index, chapter_id, created_at, updated_at " +
            "FROM graph_nodes WHERE novel_id = :novelId ORDER BY id ASC",
    )
    fun observeNodes(novelId: Long): Flow<List<GraphNodeEntity>>

    @Query("SELECT length(body) FROM graph_nodes WHERE id = :id")
    suspend fun bodyLength(id: Long): Int?

    @Query("SELECT substr(body, :start, :length) FROM graph_nodes WHERE id = :id")
    suspend fun bodyChunk(id: Long, start: Int, length: Int): String?

    @Query("SELECT * FROM graph_edges WHERE novel_id = :novelId ORDER BY id ASC")
    fun observeEdges(novelId: Long): Flow<List<GraphEdgeEntity>>

    @Query(
        "SELECT id, novel_id, title, '' AS body, x, y, color_index, chapter_id, created_at, updated_at " +
            "FROM graph_nodes WHERE novel_id = :novelId ORDER BY id ASC",
    )
    suspend fun listNodes(novelId: Long): List<GraphNodeEntity>

    @Query("SELECT * FROM graph_nodes WHERE id = :id")
    suspend fun findNode(id: Long): GraphNodeEntity?

    /** 只取节点元信息，不含备注：写回时备注由调用方整段提供，无需先把旧备注读进游标。 */
    @Query(
        "SELECT id, novel_id, title, '' AS body, x, y, color_index, chapter_id, created_at, updated_at " +
            "FROM graph_nodes WHERE id = :id",
    )
    suspend fun findNodeMeta(id: Long): GraphNodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNode(node: GraphNodeEntity): Long

    @Update
    suspend fun updateNode(node: GraphNodeEntity)

    @Query("UPDATE graph_nodes SET x = :x, y = :y, updated_at = :now WHERE id = :id")
    suspend fun updateNodePosition(id: Long, x: Float, y: Float, now: Long)

    @Query("DELETE FROM graph_nodes WHERE id = :id")
    suspend fun deleteNode(id: Long)

    @Query("SELECT * FROM graph_edges WHERE novel_id = :novelId AND from_node_id = :from AND to_node_id = :to")
    suspend fun findEdge(novelId: Long, from: Long, to: Long): List<GraphEdgeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEdge(edge: GraphEdgeEntity): Long

    @Query("DELETE FROM graph_edges WHERE id = :id")
    suspend fun deleteEdge(id: Long)

    @Query("DELETE FROM graph_edges WHERE novel_id = :novelId AND (from_node_id = :nodeId OR to_node_id = :nodeId)")
    suspend fun deleteEdgesOfNode(novelId: Long, nodeId: Long)

    @Query("DELETE FROM graph_edges WHERE novel_id = :novelId")
    suspend fun deleteEdgesByNovel(novelId: Long)

    @Query("DELETE FROM graph_nodes WHERE novel_id = :novelId")
    suspend fun deleteNodesByNovel(novelId: Long)
}
