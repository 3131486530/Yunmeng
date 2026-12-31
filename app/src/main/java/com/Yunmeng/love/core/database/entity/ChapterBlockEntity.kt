package com.Yunmeng.love.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * 章节正文块。
 *
 * 千万字级正文不再整章一行存放：一章切成几百到几千块，每块几千字。
 * 编辑只重写动过的那一块，读正文按块拼，单行永远不会顶到 SQLite 的游标窗口上限。
 *
 * [pos] 是块内的分数顺序键：块间插入取相邻两块中点，插到没有空隙时整章重编号，
 * 中间插入只改一行，不做后续块的顺序重排。同一章内 [pos] 唯一。
 */
@Entity(
    tableName = "chapter_blocks",
    foreignKeys = [
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapter_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["chapter_id", "pos"], unique = true),
    ],
)
data class ChapterBlockEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "chapter_id")
    val chapterId: Long,
    /** 分数顺序键，同一章内唯一，块间插入取中点。 */
    val pos: Long,
    val text: String = "",
    /** 块内字符数，与 text.length 一致，单独存一列便于统计不读正文。 */
    @ColumnInfo(name = "char_count")
    val charCount: Int = 0,
    /** 块内字数，口径与 TextMetrics.countWords 一致。 */
    @ColumnInfo(name = "word_count")
    val wordCount: Int = 0,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = 0L,
)
