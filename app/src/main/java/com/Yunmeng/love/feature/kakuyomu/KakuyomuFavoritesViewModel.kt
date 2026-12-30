package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuFavorite
import com.Yunmeng.love.core.kakuyomu.KakuyomuLocalStore
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
