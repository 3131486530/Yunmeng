package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface KakuyomuPublicationUiState {
    data object Loading : KakuyomuPublicationUiState

    data class Content(val detail: KakuyomuPublicationDetail) : KakuyomuPublicationUiState

    data class Failure(val message: String) : KakuyomuPublicationUiState
}

/**
 * 书籍化详情：站点一次返回全部内容，这里只负责请求与失败重试。
 *
 * 下拉刷新保留当前内容，避免整页回到骨架屏。
 */
class KakuyomuPublicationViewModel(private val slug: String) : ViewModel() {

    private val _state = MutableStateFlow<KakuyomuPublicationUiState>(KakuyomuPublicationUiState.Loading)
    val state: StateFlow<KakuyomuPublicationUiState> = _state.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = KakuyomuPublicationUiState.Loading
            _state.value = fetch()
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _refreshing.value = true
            val next = fetch()
            if (next is KakuyomuPublicationUiState.Content) {
                _state.value = next
            }
            _refreshing.value = false
        }
    }

    private suspend fun fetch(): KakuyomuPublicationUiState =
        runCatching { KakuyomuClient.fetchPublicationDetail(slug) }
            .fold(
                onSuccess = { detail -> KakuyomuPublicationUiState.Content(detail) },
                onFailure = { error -> KakuyomuPublicationUiState.Failure(error.message.orEmpty()) },
            )
}

class KakuyomuPublicationViewModelFactory(
    private val slug: String,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        KakuyomuPublicationViewModel(slug = slug) as T
}

fun kakuyomuPublicationViewModelFactory(slug: String): ViewModelProvider.Factory =
    KakuyomuPublicationViewModelFactory(slug = slug)