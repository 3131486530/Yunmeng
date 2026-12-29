package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuFavorite
import com.Yunmeng.love.core.kakuyomu.KakuyomuLocalStore
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 收藏排列方式，与旧版一致：最近收藏 / 最近更新 / 按标题 / 最近阅读。 */
enum class KakuyomuFavoritesSort(val key: String) {
    SavedDesc("savedDesc"),
    UpdatedDesc("updatedDesc"),
    TitleAsc("titleAsc"),
    ReadDesc("readDesc"),
    ;

    companion object {
        fun fromKey(raw: String?): KakuyomuFavoritesSort =
            entries.firstOrNull { it.key == raw } ?: SavedDesc
    }
}

/** 收藏页的一行：收藏快照 + 本地进度 + 站点是否有更新。 */
data class KakuyomuFavoriteEntry(
    val favorite: KakuyomuFavorite,
    val progress: KakuyomuProgress?,
    val updatedAtMillis: Long?,
    val hasUpdate: Boolean,
)

data class KakuyomuFavoritesUiState(
    val loaded: Boolean = false,
    val refreshing: Boolean = false,
    val sort: KakuyomuFavoritesSort = KakuyomuFavoritesSort.SavedDesc,
    val onlyUpdated: Boolean = false,
    val query: String = "",
    val entries: List<KakuyomuFavoriteEntry> = emptyList(),
    val visible: List<KakuyomuFavoriteEntry> = emptyList(),
    val updateCount: Int = 0,
) {
    val total: Int get() = entries.size

    /** 收藏条数够多才值得占一行放搜索框。 */
    val showSearch: Boolean get() = total >= SEARCH_VISIBLE_THRESHOLD

    /** 搜索框收起时旧关键词不能继续生效，否则列表会莫名其妙变空。 */
    val effectiveQuery: String get() = if (showSearch) query else ""

    companion object {
        const val SEARCH_VISIBLE_THRESHOLD = 4
    }
}

/** 收藏页的一次性动作结果，交给界面弹提示条。 */
sealed interface KakuyomuFavoritesEvent {
    data class Removed(val title: String) : KakuyomuFavoritesEvent

    data class Cleared(val count: Int) : KakuyomuFavoritesEvent

    data object NoReadingHistory : KakuyomuFavoritesEvent
}

class KakuyomuFavoritesViewModel(private val store: KakuyomuLocalStore) : ViewModel() {

    private val _state = MutableStateFlow(KakuyomuFavoritesUiState())
    val state: StateFlow<KakuyomuFavoritesUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<KakuyomuFavoritesEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<KakuyomuFavoritesEvent> = _events.asSharedFlow()

    private var items: List<KakuyomuFavorite> = emptyList()

    /** workId -> 进度，null 表示读过盘但没有记录，避免同一部作品反复读盘。 */
    private val progressCache = mutableMapOf<String, KakuyomuProgress?>()

    /** 撤销取消收藏用的快照，只在最近一次移除后有效。 */
    private var removed: KakuyomuFavorite? = null

    init {
        viewModelScope.launch {
            store.sortModeFlow().collect { raw ->
                val sort = KakuyomuFavoritesSort.fromKey(raw)
                _state.update { it.copy(sort = sort) }
                rebuild()
            }
        }
        viewModelScope.launch {
            store.favoritesFlow().collect { latest ->
                items = latest
                loadMissingProgress(latest)
                rebuild()
            }
        }
    }

    fun setSort(sort: KakuyomuFavoritesSort) {
        if (sort == _state.value.sort) return
        // 没有进度可排时不硬切到「最近阅读」，只提示，避免排序名不副实
        if (sort == KakuyomuFavoritesSort.ReadDesc && progressCache.values.all { it == null }) {
            _events.tryEmit(KakuyomuFavoritesEvent.NoReadingHistory)
            return
        }
        _state.update { it.copy(sort = sort) }
        rebuild()
        viewModelScope.launch { store.saveSortMode(sort.key) }
    }

    fun setQuery(value: String) {
        val query = value.trim()
        if (query == _state.value.query) return
        _state.update { it.copy(query = query) }
        rebuild()
    }

    fun toggleOnlyUpdated() {
        // 收藏清空后筛选跟着关掉，否则下次再收藏会被挡住
        val next = !_state.value.onlyUpdated
        _state.update { it.copy(onlyUpdated = next) }
        rebuild()
    }

    fun setOnlyUpdated(value: Boolean) {
        if (_state.value.onlyUpdated == value) return
        _state.update { it.copy(onlyUpdated = value) }
        rebuild()
    }

    /** 取消收藏，成功后可撤销。 */
    fun remove(favorite: KakuyomuFavorite) {
        viewModelScope.launch {
            if (!store.removeFavorite(favorite.workId)) return@launch
            removed = favorite
            _events.emit(KakuyomuFavoritesEvent.Removed(displayTitleOf(favorite)))
        }
    }

    fun undoRemoval() {
        val favorite = removed ?: return
        viewModelScope.launch {
            store.restoreFavorite(favorite)
            removed = null
        }
    }

    /** 清空收藏，返回清掉几部；0 表示本来就没有。 */
    fun clearAll(onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val count = store.clearFavorites()
            if (count > 0) {
                removed = null
                _events.emit(KakuyomuFavoritesEvent.Cleared(count))
            }
            onDone(count)
        }
    }

    /** 刷新一遍本地进度（下拉刷新与从作品页返回时用）。 */
    fun refresh() {
        if (_state.value.refreshing) return
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            progressCache.clear()
            loadMissingProgress(items)
            rebuild()
            _state.update { it.copy(refreshing = false) }
        }
    }

    /**
     * 从作品页返回时的静默刷新：只重读进度并重排列表，不显示下拉刷新指示。
     *
     * 进度是别的页面刚写下的，本页在 init 里只读过一次；Navigation 3 下返回不会重建 ViewModel，
     * 不重读就会一直显示旧的读到第几话。
     */
    fun refreshQuiet() {
        viewModelScope.launch {
            progressCache.clear()
            loadMissingProgress(items)
            rebuild()
        }
    }

    private suspend fun loadMissingProgress(latest: List<KakuyomuFavorite>) {
        val keep = latest.map { it.workId }.toSet()
        progressCache.keys.retainAll(keep)
        latest.forEach { favorite ->
            if (progressCache.containsKey(favorite.workId)) return@forEach
            progressCache[favorite.workId] = store.readProgress(favorite.workId)
        }
    }

    private fun rebuild() {
        val current = _state.value
        val entries = items.map { favorite ->
            val progress = progressCache[favorite.workId]
            val updatedMillis = parseKakuyomuTimestamp(favorite.updatedAt)
            val baseline = progress?.readAt ?: favorite.savedAt
            KakuyomuFavoriteEntry(
                favorite = favorite,
                progress = progress,
                updatedAtMillis = updatedMillis,
                hasUpdate = updatedMillis != null && updatedMillis > baseline,
            )
        }
        val sorted = sortEntries(entries, current.sort)
        val query = current.effectiveQuery.lowercase()
        val visible = sorted.filter { entry ->
            val matchesQuery = query.isEmpty() || matches(entry, query)
            val matchesFilter = !current.onlyUpdated || entry.hasUpdate
            matchesQuery && matchesFilter
        }
        _state.update {
            it.copy(
                loaded = true,
                entries = sorted,
                visible = visible,
                updateCount = sorted.count { entry -> entry.hasUpdate },
                onlyUpdated = if (sorted.isEmpty()) false else it.onlyUpdated,
            )
        }
    }

    private fun matches(entry: KakuyomuFavoriteEntry, query: String): Boolean {
        val favorite = entry.favorite
        return favorite.title.lowercase().contains(query) ||
            favorite.authorName.lowercase().contains(query) ||
            favorite.workId.contains(query)
    }

    private fun sortEntries(
        entries: List<KakuyomuFavoriteEntry>,
        sort: KakuyomuFavoritesSort,
    ): List<KakuyomuFavoriteEntry> = when (sort) {
        KakuyomuFavoritesSort.SavedDesc ->
            entries.sortedByDescending { it.favorite.savedAt }

        KakuyomuFavoritesSort.UpdatedDesc ->
            entries.sortedWith(
                compareBy<KakuyomuFavoriteEntry> { it.updatedAtMillis == null }
                    .thenByDescending { it.updatedAtMillis ?: 0L }
                    .thenByDescending { it.favorite.savedAt },
            )

        KakuyomuFavoritesSort.TitleAsc ->
            entries.sortedWith(
                compareBy<KakuyomuFavoriteEntry> { it.favorite.title.lowercase() }
                    .thenByDescending { it.favorite.savedAt },
            )

        KakuyomuFavoritesSort.ReadDesc ->
            entries.sortedWith(
                compareBy<KakuyomuFavoriteEntry> { it.progress == null }
                    .thenByDescending { it.progress?.readAt ?: 0L }
                    .thenByDescending { it.favorite.savedAt },
            )
    }
}

/** 列表与提示条上显示的标题，暂时就是站点原文标题（译文链路未接入）。 */
fun displayTitleOf(favorite: KakuyomuFavorite): String =
    favorite.title.trim().ifEmpty { favorite.workId }

/** 站点时间字符串转毫秒，认不出来返回 null（不影响其它字段展示）。 */
fun parseKakuyomuTimestamp(raw: String?): Long? {
    if (raw.isNullOrBlank()) return null
    val text = raw.trim()
    return runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }
        .recoverCatching { Instant.parse(text).toEpochMilli() }
        .recoverCatching {
            LocalDateTime.parse(text).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        .recoverCatching {
            LocalDate.parse(text.substringBefore('T')).atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli()
        }
        .getOrNull()
}

class KakuyomuFavoritesViewModelFactory(
    private val store: KakuyomuLocalStore,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        KakuyomuFavoritesViewModel(store = store) as T
}

fun kakuyomuFavoritesViewModelFactory(store: KakuyomuLocalStore): ViewModelProvider.Factory =
    KakuyomuFavoritesViewModelFactory(store = store)