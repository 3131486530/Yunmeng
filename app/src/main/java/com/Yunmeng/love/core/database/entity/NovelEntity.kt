package com.Yunmeng.love.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 书架条目。对应旧版 Flutter 项目的 Novel 模型，字段保留语义以便后续逻辑迁移。
 */
@Entity(
    tableName = "novels",
    indices = [
        Index(value = ["updated_at"]),
        Index(value = ["title"]),
    ],
)
data class NovelEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val author: String = "",
    @ColumnInfo(name = "cover_url")
    val coverUrl: String? = null,
    val summary: String = "",
    @ColumnInfo(name = "word_count")
    val wordCount: Int = 0,
    @ColumnInfo(name = "chapter_count")
    val chapterCount: Int = 0,
    @ColumnInfo(name = "is_pinned")
    val isPinned: Boolean = false,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)