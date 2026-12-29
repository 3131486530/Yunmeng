package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuFavorite
import com.Yunmeng.love.core.kakuyomu.KakuyomuLocalStore
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 收藏切换结果，交给界面弹提示条。 */
data class KakuyomuFavoriteEvent(val favorited: Boolean)

sealed interface KakuyomuWorkUiState {
    data object Loading : KakuyomuWorkUiState

    data class Content(val detail: KakuyomuWorkDetail) : KakuyomuWorkUiState

    data class Failure(val message: String) : KakuyomuWorkUiState
}

/**
 * 作品详情：站点数据一次请求拿全，本地进度与收藏各自读 DataStore。
 *
 * 本地进度和收藏只是锦上添花，读不出来不影响目录与正文展示，与旧版一致。
 */
class KakuyomuWorkViewModel(
    private val store: KakuyomuLocalStore,
    private val workId: String,
) : ViewModel() {

    private val _state = MutableStateFlow<KakuyomuWorkUiState>(KakuyomuWorkUiState.Loading)
    val state: StateFlow<KakuyomuWorkUiState> = _state.asStateFlow()

    private val _progress = MutableStateFlow<KakuyomuProgress?>(null)
    val progress: StateFlow<KakuyomuProgress?> = _progress.asStateFlow()

    private val _favorite = MutableStateFlow(false)
    val favorite: StateFlow<Boolean> = _favorite.asStateFlow()

    /** 书籍化作品：空列表就是这部没出过书，界面不出该块。 */
    private val _publications = MutableStateFlow<List<KakuyomuPublication>>(emptyList())
    val publications: StateFlow<List<KakuyomuPublication>> = _publications.asStateFlow()

    private val _events = MutableSharedFlow<KakuyomuFavoriteEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<KakuyomuFavoriteEvent> = _events.asSharedFlow()

    private var lastFavorite: KakuyomuFavorite? = null

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = KakuyomuWorkUiState.Loading
            runCatching { KakuyomuClient.fetchWorkDetail(workId) }
                .onSuccess { detail -> _state.value = KakuyomuWorkUiState.Content(detail) }
                .onFailure { error ->
                    _state.value = KakuyomuWorkUiState.Failure(error.message.orEmpty())
                }
            reloadLocal()
            loadPublications()
        }
    }

    /** 书籍化信息只是补充，取不到就当这部没出过书，不影响目录与正文。 */
    private fun loadPublications() {
        viewModelScope.launch {
            _publications.value = runCatching { KakuyomuClient.fetchWorkPublications(workId) }
                .getOrDefault(emptyList())
        }
    }

    fun toggleFavorite() {
        val detail = (_state.value as? KakuyomuWorkUiState.Content)?.detail ?: return
        val favorite = KakuyomuFavorite(
            workId = workId,
            title = detail.title,
            authorName = detail.authorName,
            updatedAt = detail.updatedAt,
            savedAt = System.currentTimeMillis(),
        )
        viewModelScope.launch {
            lastFavorite = favorite
            val favorited = store.toggleFavorite(favorite)
            _favorite.value = favorited
            _events.tryEmit(KakuyomuFavoriteEvent(favorited = favorited))
        }
    }

    /** 撤销取消收藏：把取消前那一次的快照写回。 */
    fun undoFavoriteRemoval() {
        val favorite = lastFavorite ?: return
        viewModelScope.launch {
            store.restoreFavorite(favorite)
            _favorite.value = true
        }
    }

    /**
     * 重读本地进度与收藏状态。
     * 阅读进度是在阅读页写进去的，作品页只靠 init 读一次的话，Navigation 3 复用 ViewModel 后
     * 「继续阅读」入口会一直停在进入时的旧值（显示「开始阅读」），必须杀掉进程才会重新读。
     */
    fun refreshLocal() {
        viewModelScope.launch { reloadLocal() }
    }

    private suspend fun reloadLocal() {
        _progress.value = store.readProgress(workId)
        _favorite.value = store.isFavorite(workId)
    }
}

class KakuyomuWorkViewModelFactory(
    private val store: KakuyomuLocalStore,
    private val workId: String,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        KakuyomuWorkViewModel(store = store, workId = workId) as T
}

fun kakuyomuWorkViewModelFactory(workId: String, store: KakuyomuLocalStore): ViewModelProvider.Factory =
    KakuyomuWorkViewModelFactory(store = store, workId = workId)
