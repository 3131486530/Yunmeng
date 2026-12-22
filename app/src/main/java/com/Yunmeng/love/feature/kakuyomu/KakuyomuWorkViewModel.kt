package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 作品详情页状态。详情与完整目录由站点 GraphQL 一次返回，不需要二次请求。 */
sealed interface KakuyomuWorkUiState {
    data object Loading : KakuyomuWorkUiState
    data class Content(val detail: KakuyomuWorkDetail) : KakuyomuWorkUiState
    data class Failure(val message: String) : KakuyomuWorkUiState
}

class KakuyomuWorkViewModel(private val workId: String) : ViewModel() {
    private val _state = MutableStateFlow<KakuyomuWorkUiState>(KakuyomuWorkUiState.Loading)
    val state: StateFlow<KakuyomuWorkUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = KakuyomuWorkUiState.Loading
            val loaded = runCatching { KakuyomuClient.fetchWorkDetail(workId) }
            loaded.onSuccess { detail ->
                _state.value = KakuyomuWorkUiState.Content(detail)
            }.onFailure { error ->
                _state.value = KakuyomuWorkUiState.Failure(error.message ?: "网络请求失败")
            }
        }
    }
}

class KakuyomuWorkViewModelFactory(
    private val workId: String,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        KakuyomuWorkViewModel(workId = workId) as T
}

fun kakuyomuWorkViewModelFactory(workId: String): ViewModelProvider.Factory =
    KakuyomuWorkViewModelFactory(workId = workId)
