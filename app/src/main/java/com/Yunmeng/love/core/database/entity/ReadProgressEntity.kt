package com.Yunmeng.love.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** 单部作品的阅读进度：记录最后阅读章节与段落位置。 */
@Entity(tableName = "read_progress")
data class ReadProgressEntity(
    @PrimaryKey
    @ColumnInfo(name = "novel_id")
    val novelId: Long,
    @ColumnInfo(name = "chapter_id")
    val chapterId: Long,
    @ColumnInfo(name = "paragraph_index")
    val paragraphIndex: Int,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
