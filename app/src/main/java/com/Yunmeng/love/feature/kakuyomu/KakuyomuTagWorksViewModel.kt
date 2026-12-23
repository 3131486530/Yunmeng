package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuWork
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 标签作品页状态：首屏加载、失败、内容三段，内容里再带翻页进度。 */
sealed interface KakuyomuTagWorksUiState {
    data object Loading : KakuyomuTagWorksUiState

    data class Content(
        val works: List<KakuyomuWork>,
        val page: Int = 1,
        val hasNextPage: Boolean = false,
        val loadingMore: Boolean = false,
        val moreError: String = "",
    ) : KakuyomuTagWorksUiState

    data class Failure(val message: String) : KakuyomuTagWorksUiState
}

/** 标签作品页最近一次成功结果：从作品页退回来再进去先出内容，避免整页闪加载。 */
private val tagWorksCache = mutableMapOf<String, KakuyomuTagWorksUiState.Content>()

/**
 * 标签作品页：站点每页 50 部，首屏取第 1 页，滚到底再按 page+1 追加。
 *
 * 翻页失败只把错误挂在列表尾部，不清掉已经拿到的作品。
 */
class KakuyomuTagWorksViewModel(private val tag: String) : ViewModel() {

    private val _state = MutableStateFlow<KakuyomuTagWorksUiState>(KakuyomuTagWorksUiState.Loading)
    val state: StateFlow<KakuyomuTagWorksUiState> = _state.asStateFlow()

    init {
        val cached = tagWorksCache[tag]
        if (cached == null) {
            load()
        } else {
            _state.value = cached
            load(silent = true)
        }
    }

    fun retry() = load()

    fun load(silent: Boolean = false) {
        val current = _state.value as? KakuyomuTagWorksUiState.Content
        val keep = current != null && current.works.isNotEmpty()
        viewModelScope.launch {
            if (!silent || !keep) _state.value = KakuyomuTagWorksUiState.Loading
            runCatching { KakuyomuClient.fetchTagWorks(tag = tag, page = 1) }
                .onSuccess { page ->
                    val content = KakuyomuTagWorksUiState.Content(
                        works = page.works,
                        page = page.page,
                        hasNextPage = page.hasNextPage,
                    )
                    tagWorksCache[tag] = content
                    _state.value = content
                }
                .onFailure { error ->
                    _state.value = if (silent && keep && current != null) {
                        current
                    } else {
                        KakuyomuTagWorksUiState.Failure(error.message.orEmpty())
                    }
                }
        }
    }

    fun loadMore() {
        val current = _state.value as? KakuyomuTagWorksUiState.Content ?: return
        if (!current.hasNextPage || current.loadingMore) return
        viewModelScope.launch {
            _state.value = current.copy(loadingMore = true, moreError = "")
            runCatching { KakuyomuClient.fetchTagWorks(tag = tag, page = current.page + 1) }
                .onSuccess { page ->
                    val content = KakuyomuTagWorksUiState.Content(
                        works = (current.works + page.works).distinctBy { it.id },
                        page = page.page,
                        hasNextPage = page.hasNextPage,
                    )
                    tagWorksCache[tag] = content
                    _state.value = content
                }
                .onFailure { error ->
                    _state.value = current.copy(loadingMore = false, moreError = error.message.orEmpty())
                }
        }
    }
}

private class KakuyomuTagWorksViewModelFactory(private val tag: String) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        KakuyomuTagWorksViewModel(tag = tag) as T
}

fun kakuyomuTagWorksViewModelFactory(tag: String): ViewModelProvider.Factory =
    KakuyomuTagWorksViewModelFactory(tag = tag)