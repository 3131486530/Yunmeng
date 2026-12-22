package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuAuthor
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.merge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface KakuyomuAuthorUiState {
    data object Loading : KakuyomuAuthorUiState

    data class Content(
        val author: KakuyomuAuthor,
        val loadingMore: Boolean = false,
        val refreshing: Boolean = false,
    ) : KakuyomuAuthorUiState

    data class Failure(val message: String) : KakuyomuAuthorUiState
}

/** 作者作品页最近一次成功结果：从作品页退回来再进去先出内容，避免整页闪加载。 */
private val authorCache = mutableMapOf<String, KakuyomuAuthor>()

/**
 * 作者作品页：站点每页 50 部，首屏取第 1 页，滚到底再按 page+1 追加。
 *
 * 下拉刷新与缓存回填都走静默加载：失败时保留已有内容，不把用户手里的列表换成错误页。
 */
class KakuyomuAuthorViewModel(private val screenName: String) : ViewModel() {

    private val _state = MutableStateFlow<KakuyomuAuthorUiState>(KakuyomuAuthorUiState.Loading)
    val state: StateFlow<KakuyomuAuthorUiState> = _state.asStateFlow()

    init {
        val cached = authorCache[screenName]
        if (cached == null) {
            load()
        } else {
            _state.value = KakuyomuAuthorUiState.Content(author = cached)
            load(silent = true)
        }
    }

    fun load(silent: Boolean = false) {
        val current = (_state.value as? KakuyomuAuthorUiState.Content)?.author
        viewModelScope.launch {
            _state.value = if (silent && current != null) {
                KakuyomuAuthorUiState.Content(author = current, refreshing = true)
            } else {
                KakuyomuAuthorUiState.Loading
            }
            runCatching { KakuyomuClient.fetchAuthor(screenName = screenName, page = 1) }
                .onSuccess { author ->
                    authorCache[screenName] = author
                    _state.value = KakuyomuAuthorUiState.Content(author = author)
                }
                .onFailure { error ->
                    _state.value = if (silent && current != null) {
                        KakuyomuAuthorUiState.Content(author = current)
                    } else {
                        KakuyomuAuthorUiState.Failure(error.message.orEmpty())
                    }
                }
        }
    }

    fun loadMore() {
        val content = _state.value as? KakuyomuAuthorUiState.Content ?: return
        if (content.loadingMore || content.refreshing) return
        val current = content.author
        if (!current.hasNextPage) return
        _state.value = content.copy(loadingMore = true)
        viewModelScope.launch {
            runCatching { KakuyomuClient.fetchAuthor(screenName = screenName, page = current.page + 1) }
                .onSuccess { next ->
                    val merged = current.merge(next)
                    authorCache[screenName] = merged
                    _state.value = KakuyomuAuthorUiState.Content(author = merged)
                }
                .onFailure {
                    _state.value = KakuyomuAuthorUiState.Content(author = current)
                }
        }
    }

    /** 错误页上的重试走一次正常加载。 */
    fun retry() = load()
}

private class KakuyomuAuthorViewModelFactory(
    private val screenName: String,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        KakuyomuAuthorViewModel(screenName = screenName) as T
}

fun kakuyomuAuthorViewModelFactory(screenName: String): ViewModelProvider.Factory =
    KakuyomuAuthorViewModelFactory(screenName = screenName)
