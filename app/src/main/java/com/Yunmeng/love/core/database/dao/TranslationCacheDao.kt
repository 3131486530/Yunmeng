package com.Yunmeng.love.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.Yunmeng.love.core.database.entity.TranslationCacheEntity

/** 翻译缓存的读写。按 origin 整体读取，按 cache_key 精确命中。 */
@Dao
interface TranslationCacheDao {

    /** 按主体前缀取出全部分片，按片号顺序返回。 */
    @Query("SELECT * FROM translation_cache WHERE origin = :origin ORDER BY cache_key ASC")
    suspend fun findByOrigin(origin: String): List<TranslationCacheEntity>

    @Query("SELECT * FROM translation_cache WHERE cache_key IN (:keys)")
    suspend fun findByKeys(keys: List<String>): List<TranslationCacheEntity>

    /**
     * 按原文指纹取译文：同一段日文不管在哪个页面用哪个键翻过，都能命中同一份。
     *
     * 命中走 (kind, source_hash) 索引，表里放上亿字、几百万行也只扫到这几条。
     */
    @Query("SELECT * FROM translation_cache WHERE kind = :kind AND source_hash IN (:hashes)")
    suspend fun findBySourceHashes(kind: String, hashes: List<String>): List<TranslationCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TranslationCacheEntity>)

    /** 覆盖同一主体的旧译文（重新翻译时先清后写）。 */
    @Query("DELETE FROM translation_cache WHERE origin = :origin")
    suspend fun deleteByOrigin(origin: String)

    @Query("UPDATE translation_cache SET accessed_at = :now WHERE origin = :origin")
    suspend fun touchOrigin(origin: String, now: Long)

    @Query("SELECT COALESCE(SUM(char_count), 0) FROM translation_cache")
    suspend fun totalChars(): Int

    @Query("SELECT COUNT(*) FROM translation_cache")
    suspend fun count(): Int

    @Query("DELETE FROM translation_cache")
    suspend fun clearAll()
}