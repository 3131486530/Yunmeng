package com.Yunmeng.love.core.database.entity

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * 随机取名结果。
 *
 * 同一风格下姓名唯一（唯一索引 name + style），重复生成会被忽略而不是报错，
 * 收藏标记直接落在本表，避免再建一张表。
 */
@Entity(
    tableName = "generated_names",
    indices = [Index(value = ["name", "style"], unique = true)],
)
data class GeneratedNameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val style: String,
    val favorite: Boolean = false,
    val createdAt: Long = 0L,
)
