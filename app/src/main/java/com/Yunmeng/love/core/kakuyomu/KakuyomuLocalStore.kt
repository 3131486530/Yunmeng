package com.Yunmeng.love.core.kakuyomu

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/**
 * 阅读进度：只记读到哪一话，不记页内滚动位置。
 *
 * [index] 是该话在目录中的下标（从 0 开始），站点正文按话取回，记住话序号再进阅读页已经够用。
 */
data class KakuyomuProgress(
    val episodeId: String,
    val index: Int,
    val readAt: Long,
)

/** 收藏快照：只存列表展示要用的字段，与旧版一致，不代表站点账号的收藏状态。 */
data class KakuyomuFavorite(
    val workId: String,
    val title: String,
    val authorName: String,
    val updatedAt: String?,
    val savedAt: Long,
)

private val Context.kakuyomuDataStore by preferencesDataStore(name = "kakuyomu_local")

private const val FAVORITES_KEY = "favorites"
private const val SORT_KEY = "favorites.sort"
private const val PROGRESS_PREFIX = "progress."
private const val SEPARATOR = "|"

/**
 * 轻小说的本地数据：阅读进度与收藏。
 *
 * 进度按作品 ID 分行存「话ID|下标|时间」，收藏存一段 JSON 数组（新的在前），
 * 都不参与云同步，不同设备各自记录。
 */
class KakuyomuLocalStore(context: Context) {

    private val data = context.applicationContext.kakuyomuDataStore

    suspend fun readProgress(workId: String): KakuyomuProgress? {
        if (workId.isEmpty()) return null
        val raw = data.data.first()[progressKey(workId)]
        if (raw.isNullOrEmpty()) return null
        val parts = raw.split(SEPARATOR)
        if (parts.size < 2) return null
        val index = parts[1].toIntOrNull()
        if (index == null || index < 0) return null
        return KakuyomuProgress(
            episodeId = parts[0],
            index = index,
            readAt = parts.getOrNull(2)?.toLongOrNull() ?: 0L,
        )
    }

    suspend fun saveProgress(workId: String, progress: KakuyomuProgress) {
        if (workId.isEmpty()) return
        val key = progressKey(workId)
        val value = listOf(
            progress.episodeId,
            progress.index.toString(),
            progress.readAt.toString(),
        ).joinToString(SEPARATOR)
        data.edit { prefs -> prefs[key] = value }
    }

    suspend fun clearProgress(workId: String) {
        if (workId.isEmpty()) return
        val key = progressKey(workId)
        data.edit { prefs -> prefs.remove(key) }
    }

    suspend fun favorites(): List<KakuyomuFavorite> = readFavorites()

    suspend fun isFavorite(workId: String): Boolean =
        readFavorites().any { it.workId == workId }

    /** 切换收藏，返回切换后是否已收藏。 */
    suspend fun toggleFavorite(favorite: KakuyomuFavorite): Boolean {
        val items = readFavorites().toMutableList()
        val existing = items.firstOrNull { it.workId == favorite.workId }
        if (existing != null) {
            items.remove(existing)
            writeFavorites(items)
            return false
        }
        items.add(0, favorite)
        writeFavorites(items)
        return true
    }

    /** 撤销取消收藏：已存在则不重复写入。 */
    suspend fun restoreFavorite(favorite: KakuyomuFavorite) {
        val items = readFavorites().toMutableList()
        if (items.any { it.workId == favorite.workId }) return
        val index = items.indexOfFirst { it.savedAt < favorite.savedAt }
        if (index < 0) items.add(favorite) else items.add(index, favorite)
        writeFavorites(items)
    }

    private fun progressKey(workId: String) = stringPreferencesKey(PROGRESS_PREFIX + workId)

    /** 收藏列表的实时流：收藏页与入口卡片都靠它刷新，增删一次只读一遍盘。 */
    fun favoritesFlow(): Flow<List<KakuyomuFavorite>> =
        data.data.map { prefs -> parseFavorites(prefs[stringPreferencesKey(FAVORITES_KEY)]) }

    /** 排列方式，认不出来就用「最近收藏」。 */
    fun sortModeFlow(): Flow<String> =
        data.data.map { prefs -> prefs[stringPreferencesKey(SORT_KEY)].orEmpty() }

    suspend fun saveSortMode(name: String) {
        data.edit { prefs -> prefs[stringPreferencesKey(SORT_KEY)] = name }
    }

    /** 取消收藏，返回是否真的删掉了。 */
    suspend fun removeFavorite(workId: String): Boolean {
        val items = readFavorites().toMutableList()
        if (!items.removeAll { it.workId == workId }) return false
        writeFavorites(items)
        return true
    }

    /** 清空收藏，返回清掉几部。 */
    suspend fun clearFavorites(): Int {
        val count = readFavorites().size
        if (count == 0) return 0
        writeFavorites(emptyList())
        return count
    }

    private suspend fun readFavorites(): List<KakuyomuFavorite> =
        parseFavorites(data.data.first()[stringPreferencesKey(FAVORITES_KEY)])

    private fun parseFavorites(raw: String?): List<KakuyomuFavorite> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val items = mutableListOf<KakuyomuFavorite>()
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val workId = obj.optString("workId")
            if (workId.isEmpty()) continue
            items.add(
                KakuyomuFavorite(
                    workId = workId,
                    title = obj.optString("title"),
                    authorName = obj.optString("authorName"),
                    updatedAt = obj.optString("updatedAt").takeIf { it.isNotEmpty() },
                    savedAt = obj.optLong("savedAt"),
                ),
            )
        }
        return items
    }

    private suspend fun writeFavorites(items: List<KakuyomuFavorite>) {
        val array = JSONArray()
        items.forEach { favorite ->
            array.put(
                JSONObject()
                    .put("workId", favorite.workId)
                    .put("title", favorite.title)
                    .put("authorName", favorite.authorName)
                    .put("updatedAt", favorite.updatedAt.orEmpty())
                    .put("savedAt", favorite.savedAt),
            )
        }
        data.edit { prefs -> prefs[stringPreferencesKey(FAVORITES_KEY)] = array.toString() }
    }
}