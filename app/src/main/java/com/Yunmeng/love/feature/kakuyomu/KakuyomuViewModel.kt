package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuFavorite
import com.Yunmeng.love.core.kakuyomu.KakuyomuFeedPage
import com.Yunmeng.love.core.kakuyomu.KakuyomuLocalStore
import com.Yunmeng.love.core.kakuyomu.KakuyomuRankingGenre
import com.Yunmeng.love.core.kakuyomu.KakuyomuRankingLength
import com.Yunmeng.love.core.kakuyomu.KakuyomuRankingPeriod
import com.Yunmeng.love.core.kakuyomu.KakuyomuSearchOrder
import com.Yunmeng.love.core.kakuyomu.KakuyomuSearchPrefs
import com.Yunmeng.love.core.kakuyomu.KakuyomuWork
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 轻小说首页状态。
 *
 * 关键词为空时看榜单，有关键词时看搜索结果，两者共用一套筛选条与分页；
 * 「只看未读」是纯本地开关，按本地有阅读进度的作品 ID 过滤。
 */
data class KakuyomuUiState(
    val restoring: Boolean = true,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val works: List<KakuyomuWork> = emptyList(),
    val page: Int = 1,
    val hasNextPage: Boolean = true,
    val error: String? = null,
    val keyword: String = "",
    val genre: KakuyomuRankingGenre = KakuyomuRankingGenre.All,
    val period: KakuyomuRankingPeriod = KakuyomuRankingPeriod.Weekly,
    val length: KakuyomuRankingLength = KakuyomuRankingLength.Long,
    val order: KakuyomuSearchOrder = KakuyomuSearchOrder.Relevance,
    val hideRead: Boolean = false,
    val history: List<String> = emptyList(),
    val readWorkIds: Set<String> = emptySet(),
    val favorites: List<KakuyomuFavorite> = emptyList(),
) {

    /** 有关键词即搜索模式：此时显示排序项，标题不再写「周榜」。 */
    val searching: Boolean get() = keyword.isNotBlank()

    /** 过滤后真正展示的作品。 */
    val visible: List<KakuyomuWork>
        get() = if (hideRead) works.filter { it.id !in readWorkIds } else works

    /** 这一批全被「只看未读」滤掉了：空态文案与「没有作品」分开说。 */
    val filteredAll: Boolean get() = works.isNotEmpty() && visible.isEmpty()

    val initialLoading: Boolean get() = (restoring || loading) && works.isEmpty()

    val failed: Boolean get() = error != null && works.isEmpty()
}

/**
 * 轻小说首页视图模型。
 *
 * 进页面先恢复上次的关键词与筛选条件，再拉第一页；
 * 榜单满 100 条、搜索满 20 条就认为还有下一页，滚到底自动续页。
 */
class KakuyomuViewModel(private val store: KakuyomuLocalStore) : ViewModel() {

    private val _state = MutableStateFlow(KakuyomuUiState())
    val state: StateFlow<KakuyomuUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        viewModelScope.launch { restore() }
    }

    private suspend fun restore() {
        val prefs = runCatching { store.readSearchPrefs() }.getOrDefault(KakuyomuSearchPrefs())
        val readIds = runCatching { store.readWorkIds() }.getOrDefault(emptySet())
        val favorites = runCatching { store.favoritesFlow().first() }.getOrDefault(emptyList())
        _state.update { current ->
            current.copy(
                restoring = false,
                keyword = prefs.keyword.trim(),
                genre = KakuyomuRankingGenre.entries.firstOrNull { it.value == prefs.genre }
                    ?: KakuyomuRankingGenre.All,
                period = KakuyomuRankingPeriod.entries.firstOrNull { it.value == prefs.period }
                    ?: KakuyomuRankingPeriod.Weekly,
                length = KakuyomuRankingLength.entries.firstOrNull { it.value == prefs.length }
                    ?: KakuyomuRankingLength.Long,
                order = KakuyomuSearchOrder.entries.firstOrNull { it.value == prefs.order }
                    ?: KakuyomuSearchOrder.Relevance,
                hideRead = prefs.hideRead,
                history = prefs.history,
                readWorkIds = readIds,
                favorites = favorites,
            )
        }
        refresh()
    }

    /** 回到页面时重新读一次已读集合：从详情页回来徽标要跟上。 */
    fun refreshReadIds() {
        viewModelScope.launch {
            val readIds = runCatching { store.readWorkIds() }.getOrNull() ?: return@launch
            val favorites = runCatching { store.favoritesFlow().first() }.getOrDefault(_state.value.favorites)
            _state.update { it.copy(readWorkIds = readIds, favorites = favorites) }
        }
    }

    fun refresh() {
        loadJob?.cancel()
        val snapshot = _state.value
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, loadingMore = false, error = null) }
            val result = runCatching { fetch(snapshot, page = 1) }
            result.onSuccess { feed ->
                val readIds = runCatching { store.readWorkIds() }.getOrDefault(snapshot.readWorkIds)
                _state.update { current ->
                    current.copy(
                        loading = false,
                        works = feed.works,
                        page = feed.page,
                        hasNextPage = feed.hasNextPage,
                        error = null,
                        readWorkIds = readIds,
                    )
                }
                autoFill(depth = 0)
            }.onFailure { error ->
                _state.update {
                    it.copy(loading = false, error = error.message ?: "网络请求失败")
                }
            }
        }
    }

    fun loadMore() {
        loadMoreInternal(depth = 0)
    }

    fun submitSearch(keyword: String) {
        val trimmed = keyword.trim()
        val history = if (trimmed.isEmpty()) {
            _state.value.history
        } else {
            remember(trimmed, _state.value.history)
        }
        _state.update { it.copy(keyword = trimmed, history = history) }
        persist()
        refresh()
    }

    fun clearSearch() = submitSearch("")

    fun setGenre(genre: KakuyomuRankingGenre) = applyFilter { it.copy(genre = genre) }

    fun setPeriod(period: KakuyomuRankingPeriod) = applyFilter { it.copy(period = period) }

    fun setLength(length: KakuyomuRankingLength) = applyFilter { it.copy(length = length) }

    fun setOrder(order: KakuyomuSearchOrder) = applyFilter { it.copy(order = order) }

    fun toggleHideRead() = applyFilter { it.copy(hideRead = !it.hideRead) }

    fun forgetKeyword(keyword: String) {
        _state.update { current ->
            current.copy(history = current.history.filter { it != keyword })
        }
        persist()
    }

    fun clearHistory() {
        _state.update { it.copy(history = emptyList()) }
        persist()
    }

    private fun applyFilter(transform: (KakuyomuUiState) -> KakuyomuUiState) {
        _state.update(transform)
        persist()
        refresh()
    }

    private fun loadMoreInternal(depth: Int) {
        val snapshot = _state.value
        if (snapshot.loading || snapshot.loadingMore || !snapshot.hasNextPage) return
        viewModelScope.launch {
            _state.update { it.copy(loadingMore = true) }
            val nextPage = snapshot.page + 1
            val result = runCatching { fetch(snapshot, page = nextPage) }
            result.onSuccess { feed ->
                _state.update { current ->
                    val known = current.works.mapTo(mutableSetOf()) { it.id }
                    val merged = current.works + feed.works.filter { known.add(it.id) }
                    current.copy(
                        loadingMore = false,
                        works = merged,
                        page = feed.page,
                        hasNextPage = feed.hasNextPage,
                        error = null,
                    )
                }
                autoFill(depth + 1)
            }.onFailure { error ->
                _state.update {
                    it.copy(loadingMore = false, error = error.message ?: "网络请求失败")
                }
            }
        }
    }

    /**
     * 「只看未读」把整页滤掉时列表不可滚动，触不到续页，这里主动再拉一页，
     * 直到拉到没读过的作品或站点没有下一页为止；深度上限防止一路翻到底。
     */
    private fun autoFill(depth: Int) {
        val snapshot = _state.value
        if (depth >= MAX_AUTO_FILL) return
        if (!snapshot.hideRead || !snapshot.filteredAll || !snapshot.hasNextPage) return
        loadMoreInternal(depth)
    }

    private suspend fun fetch(snapshot: KakuyomuUiState, page: Int): KakuyomuFeedPage =
        KakuyomuClient.fetchFeed(
            keyword = snapshot.keyword,
            page = page,
            genre = snapshot.genre,
            period = snapshot.period,
            length = snapshot.length,
            order = snapshot.order,
        )

    private fun persist() {
        val snapshot = _state.value
        val prefs = KakuyomuSearchPrefs(
            keyword = snapshot.keyword,
            genre = snapshot.genre.value,
            period = snapshot.period.value,
            length = snapshot.length.value,
            order = snapshot.order.value,
            hideRead = snapshot.hideRead,
            history = snapshot.history,
        )
        viewModelScope.launch {
            try {
                store.saveSearchPrefs(prefs)
            } catch (_: Exception) {
                // 偏好写入失败不影响当前浏览
            }
        }
    }

    private fun remember(keyword: String, history: List<String>): List<String> =
        (listOf(keyword) + history.filter { it != keyword }).take(HISTORY_LIMIT)

    private companion object {
        const val HISTORY_LIMIT = 8
        const val MAX_AUTO_FILL = 3
    }
}

class KakuyomuViewModelFactory(
    private val store: KakuyomuLocalStore,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        KakuyomuViewModel(store = store) as T
}

fun kakuyomuViewModelFactory(store: KakuyomuLocalStore): ViewModelProvider.Factory =
    KakuyomuViewModelFactory(store = store)