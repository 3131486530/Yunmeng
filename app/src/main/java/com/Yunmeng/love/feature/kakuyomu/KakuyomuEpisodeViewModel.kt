package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeContent
import com.Yunmeng.love.core.kakuyomu.KakuyomuLocalStore
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
 * 进度的写盘作用域：与页面生命周期解耦，翻完立刻退出也不会被取消。
 * 阅读位置本体不走这里，由阅读页经 ReaderPositionStore 同步写内存，两者互不阻塞。
 */
private val progressScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * 一话正文的加载状态，只负责「把正文取回来」和「把阅读进度记下来」。
 *
 * 页码不在这里：读取、结算、落盘全部由 [KakuyomuReadingSession] 与
 * [com.Yunmeng.love.core.reader.ReaderPositionStore] 负责。旧实现把初始页码放在 ViewModel 的
 * StateFlow 里异步加载，Navigation 3 复用 ViewModel 时不重跑 init，阅读页就永远拿到第一次进入时的 0，
 * 这是连续多个版本都回第一页的结构性原因，这里直接把这层真值去掉。
 */
class KakuyomuEpisodeViewModel(
    private val store: KakuyomuLocalStore,
    private val workId: String,
    private val episodeId: String,
) : ViewModel() {

    private val _state = MutableStateFlow<KakuyomuEpisodeUiState>(KakuyomuEpisodeUiState.Loading)
    val state: StateFlow<KakuyomuEpisodeUiState> = _state.asStateFlow()

    /** 该话在整本目录里的下标，取不到时为 -1。 */
    private var episodeIndex = -1

    /** 最近一次随进度写下的页码，避免同一页反复写。 */
    private var writtenPage = -1

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = KakuyomuEpisodeUiState.Loading
            val result = runCatching {
                KakuyomuClient.fetchEpisodeContent(workId = workId, episodeId = episodeId)
            }
            val content = result.getOrNull()
            if (content == null) {
                _state.value =
                    KakuyomuEpisodeUiState.Failure(result.exceptionOrNull()?.message.orEmpty())
                return@launch
            }
            episodeIndex = content.index
            _state.value = KakuyomuEpisodeUiState.Success(content)
            if (content.index >= 0) {
                // 记录「读到这一话」，但不能把已经记住的页码顺手抹成 0：同一话沿用原页码，换话才是新起点。
                val previous = runCatching { store.readProgress(workId) }.getOrNull()
                val keepPage = if (previous?.episodeId == episodeId) previous.page else 0
                writtenPage = keepPage
                // 写盘不能挂在 viewModelScope 上：跨话翻到上一话后马上返回，ViewModel 被清掉，
                // 这一条「读到这一话」就会随协程一起取消，表现为第一次跨话回翻的进度不记、第二次才记。
                progressScope.launch {
                    runCatching {
                        store.saveProgress(
                            workId = workId,
                            progress = KakuyomuProgress(
                                episodeId = episodeId,
                                index = content.index,
                                readAt = System.currentTimeMillis(),
                                page = keepPage,
                            ),
                        )
                    }
                }
            }
        }
    }

    /**
     * 阅读页真的翻到第 [page] 页后回调。
     *
     * 这里只把进度里的页码跟上，供书目/书架显示；阅读位置本身已经由阅读页同步落盘，
     * 所以即使这里排队失败，重新进来仍然回到正确页。
     */
    fun onPageTurned(page: Int) {
        val safe = page.coerceAtLeast(0)
        if (safe == writtenPage) return
        writtenPage = safe
        val index = episodeIndex
        if (index < 0) return
        progressScope.launch {
            runCatching {
                store.saveProgress(
                    workId = workId,
                    progress = KakuyomuProgress(
                        episodeId = episodeId,
                        index = index,
                        readAt = System.currentTimeMillis(),
                        page = safe,
                    ),
                )
            }
        }
    }
}

fun kakuyomuEpisodeViewModelFactory(
    workId: String,
    episodeId: String,
    store: KakuyomuLocalStore,
): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return KakuyomuEpisodeViewModel(
            store = store,
            workId = workId,
            episodeId = episodeId,
        ) as T
    }
}
