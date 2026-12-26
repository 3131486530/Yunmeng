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
 * 一话正文的状态与阅读页码：读进度时取回上次读到第几页，翻页时把页码写回本地进度。
 */
class KakuyomuEpisodeViewModel(
    private val store: KakuyomuLocalStore,
    private val workId: String,
    private val episodeId: String,
) : ViewModel() {

    private val _state = MutableStateFlow<KakuyomuEpisodeUiState>(KakuyomuEpisodeUiState.Loading)
    val state: StateFlow<KakuyomuEpisodeUiState> = _state.asStateFlow()

    private val _initialPage = MutableStateFlow(0)
    val initialPage: StateFlow<Int> = _initialPage.asStateFlow()

    /** 已经落盘的页码，避免同一页反复写盘。 */
    private var savedPage = -1

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = KakuyomuEpisodeUiState.Loading
            val saved = runCatching { store.readProgress(workId) }.getOrNull()
            val page = saved?.takeIf { it.episodeId == episodeId }?.page ?: 0
            _initialPage.value = page
            savedPage = page
            val result = runCatching {
                KakuyomuClient.fetchEpisodeContent(workId = workId, episodeId = episodeId)
            }
            val content = result.getOrNull()
            if (content == null) {
                _state.value =
                    KakuyomuEpisodeUiState.Failure(result.exceptionOrNull()?.message.orEmpty())
                return@launch
            }
            _state.value = KakuyomuEpisodeUiState.Success(content)
            if (content.index >= 0) {
                store.saveProgress(
                    workId = workId,
                    progress = KakuyomuProgress(
                        episodeId = episodeId,
                        index = content.index,
                        readAt = System.currentTimeMillis(),
                        page = page,
                    ),
                )
            }
        }
    }

    /** 阅读页翻到第 [page] 页时调用：页码变了才写盘。 */
    fun savePage(page: Int) {
        val current = _state.value as? KakuyomuEpisodeUiState.Success ?: return
        val safe = page.coerceAtLeast(0)
        if (current.content.index < 0 || safe == savedPage) return
        savedPage = safe
        viewModelScope.launch {
            store.saveProgress(
                workId = workId,
                progress = KakuyomuProgress(
                    episodeId = episodeId,
                    index = current.content.index,
                    readAt = System.currentTimeMillis(),
                    page = safe,
                ),
            )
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
