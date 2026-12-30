package com.Yunmeng.love.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * 翻译缓存。
 *
 * 按「类目 : 主体 id」为主键，正文超长时按 [origin] 切成多片分别存，
 * 避免单行超过 SQLite 游标窗口上限（约 2MB）。
 */
@Entity(
    tableName = "translation_cache",
    indices = [
        Index(value = ["cache_key"], unique = true),
        Index(value = ["origin"]),
        Index(value = ["accessed_at"]),
        Index(value = ["kind", "source_hash"]),
    ],
)
data class TranslationCacheEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    /** 唯一键：类目:id 或 类目:id#片号。 */
    @ColumnInfo(name = "cache_key")
    val cacheKey: String,
    /** 类目：episode_title / episode_body / episode_comment / work_header 等。 */
    val kind: String,
    /** 同一主体所有分片的公共前缀，用于整体读取与整体清理。 */
    val origin: String,
    val translated: String,
    @ColumnInfo(name = "char_count")
    val charCount: Int,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "accessed_at")
    val accessedAt: Long,
    /**
     * 原文指纹：长度 + 64 位哈希，按原文查译文时走这一列的索引。
     *
     * 以前「原文 → 译文」只存在内存里，进程一重建就没了，同一段日文换个页面又被翻一遍；
     * 整段原文又没法当 SQL 参数（几千字一段），所以落库只存指纹。
     * 合计 64 位哈希叠长度，几百万条量级的碰撞概率可以忽略。
     */
    @ColumnInfo(name = "source_hash", defaultValue = "")
    val sourceHash: String = "",
)