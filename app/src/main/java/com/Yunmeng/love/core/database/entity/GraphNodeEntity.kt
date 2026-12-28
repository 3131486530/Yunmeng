package com.Yunmeng.love.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * 白板/图谱上的一个节点。
 *
 * [x] 与 [y] 是世界坐标（像素单位，与屏幕缩放无关），原点在画布中心附近，
 * 因此可以是负数；渲染时统一乘缩放比例再加视口平移量。
 */
@Entity(
    tableName = "graph_nodes",
    indices = [
        Index(value = ["novel_id"]),
        Index(value = ["chapter_id"]),
    ],
)
data class GraphNodeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "novel_id")
    val novelId: Long,
    val title: String,
    val body: String = "",
    val x: Float,
    val y: Float,
    @ColumnInfo(name = "color_index")
    val colorIndex: Int = 0,
    @ColumnInfo(name = "chapter_id")
    val chapterId: Long? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
