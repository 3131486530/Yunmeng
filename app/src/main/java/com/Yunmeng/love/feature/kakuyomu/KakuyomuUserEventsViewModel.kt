package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEvent
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEventDetail
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEventWork
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 两栏切换：開催中与終了。站点也是分两段给的，切栏不发请求，只是换一份已加载的数据。 */
enum class KakuyomuUserEventTab { Opened, Closed }

/**
 * 自主企划列表的状态。
 *
 * 開催中与終了分开取数：開催中那条 `/user_events` 一次给全，
 * 終了那边要按页翻（站点每页 150 条，总共三万多个），翻页失败也只落在页脚。
 */
data class KakuyomuUserEventsState(
    val keyword: String = "",
    val tab: KakuyomuUserEventTab = KakuyomuUserEventTab.Opened,
    val opened: List<KakuyomuUserEvent> = emptyList(),
    val openedLoading: Boolean = false,
    val openedError: String = "",
    val closed: List<KakuyomuUserEvent> = emptyList(),
    val closedTotal: Int = 0,
    val closedPage: Int = 0,
    val closedHasNext: Boolean = false,
    val closedLoading: Boolean = false,
    val closedLoadingMore: Boolean = false,
    val closedError: String = "",
    val closedMoreError: String = "",
) {
    val keywordActive: Boolean get() = keyword.isNotBlank()

    /** 搜索只在本机已加载的数据里筛，站点没给企划搜索参数。 */
    val visibleOpened: List<KakuyomuUserEvent>
        get() = opened.filter { matches(it) }

    val visibleClosed: List<KakuyomuUserEvent>
        get() = closed.filter { matches(it) }

    /** 当前那一栏命中的条数，用于栏头写「命中 / 已加载」。 */
    val matched: Int
        get() = if (tab == KakuyomuUserEventTab.Opened) visibleOpened.size else visibleClosed.size

    val loaded: Int
        get() = if (tab == KakuyomuUserEventTab.Opened) opened.size else closed.size

    val loading: Boolean
        get() = if (tab == KakuyomuUserEventTab.Opened) openedLoading else closedLoading

    val error: String
        get() = if (tab == KakuyomuUserEventTab.Opened) openedError else closedError

    val currentEmpty: Boolean
        get() = !loading && error.isEmpty() && matched == 0

    /** 終了那一栏能翻页时才显示页脚按钮。 */
    val canLoadMore: Boolean
        get() = tab == KakuyomuUserEventTab.Closed && closedHasNext && !closedLoading && !closedLoadingMore

    fun matches(item: KakuyomuUserEvent): Boolean {
        val key = keyword.trim()
        if (key.isEmpty()) return true
        val lower = key.lowercase()
        return listOf(item.title, item.briefDescription, item.id).any { it.lowercase().contains(lower) }
    }
}

class KakuyomuUserEventsViewModel : ViewModel() {

    private val _state = MutableStateFlow(KakuyomuUserEventsState())
    val state: StateFlow<KakuyomuUserEventsState> = _state.asStateFlow()

    private var openedJob: Job? = null
    private var closedJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        loadOpened()
        loadClosed()
    }

    fun retryCurrent() {
        if (_state.value.tab == KakuyomuUserEventTab.Opened) loadOpened() else loadClosed()
    }

    fun setTab(tab: KakuyomuUserEventTab) {
        _state.update { it.copy(tab = tab) }
    }

    fun setKeyword(raw: String) {
        _state.update { it.copy(keyword = raw) }
    }

    fun clearKeyword() {
        _state.update { it.copy(keyword = "") }
    }

    fun loadMoreClosed() {
        val snapshot = _state.value
        if (snapshot.closedLoading || snapshot.closedLoadingMore || !snapshot.closedHasNext) return
        val nextPage = snapshot.closedPage + 1
        _state.update { it.copy(closedLoadingMore = true, closedMoreError = "") }
        closedJob = viewModelScope.launch {
            runCatching { KakuyomuClient.fetchClosedUserEvents(page = nextPage) }
                .onSuccess { feed ->
                    _state.update { current ->
                        current.copy(
                            closed = merge(current.closed, feed.items),
                            closedTotal = if (feed.total > 0) feed.total else current.closedTotal,
                            closedPage = feed.page,
                            closedHasNext = feed.hasMore,
                            closedLoadingMore = false,
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            closedLoadingMore = false,
                            closedMoreError = error.message.orEmpty().ifEmpty { "后面的企划没取到" },
                        )
                    }
                }
        }
    }

    private fun loadOpened() {
        openedJob?.cancel()
        _state.update { it.copy(openedLoading = true, openedError = "") }
        openedJob = viewModelScope.launch {
            runCatching { KakuyomuClient.fetchUserEvents() }
                .onSuccess { feed ->
                    _state.update {
                        it.copy(
                            opened = feed.opened,
                            openedLoading = false,
                            closed = if (it.closed.isEmpty()) feed.ended else it.closed,
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            openedLoading = false,
                            openedError = error.message.orEmpty().ifEmpty { "取不到開催中的企划" },
                        )
                    }
                }
        }
    }

    private fun loadClosed() {
        closedJob?.cancel()
        _state.update {
            it.copy(
                closedLoading = true,
                closedError = "",
                closedMoreError = "",
                closedPage = 0,
                closedHasNext = false,
                closedLoadingMore = false,
            )
        }
        closedJob = viewModelScope.launch {
            runCatching { KakuyomuClient.fetchClosedUserEvents(page = 1) }
                .onSuccess { feed ->
                    _state.update {
                        it.copy(
                            closed = feed.items,
                            closedTotal = feed.total,
                            closedPage = feed.page,
                            closedHasNext = feed.hasMore,
                            closedLoading = false,
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            closedLoading = false,
                            closedError = error.message.orEmpty().ifEmpty { "取不到已结束的企划" },
                        )
                    }
                }
        }
    }

    /** 翻页按 ID 去重：站点偶尔把上一页末尾再带一次。 */
    private fun merge(
        current: List<KakuyomuUserEvent>,
        next: List<KakuyomuUserEvent>,
    ): List<KakuyomuUserEvent> {
        if (next.isEmpty()) return current
        val seen = current.mapTo(mutableSetOf()) { it.id }
        return current + next.filter { seen.add(it.id) }
    }
}

/** 详情状态：标题先用手上那份，正文与参加作品等站点回来再换。 */
data class KakuyomuUserEventDetailState(
    val id: String = "",
    val initialTitle: String = "",
    val loading: Boolean = false,
    val error: String = "",
    val detail: KakuyomuUserEventDetail? = null,
) {
    val title: String get() = detail?.title?.takeIf { it.isNotEmpty() } ?: initialTitle

    val event: KakuyomuUserEvent? get() = detail?.event

    val works: List<KakuyomuUserEventWork>
        get() = detail?.works.orEmpty()

    val isEmpty: Boolean get() = !loading && error.isEmpty() && (detail == null || detail.isEmpty)
}

class KakuyomuUserEventDetailViewModel(
    private val id: String,
    private val initialTitle: String,
) : ViewModel() {

    private val _state = MutableStateFlow(
        KakuyomuUserEventDetailState(id = id, initialTitle = initialTitle, loading = true),
    )
    val state: StateFlow<KakuyomuUserEventDetailState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    fun retry() {
        load()
    }

    private fun load() {
        job?.cancel()
        _state.update { it.copy(loading = true, error = "") }
        job = viewModelScope.launch {
            runCatching { KakuyomuClient.fetchUserEventDetail(id) }
                .onSuccess { detail ->
                    _state.update { it.copy(detail = detail, loading = false) }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            loading = false,
                            error = error.message.orEmpty().ifEmpty { "取不到这个企划" },
                        )
                    }
                }
        }
    }
}

class KakuyomuUserEventDetailViewModelFactory(
    private val id: String,
    private val initialTitle: String,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(KakuyomuUserEventDetailViewModel::class.java)) {
            "未知的 ViewModel：${modelClass.name}"
        }
        return KakuyomuUserEventDetailViewModel(id = id, initialTitle = initialTitle) as T
    }
}