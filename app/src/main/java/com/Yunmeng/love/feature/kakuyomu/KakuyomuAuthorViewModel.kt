package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuAuthor
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface KakuyomuAuthorUiState {
    data object Loading : KakuyomuAuthorUiState

    data class Content(val author: KakuyomuAuthor) : KakuyomuAuthorUiState

    data class Failure(val message: String) : KakuyomuAuthorUiState
}

/**
 * 作者主页：站点一次请求返回账号信息与作品列表，本地无状态。
 */
class KakuyomuAuthorViewModel(
    private val screenName: String,
) : ViewModel() {

    private val _state = MutableStateFlow<KakuyomuAuthorUiState>(KakuyomuAuthorUiState.Loading)
    val state: StateFlow<KakuyomuAuthorUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = KakuyomuAuthorUiState.Loading
            runCatching { KakuyomuClient.fetchAuthor(screenName) }
                .onSuccess { author -> _state.value = KakuyomuAuthorUiState.Content(author) }
                .onFailure { error -> _state.value = KakuyomuAuthorUiState.Failure(error.message.orEmpty()) }
        }
    }
}

class KakuyomuAuthorViewModelFactory(
    private val screenName: String,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        KakuyomuAuthorViewModel(screenName = screenName) as T
}

fun kakuyomuAuthorViewModelFactory(screenName: String): ViewModelProvider.Factory =
    KakuyomuAuthorViewModelFactory(screenName = screenName)