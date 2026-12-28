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
 * 阅读进度：记到第几话的第几页。
 *
 * [index] 是该话在目录中的下标（从 0 开始），[page] 是该话内的页码（从 0 开始），
 * 再次打开同一话时直接回到上次那一页；旧版本只存「话ID|下标|时间」，读出来的 [page] 为 0。
 */
data class KakuyomuProgress(
    val episodeId: String,
    val index: Int,
    val readAt: Long,
    val page: Int = 0,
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
private const val SEARCH_KEY = "search"
private const val PUBLICATION_KEY = "publication"
private const val PROGRESS_PREFIX = "progress."
private const val EPISODE_PAGE_PREFIX = "episodePage."
private const val SEPARATOR = "|"

/** 每话页码表里条目之间的分隔符，条目内部仍是「话ID|页码」。 */
private const val ENTRY_SEPARATOR = ";"

/** 每话页码最多记住的话数：新的在前，超出丢弃最旧的，避免长期积累。 */
private const val EPISODE_PAGE_KEEP = 60

/**
 * 首页的搜索与筛选条件：关掉页面再回来还是上次那一批。
 *
 * 字段都用枚举的站点取值存字符串，认不出来的值在还原时回落到默认项，
 * 站点以后调整枚举也不会让页面起不来。
 */
data class KakuyomuSearchPrefs(
    val keyword: String = "",
    val genre: String = "",
    val period: String = "",
    val length: String = "",
    val order: String = "",
    val hideRead: Boolean = false,
    val history: List<String> = emptyList(),
)

/**
 * 轻小说的本地数据：阅读进度与收藏。
 *
 * 进度按作品 ID 分行存「话ID|下标|时间」，收藏存一段 JSON 数组（新的在前），
 * 都不参与云同步，不同设备各自记录。
 */
class KakuyomuLocalStore(context: Context) {

    private val data = context.applicationContext.kakuyomuDataStore

    /** 从后一话往回翻的目标话：作品 ID 到话 ID，内存态，翻过去读完就清掉。 */
    private val entryFromNext = mutableMapOf<String, Pair<String, Long>>()

    suspend fun readProgress(workId: String): KakuyomuProgress? {
        if (workId.isEmpty()) return null
        val raw = data.data.first()[progressKey(workId)]
        if (raw.isNullOrEmpty()) return null
        val parts = raw.split(SEPARATOR)
        if (parts.size < 2) return null
        val index = parts[1].toIntOrNull()
        if (index == null || index < 0) return null
        // 新版存「话ID|下标|页码|时间」，旧版存「话ID|下标|时间」。
        val paged = parts.size >= 4
        return KakuyomuProgress(
            episodeId = parts[0],
            index = index,
            readAt = (if (paged) parts.getOrNull(3) else parts.getOrNull(2))?.toLongOrNull() ?: 0L,
            page = if (paged) (parts[2].toIntOrNull() ?: 0).coerceAtLeast(0) else 0,
        )
    }

    suspend fun saveProgress(workId: String, progress: KakuyomuProgress) {
        if (workId.isEmpty()) return
        val key = progressKey(workId)
        val value = listOf(
            progress.episodeId,
            progress.index.toString(),
            progress.page.coerceAtLeast(0).toString(),
            progress.readAt.toString(),
        ).joinToString(SEPARATOR)
        data.edit { prefs -> prefs[key] = value }
    }

    suspend fun clearProgress(workId: String) {
        if (workId.isEmpty()) return
        val key = progressKey(workId)
        data.edit { prefs -> prefs.remove(key) }
    }

    /**
     * 某一话上次读到的页码。
     *
     * 原来的进度每条作品只存「当前这一话 + 页码」，翻到别的话就把上一话的页码覆盖掉了，
     * 从下一话往回翻时读不到上一话的页码，只能退回第一页。这里按话各记一条，翻回来还是原来那页。
     */
    suspend fun readEpisodePage(workId: String, episodeId: String): Int? {
        if (workId.isEmpty() || episodeId.isEmpty()) return null
        val raw = data.data.first()[episodePageKey(workId)]
        if (raw.isNullOrEmpty()) return null
        for (entry in raw.split(ENTRY_SEPARATOR)) {
            val cut = entry.lastIndexOf(SEPARATOR)
            if (cut <= 0) continue
            if (entry.substring(0, cut) != episodeId) continue
            return entry.substring(cut + 1).toIntOrNull()?.coerceAtLeast(0)
        }
        return null
    }

    /** 记录某一话读到第几页，只保留最近 [EPISODE_PAGE_KEEP] 话。 */
    suspend fun saveEpisodePage(workId: String, episodeId: String, page: Int) {
        if (workId.isEmpty() || episodeId.isEmpty()) return
        val key = episodePageKey(workId)
        val safe = page.coerceAtLeast(0)
        val entry = episodeId + SEPARATOR + safe
        data.edit { prefs ->
            val kept = prefs[key].orEmpty()
                .split(ENTRY_SEPARATOR)
                .filter { it.isNotEmpty() }
                .filterNot { it.substringBeforeLast(SEPARATOR) == episodeId }
                .toMutableList()
            kept.add(0, entry)
            while (kept.size > EPISODE_PAGE_KEEP) kept.removeAt(kept.lastIndex)
            prefs[key] = kept.joinToString(ENTRY_SEPARATOR)
        }
    }

    /**
     * 标记「接下来这一话是从后一话往回翻进来的」。
     *
     * 只放在内存里：翻页是同步动作，紧接着就要读页码，走盘会让导航与读取抢先后。
     * 进程重启后重新从目录进也仍然按记住的页码打开，不会因为丢了标记退回首读的第一页。
     */
    private companion object {
        /** 回翻标记的有效时间窗。 */
        const val ENTRY_FROM_NEXT_WINDOW_MS = 10_000L
    }

    fun markEntryFromNextEpisode(workId: String, episodeId: String) {
        if (workId.isEmpty() || episodeId.isEmpty()) return
        entryFromNext[workId] = episodeId to System.currentTimeMillis()
    }

    /**
     * 判断本次是否从后一话翻进来。
     *
     * 标记带时间窗、可重复读取：新页面加载时 ViewModel 可能被创建不止一次，
     * 一次性消费会让第二次拿不到标记，表现为「回翻落到第一页」。
     */
    fun consumeEntryFromNextEpisode(workId: String, episodeId: String): Boolean {
        if (workId.isEmpty() || episodeId.isEmpty()) return false
        val marked = entryFromNext[workId] ?: return false
        if (marked.first != episodeId) return false
        if (System.currentTimeMillis() - marked.second > ENTRY_FROM_NEXT_WINDOW_MS) {
            entryFromNext.remove(workId)
            return false
        }
        return true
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

    /** 有阅读进度的作品 ID 集合：首页的「只看未读」按它过滤。 */
    suspend fun readWorkIds(): Set<String> {
        val prefs = data.data.first()
        return prefs.asMap().keys
            .map { it.name }
            .filter { it.startsWith(PROGRESS_PREFIX) }
            .mapTo(mutableSetOf()) { it.removePrefix(PROGRESS_PREFIX) }
    }

    /** 首页搜索与筛选条件。 */
    suspend fun readSearchPrefs(): KakuyomuSearchPrefs {
        val raw = data.data.first()[stringPreferencesKey(SEARCH_KEY)]
        if (raw.isNullOrBlank()) return KakuyomuSearchPrefs()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return KakuyomuSearchPrefs()
        val history = mutableListOf<String>()
        val array = obj.optJSONArray("history")
        if (array != null) {
            for (index in 0 until array.length()) {
                val item = array.optString(index).trim()
                if (item.isNotEmpty()) history.add(item)
            }
        }
        return KakuyomuSearchPrefs(
            keyword = obj.optString("keyword"),
            genre = obj.optString("genre"),
            period = obj.optString("period"),
            length = obj.optString("length"),
            order = obj.optString("order"),
            hideRead = obj.optBoolean("hideRead"),
            history = history,
        )
    }

    suspend fun saveSearchPrefs(prefs: KakuyomuSearchPrefs) {
        val history = JSONArray()
        prefs.history.forEach { history.put(it) }
        val obj = JSONObject()
            .put("keyword", prefs.keyword)
            .put("genre", prefs.genre)
            .put("period", prefs.period)
            .put("length", prefs.length)
            .put("order", prefs.order)
            .put("hideRead", prefs.hideRead)
            .put("history", history)
        data.edit { cache -> cache[stringPreferencesKey(SEARCH_KEY)] = obj.toString() }
    }

    /** 书籍化列表的筛选与展示方式：只在本机记，不参与云同步。 */
    suspend fun readPublicationPrefs(): KakuyomuPublicationPrefs {
        val raw = data.data.first()[stringPreferencesKey(PUBLICATION_KEY)]
        if (raw.isNullOrBlank()) return KakuyomuPublicationPrefs()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return KakuyomuPublicationPrefs()
        val history = mutableListOf<String>()
        val array = obj.optJSONArray("history")
        if (array != null) {
            for (index in 0 until array.length()) {
                val item = array.optString(index).trim()
                if (item.isNotEmpty()) history.add(item)
            }
        }
        return KakuyomuPublicationPrefs(
            keyword = obj.optString("keyword"),
            genre = obj.optString("genre"),
            kind = obj.optString("kind"),
            view = obj.optString("view"),
            release = obj.optString("release"),
            month = obj.optString("month"),
            history = history,
        )
    }

    suspend fun savePublicationPrefs(prefs: KakuyomuPublicationPrefs) {
        val history = JSONArray()
        prefs.history.forEach { history.put(it) }
        val obj = JSONObject()
            .put("keyword", prefs.keyword)
            .put("genre", prefs.genre)
            .put("kind", prefs.kind)
            .put("view", prefs.view)
            .put("release", prefs.release)
            .put("month", prefs.month)
            .put("history", history)
        data.edit { cache -> cache[stringPreferencesKey(PUBLICATION_KEY)] = obj.toString() }
    }

    private fun progressKey(workId: String) = stringPreferencesKey(PROGRESS_PREFIX + workId)

    private fun episodePageKey(workId: String) = stringPreferencesKey(EPISODE_PAGE_PREFIX + workId)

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

/**
 * 书籍化列表的筛选与展示方式。
 *
 * 字段都存站点取值或枚举名，认不出来的值在还原时回落到默认项，
 * 站点以后调整分类也不会让页面起不来。
 */
data class KakuyomuPublicationPrefs(
    val keyword: String = "",
    val genre: String = "",
    val kind: String = "",
    val view: String = "",
    val release: String = "",
    val month: String = "",
    val history: List<String> = emptyList(),
)
