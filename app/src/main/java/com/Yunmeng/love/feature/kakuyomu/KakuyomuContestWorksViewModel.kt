package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestCategory
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestDetail
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestOrder
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestWork
import com.Yunmeng.love.core.kakuyomu.kakuyomuContestCountText
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 新着順按更新日分段：一天几百件涌进来，不分段看不出哪些是刚公开的。 */
data class KakuyomuContestWorkGroup(
    val label: String,
    val works: List<KakuyomuContestWork>,
)

/**
 * 参赛作品榜的状态。
 *
 * [works] 按站点给的顺序留着，名次跨页连续，翻页时不能重排也不能重编号；
 * 关键词只在本机已加载的条目里筛，站点没有给赛事榜的关键词参数。
 */
data class KakuyomuContestWorksState(
    val slug: String = "",
    val initialTitle: String = "",
    val order: KakuyomuContestOrder = KakuyomuContestOrder.Weekly,
    val category: Int = 0,
    val keyword: String = "",
    val works: List<KakuyomuContestWork> = emptyList(),
    val workCount: Int = 0,
    val categories: List<KakuyomuContestCategory> = emptyList(),
    val page: Int = 0,
    val hasNextPage: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String = "",
    val moreError: String = "",
) {
    val title: String get() = initialTitle

    val keywordActive: Boolean get() = keyword.isNotBlank()

    val visible: List<KakuyomuContestWork>
        get() {
            val key = keyword.trim()
            if (key.isEmpty()) return works
            val lower = key.lowercase()
            return works.filter { work ->
                listOf(work.title, work.catchphrase, work.authorName).any { it.lowercase().contains(lower) }
            }
        }

    /** 只有周间排名才有名次，其余榜单一律不分段。 */
    val ranked: Boolean get() = order == KakuyomuContestOrder.Weekly

    /** 新着順按更新日切段，段头写「今天」「昨天」或日期。 */
    val groups: List<KakuyomuContestWorkGroup>
        get() {
            val items = visible
            if (items.isEmpty() || ranked) return emptyList()
            val groups = mutableListOf<KakuyomuContestWorkGroup>()
            var label = ""
            var bucket = mutableListOf<KakuyomuContestWork>()
            items.forEach { work ->
                val section = work.updateSectionLabel
                if (section != label && bucket.isNotEmpty()) {
                    groups.add(KakuyomuContestWorkGroup(label, bucket))
                    bucket = mutableListOf()
                }
                label = section
                bucket.add(work)
            }
            if (bucket.isNotEmpty()) groups.add(KakuyomuContestWorkGroup(label, bucket))
            return groups
        }

    /** 已加载的名次区间：翻页到第几页都靠这两个数字说清楚，和站点名次口径一致。 */
    val firstRank: Int get() = works.firstOrNull { it.hasRank }?.rank ?: 0

    val lastRank: Int get() = works.lastOrNull { it.hasRank }?.rank ?: 0

    val workCountText: String get() = kakuyomuContestCountText(workCount)

    /** 部门名去掉末尾「部門」再比：站点筛选下拉里带、要项页标题里不一定带。 */
    val categoryName: String
        get() = categories.firstOrNull { it.number == category }?.name.orEmpty()

    val empty: Boolean get() = !loading && error.isEmpty() && visible.isEmpty()
}

class KakuyomuContestWorksViewModel(
    private val slug: String,
    private val initialTitle: String,
    startCategory: Int = 0,
    startOrder: KakuyomuContestOrder = KakuyomuContestOrder.Weekly,
) : ViewModel() {

    private val _state = MutableStateFlow(
        KakuyomuContestWorksState(
            slug = slug,
            initialTitle = initialTitle,
            order = startOrder,
            category = if (startCategory > 0) startCategory else 0,
        ),
    )
    val state: StateFlow<KakuyomuContestWorksState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        loadFirst()
    }

    fun retry() {
        loadFirst()
    }

    fun setKeyword(raw: String) {
        _state.update { it.copy(keyword = raw) }
    }

    fun clearKeyword() {
        _state.update { it.copy(keyword = "") }
    }

    fun setOrder(order: KakuyomuContestOrder) {
        if (_state.value.order == order) return
        _state.update { it.copy(order = order) }
        loadFirst()
    }

    fun setCategory(number: Int) {
        if (_state.value.category == number) return
        _state.update { it.copy(category = number) }
        loadFirst()
    }

    fun loadMore() {
        val snapshot = _state.value
        if (snapshot.loading || snapshot.loadingMore || !snapshot.hasNextPage) return
        val nextPage = snapshot.page + 1
        _state.update { it.copy(loadingMore = true, moreError = "") }
        job = viewModelScope.launch {
            runCatching {
                KakuyomuClient.fetchContestWorks(
                    slug = snapshot.slug,
                    page = nextPage,
                    order = snapshot.order,
                    categoryNumber = snapshot.category,
                )
            }.onSuccess { feed ->
                _state.update { current ->
                    current.copy(
                        works = merge(current.works, feed.works),
                        workCount = if (feed.workCount > 0) feed.workCount else current.workCount,
                        categories = if (feed.categories.isNotEmpty()) feed.categories else current.categories,
                        page = feed.page,
                        hasNextPage = feed.hasNextPage,
                        loadingMore = false,
                    )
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

    private fun loadFirst() {
        // 切部门或排序时旧响应回来得晚就丢掉，别让它盖掉新筛选的结果
        job?.cancel()
        val snapshot = _state.value
        _state.update {
            it.copy(
                loading = true,
                error = "",
                moreError = "",
                works = emptyList(),
                page = 0,
                hasNextPage = false,
                loadingMore = false,
            )
        }
        job = viewModelScope.launch {
            runCatching {
                KakuyomuClient.fetchContestWorks(
                    slug = snapshot.slug,
                    page = 1,
                    order = snapshot.order,
                    categoryNumber = snapshot.category,
                )
            }.onSuccess { feed ->
                _state.update {
                    it.copy(
                        works = feed.works,
                        workCount = feed.workCount,
                        categories = feed.categories,
                        page = feed.page,
                        hasNextPage = feed.hasNextPage,
                        loading = false,
                        initialTitle = it.initialTitle.ifEmpty { feed.title },
                    )
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        loading = false,
                        error = error.message.orEmpty().ifEmpty { "取不到参赛作品" },
                    )
                }
            }
        }
    }

    private fun merge(
        current: List<KakuyomuContestWork>,
        next: List<KakuyomuContestWork>,
    ): List<KakuyomuContestWork> {
        if (next.isEmpty()) return current
        val seen = current.mapTo(mutableSetOf()) { it.workId }
        return current + next.filter { seen.add(it.workId) }
    }
}

/** 赛事要项页：一页说明，取到就渲染，取不到给原因与重试。 */
data class KakuyomuContestDetailState(
    val slug: String = "",
    val initialTitle: String = "",
    val loading: Boolean = false,
    val error: String = "",
    val detail: KakuyomuContestDetail? = null,
) {
    val title: String get() = detail?.title?.takeIf { it.isNotEmpty() } ?: initialTitle
}

class KakuyomuContestDetailViewModel(
    private val slug: String,
    private val initialTitle: String,
    private val closed: Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(
        KakuyomuContestDetailState(slug = slug, initialTitle = initialTitle, loading = true),
    )
    val state: StateFlow<KakuyomuContestDetailState> = _state.asStateFlow()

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
            runCatching { KakuyomuClient.fetchContestDetail(slug = slug, closed = closed) }
                .onSuccess { detail ->
                    _state.update { it.copy(detail = detail, loading = false) }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            loading = false,
                            error = error.message.orEmpty().ifEmpty { "取不到赛事要项" },
                        )
                    }
                }
        }
    }
}

/** 榜单页按赛事与起始部門建 ViewModel：从要项页点部門进来时首屏就按该部門取。 */
class KakuyomuContestWorksViewModelFactory(
    private val slug: String,
    private val initialTitle: String,
    private val startCategory: Int,
    private val startOrder: KakuyomuContestOrder,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(KakuyomuContestWorksViewModel::class.java)) {
            "未知的 ViewModel：${modelClass.name}"
        }
        return KakuyomuContestWorksViewModel(
            slug = slug,
            initialTitle = initialTitle,
            startCategory = startCategory,
            startOrder = startOrder,
        ) as T
    }
}

class KakuyomuContestDetailViewModelFactory(
    private val slug: String,
    private val initialTitle: String,
    private val closed: Boolean,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(KakuyomuContestDetailViewModel::class.java)) {
            "未知的 ViewModel：${modelClass.name}"
        }
        return KakuyomuContestDetailViewModel(
            slug = slug,
            initialTitle = initialTitle,
            closed = closed,
        ) as T
    }
}
