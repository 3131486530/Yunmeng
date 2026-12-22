package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeContent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 正文页状态：只取当前这一话的正文与相邻话标题。 */
sealed interface KakuyomuEpisodeUiState {
    data object Loading : KakuyomuEpisodeUiState
    data class Success(val content: KakuyomuEpisodeContent) : KakuyomuEpisodeUiState
    data class Failure(val message: String) : KakuyomuEpisodeUiState
}

class KakuyomuEpisodeViewModel(
    private val workId: String,
    private val episodeId: String,
) : ViewModel() {
    private val _state = MutableStateFlow<KakuyomuEpisodeUiState>(KakuyomuEpisodeUiState.Loading)
    val state: StateFlow<KakuyomuEpisodeUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = KakuyomuEpisodeUiState.Loading
            val loaded = runCatching { KakuyomuClient.fetchEpisodeContent(workId, episodeId) }
            loaded.onSuccess { content ->
                _state.value = KakuyomuEpisodeUiState.Success(content)
            }.onFailure { error ->
                _state.value = KakuyomuEpisodeUiState.Failure(error.message ?: "网络请求失败")
            }
        }
    }
}

class KakuyomuEpisodeViewModelFactory(
    private val workId: String,
    private val episodeId: String,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        KakuyomuEpisodeViewModel(workId = workId, episodeId = episodeId) as T
}

fun kakuyomuEpisodeViewModelFactory(workId: String, episodeId: String): ViewModelProvider.Factory =
    KakuyomuEpisodeViewModelFactory(workId = workId, episodeId = episodeId)
