package com.Yunmeng.love.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * 白板/图谱上的一条有向连线：从 [fromNodeId] 指向 [toNodeId]。
 *
 * [label] 预留给关系标签（如「师徒」「伏笔」），当前版本画在连线中点附近。
 */
@Entity(
    tableName = "graph_edges",
    indices = [
        Index(value = ["novel_id"]),
        Index(value = ["from_node_id"]),
        Index(value = ["to_node_id"]),
    ],
)
data class GraphEdgeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "novel_id")
    val novelId: Long,
    @ColumnInfo(name = "from_node_id")
    val fromNodeId: Long,
    @ColumnInfo(name = "to_node_id")
    val toNodeId: Long,
    val label: String = "",
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)
