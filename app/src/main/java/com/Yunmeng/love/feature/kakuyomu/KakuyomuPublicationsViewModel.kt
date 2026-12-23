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
import com.Yunmeng.love.core.kakuyomu.kakuyomuDaysUntilRelease
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 展示方式：封面墙一屏看得见几部，紧凑列表能读完整书名与简介。 */
enum class KakuyomuPublicationView(val key: String) {
    Wall("wall"),
    Compact("compact"),
    ;

    companion object {
        fun of(key: String?): KakuyomuPublicationView =
            entries.firstOrNull { it.key == key?.trim()?.lowercase() } ?: Wall
    }
}

/** 发售状态筛选：预约中的书还没到手，和已发售的分开看。 */
enum class KakuyomuPublicationRelease(val key: String) {
    All("all"),
    Released("released"),
    Upcoming("upcoming"),
    ;

    companion object {
        fun of(key: String?): KakuyomuPublicationRelease =
            entries.firstOrNull { it.key == key?.trim()?.lowercase() } ?: All
    }
}

/**
 * 书籍化列表的状态。
 *
 * [items] 是站点按页给的原始顺序，界面上看到的顺序由 [visible] 重排：
 * 站点把预约书一股脑堆在开头、日期还从远到近，越早要出的反而翻得越靠下。
 */
data class KakuyomuPublicationsState(
    val genre: KakuyomuPublicationGenre = KakuyomuPublicationGenre.All,
    val kind: KakuyomuPublicationKind? = null,
    val keyword: String = "",
    val history: List<String> = emptyList(),
    val view: KakuyomuPublicationView = KakuyomuPublicationView.Wall,
    val release: KakuyomuPublicationRelease = KakuyomuPublicationRelease.All,
    val month: String = "",
    val items: List<KakuyomuPublication> = emptyList(),
    val totalCount: Int = 0,
    val page: Int = 0,
    val hasNextPage: Boolean = false,
    /** 已经确认到底：站点说没有下一页，或者翻了一页却没拿到任何新书。 */
    val reachedEnd: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val refreshing: Boolean = false,
    val error: String = "",
    val moreError: String = "",
) {
    /**
     * 还能不能继续翻。
     *
     * 站点给的 hasNextPage 不能单独作数：分类件数已经追平时它仍可能是 true，
     * 界面就会留一个点了没反应的「加载更多」，纯属误导。这里以已加载条数是否还小于
     * 分类总数为准，总数未知（0）时才退回站点口径。
     */
    val canLoadMore: Boolean
        get() = hasNextPage && !reachedEnd && items.isNotEmpty() && (totalCount <= 0 || items.size < totalCount)

    /**
     * 底部还要不要留一个「加载更多」按钮。
     *
     * 筛的是已经加载下来的这一批，翻页能不能带来新的筛选结果事先没法知道；
     * 上一版的按钮只看 [canLoadMore]，筛出条目已经显示完了、下面一片空白时按钮还杵在那，
     * 点了往往也不多出一行。所以筛态下干脆不给按钮，直接说清筛出几件，续页交给滚动自动触发。
     */
    val showLoadMoreButton: Boolean
        get() = canLoadMore && !filtered

    /** 有筛选条件时计数行要说清楚是「筛出几件」，不是分类总数。 */
    val filtered: Boolean
        get() = keyword.isNotBlank() || release != KakuyomuPublicationRelease.All || month.isNotEmpty()

    /** 筛完再重排的可见条目。 */
    val visible: List<KakuyomuPublication>
        get() {
            val kept = items.filter { matches(it) }
            if (kept.size < 2) return kept
            return kept.sortedWith(RELEASE_ORDER)
        }

    /** 月份只在已加载的条目里挑：站点没有按月查询，翻得越多可选月份越多。 */
    val months: List<String>
        get() = items.map { monthKeyOf(it) }.filter { it.isNotEmpty() }.distinct()

    fun matches(item: KakuyomuPublication): Boolean {
        when (release) {
            KakuyomuPublicationRelease.All -> Unit
            KakuyomuPublicationRelease.Released -> if (item.isUpcoming) return false
            KakuyomuPublicationRelease.Upcoming -> if (!item.isUpcoming) return false
        }
        if (month.isNotEmpty() && monthKeyOf(item) != month) return false
        val key = keyword.trim()
        if (key.isEmpty()) return true
        val lower = key.lowercase()
        val fields = listOf(item.title, item.authorsText, item.catchphrase, item.slug)
        if (fields.any { it.lowercase().contains(lower) }) return true
        // 书号带不带连字符是同一个号，两边都去掉非数字字符再比一次
        val digits = digitsOf(key)
        return digits.length >= 8 && digitsOf(item.slug).contains(digits)
    }

    /** 只看预约时把最近一本的倒计时说出来：预约段已按由近及远排，第一条就是最快的。 */
    val soonestUpcomingDays: Int?
        get() {
            if (release != KakuyomuPublicationRelease.Upcoming) return null
            val first = visible.firstOrNull { it.isUpcoming } ?: return null
            return kakuyomuDaysUntilRelease(first.releasedDate)
        }

    companion object {
        const val MONTH_UNKNOWN = "unknown"

        fun monthKeyOf(item: KakuyomuPublication): String {
            val date = item.releasedDate ?: return MONTH_UNKNOWN
            return "${date.year}-${date.monthValue}"
        }

        private fun digitsOf(value: String): String =
            value.filter { it.isDigit() || it == 'X' || it == 'x' }.lowercase()

        /** 预约中的整段在前（发售日由近及远），已发售段按发售日倒序，无发售日的沉到各自段末。 */
        private val RELEASE_ORDER = Comparator<KakuyomuPublication> { left, right ->
            val leftUpcoming = left.isUpcoming
            val rightUpcoming = right.isUpcoming
            if (leftUpcoming != rightUpcoming) {
                return@Comparator if (leftUpcoming) -1 else 1
            }
            val leftDate = left.releasedDate
            val rightDate = right.releasedDate
            if (leftDate == null || rightDate == null) {
                return@Comparator when {
                    leftDate != null -> -1
                    rightDate != null -> 1
                    else -> 0
                }
            }
            if (leftUpcoming) leftDate.compareTo(rightDate) else rightDate.compareTo(leftDate)
        }
    }
}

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