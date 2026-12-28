package com.Yunmeng.love.core.database.entity

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/**
 * 每日写作量快照。
 *
 * 以本地日期（yyyy-MM-dd）为主键，一天一行；编辑器每次保存只累加净增字数，
 * 删除文字不扣减，保证统计口径是「当日写出来的量」。
 */
@Entity(tableName = "writing_stats")
data class WritingStatEntity(
    @PrimaryKey val dateKey: String,
    val wordsAdded: Int = 0,
    val minutes: Int = 0,
    val updatedAt: Long = 0L,
)
