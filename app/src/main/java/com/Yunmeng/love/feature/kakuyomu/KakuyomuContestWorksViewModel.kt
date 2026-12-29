package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestOrder
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestWork
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
