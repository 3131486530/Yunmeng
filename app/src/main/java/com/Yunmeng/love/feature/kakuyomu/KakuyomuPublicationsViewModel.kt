package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuLocalStore
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationGenre
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationKind
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationPrefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


/**
 * 书籍化作品列表：按题材与介质分页拉取，关键词、发售段、月份都在已加载的条目里筛。
 *
 * 筛选与展示方式写进本机偏好，关掉页面再回来还是上次那一批。
 */
class KakuyomuPublicationsViewModel(
    private val store: KakuyomuLocalStore,
) : ViewModel() {

    private val _state = MutableStateFlow(KakuyomuPublicationsState())
    val state: StateFlow<KakuyomuPublicationsState> = _state.asStateFlow()

    private var requestJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = runCatching { store.readPublicationPrefs() }.getOrNull()
            if (prefs != null) {
                _state.update {
                    it.copy(
                        genre = KakuyomuPublicationGenre.of(prefs.genre),
                        kind = prefs.kind.trim().takeIf { key -> key.isNotEmpty() }?.let { key ->
                            KakuyomuPublicationKind.of(key)
                        },
                        keyword = prefs.keyword.trim(),
                        history = prefs.history,
                        view = KakuyomuPublicationView.of(prefs.view),
                        release = KakuyomuPublicationRelease.of(prefs.release),
                        month = prefs.month.trim(),
                    )
                }
            }
            loadFirstPage()
        }
    }

    fun setGenre(genre: KakuyomuPublicationGenre) {
        if (_state.value.genre == genre) return
        _state.update { it.copy(genre = genre, month = "") }
        persist()
        loadFirstPage()
    }

    fun setKind(kind: KakuyomuPublicationKind?) {
        if (_state.value.kind == kind) return
        _state.update { it.copy(kind = kind, month = "") }
        persist()
        loadFirstPage()
    }

    fun setView(view: KakuyomuPublicationView) {
        if (_state.value.view == view) return
        _state.update { it.copy(view = view) }
        persist()
    }

    fun setRelease(release: KakuyomuPublicationRelease) {
        if (_state.value.release == release) return
        _state.update { it.copy(release = release) }
        persist()
    }

    fun setMonth(month: String) {
        val next = month.trim()
        if (_state.value.month == next) return
        _state.update { it.copy(month = next) }
        persist()
    }

    /** 关键词只在已加载的条目里筛，不重新请求站点。 */
    fun submitKeyword(raw: String) {
        val keyword = raw.trim()
        val history = if (keyword.isEmpty()) {
            _state.value.history
        } else {
            (listOf(keyword) + _state.value.history.filter { it != keyword }).take(HISTORY_LIMIT)
        }
        _state.update { it.copy(keyword = keyword, history = history) }
        persist()
    }

    fun clearKeyword() {
        if (_state.value.keyword.isEmpty()) return
        _state.update { it.copy(keyword = "") }
        persist()
    }


    fun forgetKeyword(keyword: String) {
        val next = _state.value.history.filter { it != keyword }
        if (next.size == _state.value.history.size) return
        _state.update { it.copy(history = next) }
        persist()
    }

    fun clearHistory() {
        if (_state.value.history.isEmpty()) return
        _state.update { it.copy(history = emptyList()) }
        persist()
    }

    fun retry() {
        loadFirstPage()
    }

    fun loadMore() {
        val current = _state.value
        if (current.loading || current.loadingMore || !current.canLoadMore) return
        viewModelScope.launch {
            _state.update { it.copy(loadingMore = true, moreError = "") }
            runCatching {
                KakuyomuClient.fetchPublications(
                    genre = current.genre,
                    kind = current.kind,
                    page = current.page + 1,
                )
            }.onSuccess { feed ->
                _state.update { state ->
                    if (state.genre != current.genre || state.kind != current.kind) {
                        // 翻页途中换了分类，这一页是旧分类的，丢掉
                        state.copy(loadingMore = false)
                    } else {
                        val merged = merge(state.items, feed.publications)
                        val grew = merged.size > state.items.size
                        state.copy(
                            items = merged,
                            page = feed.page,
                            totalCount = feed.totalCount,
                            // 站点游标翻不动的页（老给同一批）、或已追平分类总数的，就地收尾，
                            // 别让界面一直挂着一个点了没反应的「加载更多」
                            hasNextPage = feed.hasNextPage &&
                                grew &&
                                (feed.totalCount <= 0 || merged.size < feed.totalCount),
                            reachedEnd = !feed.hasNextPage || feed.publications.isEmpty() || !grew,
                            loadingMore = false,
                        )
                    }
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        loadingMore = false,
                        moreError = error.message.orEmpty().ifEmpty { "后面的作品没取到" },
                    )
                }
            }
        }
    }

    fun refresh() {
        if (_state.value.refreshing) return
        val snapshot = _state.value
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true, moreError = "") }
            runCatching {
                KakuyomuClient.fetchPublications(genre = snapshot.genre, kind = snapshot.kind, page = 1)
            }.onSuccess { feed ->
                _state.update { state ->
                    // 筛选条不变时保留原有筛选，刷新只换数据
                    state.copy(
                        items = feed.publications,
                        page = feed.page,
                        totalCount = feed.totalCount,
                        hasNextPage = feed.hasNextPage &&
                            feed.publications.isNotEmpty() &&
                            (feed.totalCount <= 0 || feed.publications.size < feed.totalCount),
                        reachedEnd = !feed.hasNextPage || feed.publications.isEmpty(),
                        refreshing = false,
                        error = "",
                    )
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        refreshing = false,
                        error = error.message.orEmpty().ifEmpty { "取不到书籍化作品" },
                    )
                }
            }
        }
    }

    private fun loadFirstPage() {
        requestJob?.cancel()
        requestJob = viewModelScope.launch {
            val snapshot = _state.value
            _state.update {
                it.copy(
                    loading = true,
                    error = "",
                    moreError = "",
                    items = emptyList(),
                    page = 0,
                    hasNextPage = false,
                    reachedEnd = false,
                    loadingMore = false,
                )
            }
            runCatching {
                KakuyomuClient.fetchPublications(genre = snapshot.genre, kind = snapshot.kind, page = 1)
            }.onSuccess { feed ->
                _state.update {
                    it.copy(
                        items = feed.publications,
                        page = feed.page,
                        totalCount = feed.totalCount,
                        hasNextPage = feed.hasNextPage &&
                            feed.publications.isNotEmpty() &&
                            (feed.totalCount <= 0 || feed.publications.size < feed.totalCount),
                        reachedEnd = !feed.hasNextPage || feed.publications.isEmpty(),
                        loading = false,
                    )
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        loading = false,
                        error = error.message.orEmpty().ifEmpty { "取不到书籍化作品" },
                    )
                }
            }
        }
    }

    /** 翻页偶尔会把上一页末尾再给一次，按 slug 去重免得同一本书出现两回。 */
    private fun merge(
        current: List<KakuyomuPublication>,
        next: List<KakuyomuPublication>,
    ): List<KakuyomuPublication> {
        if (next.isEmpty()) return current
        val seen = current.mapTo(mutableSetOf()) { it.slug }
        val added = next.filter { seen.add(it.slug) }
        return current + added
    }

    private fun persist() {
        val snapshot = _state.value
        viewModelScope.launch {
            // 偏好没落盘只影响下次进来恢复不到上次的筛选，吞掉即可，不必让协程带着 Result 空转
            try {
                store.savePublicationPrefs(
                    KakuyomuPublicationPrefs(
                        keyword = snapshot.keyword,
                        genre = snapshot.genre.value,
                        kind = snapshot.kind?.value.orEmpty(),
                        view = snapshot.view.key,
                        release = snapshot.release.key,
                        month = snapshot.month,
                        history = snapshot.history,
                    ),
                )
            } catch (_: Exception) {
                // 忽略：本地偏好写失败不影响当前浏览
            }
        }
    }

    companion object {
        private const val HISTORY_LIMIT = 8
    }
}

class KakuyomuPublicationsViewModelFactory(
    private val store: KakuyomuLocalStore,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(KakuyomuPublicationsViewModel::class.java)) {
            "未知的 ViewModel：${modelClass.name}"
        }
        return KakuyomuPublicationsViewModel(store = store) as T
    }
}

fun kakuyomuPublicationsViewModelFactory(store: KakuyomuLocalStore): ViewModelProvider.Factory =
    KakuyomuPublicationsViewModelFactory(store = store)
