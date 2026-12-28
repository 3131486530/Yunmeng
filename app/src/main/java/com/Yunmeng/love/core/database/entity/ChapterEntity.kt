package com.Yunmeng.love.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * 章节条目。删除作品时级联删除，序号在同一作品内唯一。
 */
@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = NovelEntity::class,
            parentColumns = ["id"],
            childColumns = ["novel_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["novel_id", "position"], unique = true),
        Index(value = ["novel_id"]),
        Index(value = ["deleted_at"]),
    ],
)
data class ChapterEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "novel_id")
    val novelId: Long,
    val title: String,
    val content: String = "",
    val position: Int = 0,
    @ColumnInfo(name = "word_count")
    val wordCount: Int = 0,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    /**
     * 移入回收站的时间，0 表示章节仍在作品内。
     * 移入回收站时 [position] 会被改写为负数，保证同一作品内唯一索引不被占用，
     * 也让在架章节的排序不受影响。
     */
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long = 0L,
)