package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeContent
import com.Yunmeng.love.core.kakuyomu.KakuyomuLocalStore
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface KakuyomuEpisodeUiState {
    data object Loading : KakuyomuEpisodeUiState

    data class Success(val content: KakuyomuEpisodeContent) : KakuyomuEpisodeUiState

    data class Failure(val message: String) : KakuyomuEpisodeUiState
}

/**
 * 单话正文：取到正文才落阅读进度，取不到就只提示错误，不写进度。
 */
class KakuyomuEpisodeViewModel(
    private val store: KakuyomuLocalStore,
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
            runCatching { KakuyomuClient.fetchEpisodeContent(workId = workId, episodeId = episodeId) }
                .onSuccess { content ->
                    _state.value = KakuyomuEpisodeUiState.Success(content)
                    if (content.index >= 0) {
                        store.saveProgress(
                            workId = workId,
                            progress = KakuyomuProgress(
                                episodeId = episodeId,
                                index = content.index,
                                readAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
                .onFailure { error -> _state.value = KakuyomuEpisodeUiState.Failure(error.message.orEmpty()) }
        }
    }
}

class KakuyomuEpisodeViewModelFactory(
    private val store: KakuyomuLocalStore,
    private val workId: String,
    private val episodeId: String,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        KakuyomuEpisodeViewModel(store = store, workId = workId, episodeId = episodeId) as T
}

fun kakuyomuEpisodeViewModelFactory(
    workId: String,
    episodeId: String,
    store: KakuyomuLocalStore,
): ViewModelProvider.Factory =
    KakuyomuEpisodeViewModelFactory(store = store, workId = workId, episodeId = episodeId)
