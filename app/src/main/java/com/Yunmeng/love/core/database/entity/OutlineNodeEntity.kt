package com.Yunmeng.love.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * 大纲节点。一个作品一棵树，用 parent_id 表父子关系，parent_id 为 null 表示顶层。
 *
 * 同级排序不用整数下标：大纲会频繁插入、拖位，整数下标每次都要重排整段。
 * 这里沿用 LexoRank 思路，用 base62 字符串 [rank] 作为排序键，
 * 在相邻两键之间取中生成新键，插入时只改一行。
 */
@Entity(
    tableName = "outline_nodes",
    indices = [
        Index(value = ["novel_id"]),
        Index(value = ["parent_id"]),
    ],
)
data class OutlineNodeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "novel_id")
    val novelId: Long,
    /** 上级节点，null 表示顶层。 */
    @ColumnInfo(name = "parent_id")
    val parentId: Long? = null,
    val title: String,
    /** 这一节的梗概，允许为空。 */
    val summary: String = "",
    /** 同级排序键，二进制比较即字典序。列名避开 SQL 的 rank 关键字。 */
    @ColumnInfo(name = "sort_rank")
    val rank: String,
    /** 对应正文章节，用于从大纲直接跳到正文。 */
    @ColumnInfo(name = "chapter_id")
    val chapterId: Long? = null,
    /** 是否折叠子节点，只影响展示。 */
    val collapsed: Boolean = false,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
