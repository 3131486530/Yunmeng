package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 作品详情页状态。
 *
 * 详情先到位，章节目录紧随其后；目录失败时详情仍可用，页面上给出重试。
 */
sealed interface KakuyomuWorkUiState {
    data object Loading : KakuyomuWorkUiState
    data class Content(
        val detail: KakuyomuWorkDetail,
        val episodes: List<KakuyomuEpisode>,
        val catalogError: String? = null,
    ) : KakuyomuWorkUiState

    data class Failure(val message: String) : KakuyomuWorkUiState
}

class KakuyomuWorkViewModel(
    private val workId: String,
    val initialRank: Int,
) : ViewModel() {
    private val _state = MutableStateFlow<KakuyomuWorkUiState>(KakuyomuWorkUiState.Loading)
    val state: StateFlow<KakuyomuWorkUiState> = _state.asStateFlow()

    private var detail: KakuyomuWorkDetail? = null
    private var episodes: List<KakuyomuEpisode>? = null

    init {
        load()
    }

    /** 整页加载：详情缺失才算失败，目录失败只影响目录区块。 */
    fun load() {
        viewModelScope.launch {
            _state.value = KakuyomuWorkUiState.Loading
            val loadedDetail = runCatching { KakuyomuClient.fetchWorkDetail(workId) }
            val detailValue = loadedDetail.getOrElse { error ->
                _state.value = KakuyomuWorkUiState.Failure(error.message ?: "网络请求失败")
                return@launch
            }
            detail = detailValue
            val loadedEpisodes = runCatching { KakuyomuClient.fetchAllEpisodes(workId) }
            val episodeValue = loadedEpisodes.getOrNull()
            if (episodeValue != null) episodes = episodeValue
            _state.value = KakuyomuWorkUiState.Content(
                detail = detailValue,
                episodes = episodeValue ?: episodes.orEmpty(),
                catalogError = if (episodeValue == null) {
                    loadedEpisodes.exceptionOrNull()?.message ?: "目录加载失败"
                } else {
                    null
                },
            )
        }
    }

    /** 只重试目录，详情保持不动。 */
    fun retryCatalog() {
        val currentDetail = detail ?: return
        viewModelScope.launch {
            _state.value = KakuyomuWorkUiState.Content(
                detail = currentDetail,
                episodes = episodes.orEmpty(),
                catalogError = null,
            )
            val loaded = runCatching { KakuyomuClient.fetchAllEpisodes(workId) }
            val episodeValue = loaded.getOrNull()
            if (episodeValue != null) episodes = episodeValue
            _state.value = KakuyomuWorkUiState.Content(
                detail = currentDetail,
                episodes = episodeValue ?: episodes.orEmpty(),
                catalogError = if (episodeValue == null) loaded.exceptionOrNull()?.message ?: "目录加载失败" else null,
            )
        }
    }
}

class KakuyomuWorkViewModelFactory(
    private val workId: String,
    private val initialRank: Int,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        KakuyomuWorkViewModel(workId = workId, initialRank = initialRank) as T
}

fun kakuyomuWorkViewModelFactory(workId: String, initialRank: Int): ViewModelProvider.Factory =
    KakuyomuWorkViewModelFactory(workId = workId, initialRank = initialRank)
