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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

sealed interface KakuyomuEpisodeUiState {
    data object Loading : KakuyomuEpisodeUiState

    data class Success(val content: KakuyomuEpisodeContent) : KakuyomuEpisodeUiState

    data class Failure(val message: String) : KakuyomuEpisodeUiState
}

/**
 * 一话正文的状态与阅读页码：读进度时取回上次读到第几页，翻页时把页码写回本地进度。
 */
private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

    /** 临时：最近一次写入的页码，用于在阅读页显示保存是否真的发生。 */
    private val _debugSavedPage = MutableStateFlow(-1)
    val debugSavedPage: StateFlow<Int> = _debugSavedPage.asStateFlow()

    /** 临时诊断：进入时从盘上读到的原始值（-1 无记录，-2 键为空）。 */
    private val _debugReadPage = MutableStateFlow(-9)
    val debugReadPage: StateFlow<Int> = _debugReadPage.asStateFlow()

    /** 临时诊断：最近一次写盘是否成功（1 成功，0 失败）。 */
    private val _debugWriteOk = MutableStateFlow(-9)
    val debugWriteOk: StateFlow<Int> = _debugWriteOk.asStateFlow()

    /** 临时诊断：实际用于读写的键，workId/episodeId 各取末尾 6 位。 */
    private val _debugKey = MutableStateFlow("")
    val debugKey: StateFlow<String> = _debugKey.asStateFlow()

    /** 临时诊断：进入阅读页的次数，用来确认每次进入是否真的重读了盘上页码。 */
    private val _debugEnterCount = MutableStateFlow(0)
    val debugEnterCount: StateFlow<Int> = _debugEnterCount.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = KakuyomuEpisodeUiState.Loading
            val saved = runCatching { store.readProgress(workId) }.getOrNull()
            // 从后一话往回翻进来时停在上一话的最后一页：页数要等分页完才知道，先用标记值占位。
            val fromNext = store.consumeEntryFromNextEpisode(workId, episodeId)
            // 只认这一话自己记住的页码；没有记录就从头开始。
            // 不再用「从下一话翻进来就停末页」的覆盖逻辑：那会盖掉记住的位置。
            val rawPage = runCatching { store.readEpisodePageRaw(workId, episodeId) }.getOrDefault(-2)
            val page = if (rawPage >= 0) rawPage else 0
            _debugReadPage.value = rawPage
            _debugKey.value = workId.takeLast(6) + "/" + episodeId.takeLast(6)
            _initialPage.value = page
            savedPage = page
            _debugSavedPage.value = page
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
                        // 占位值不落盘：进度里的页码只记真实页，落到末页后由 savePage 覆盖。
                        page = if (page == LAST_PAGE) 0 else page,
                    ),
                )
                // 只知道「末页」这种占位页码时先不记，等真正落到某一页再写，免得写下 Int.MAX_VALUE。
                if (page != LAST_PAGE) store.saveEpisodePage(workId, episodeId, page)
            }
        }
    }

    /**
     * 每次进入阅读页都重读一次盘上的页码。
     *
     * Navigation 3 下同一路由的 ViewModel 不一定随页面退出而销毁，init 里的一次性读取不会重跑，
     * initialPage 就会永远停在第一次进入时的值——表现为「页码存住了，再进来还是第一页」。
     */
    fun refreshSavedPageOnEnter() {
        _debugEnterCount.value = _debugEnterCount.value + 1
        val raw = runCatching { store.readEpisodePageRaw(workId, episodeId) }.getOrDefault(-2)
        _debugReadPage.value = raw
        _debugWriteOk.value = -9
        _debugKey.value = workId.takeLast(6) + "/" + episodeId.takeLast(6)
        // 盘上有记录才恢复；没有记录就从头看，别把内存里上一次的页码当成本次的位置。
        val restored = if (raw >= 0) raw else 0
        savedPage = restored
        _debugSavedPage.value = restored
        _initialPage.value = restored
    }

    /** 阅读页翻到第 [page] 页时调用：页码变了才写盘。 */
    fun savePage(page: Int) {
        val safe = page.coerceAtLeast(0)
        if (safe == savedPage) return
        savedPage = safe
        _debugSavedPage.value = safe
        val current = _state.value as? KakuyomuEpisodeUiState.Success
        // 必须用不随 ViewModel 取消的作用域：翻完页马上退出页面时，viewModelScope 会被取消，
        // 写盘协程中途死掉，页码等于从未保存过——这正是「退出再进又回第一页」的原因。
        // 页码在主线程同步落盘：不排队、不等协程，翻完立刻退出也不会丢
        val written = runCatching { store.saveEpisodePage(workId, episodeId, safe) }.getOrDefault(false)
        // 写后立刻回读：确认盘上真的是这个页码，而不是只有内存里的值
        _debugWriteOk.value = if (written) {
            runCatching { store.readEpisodePageRaw(workId, episodeId) }.getOrDefault(-2)
        } else {
            -1
        }
        appScope.launch {
            if (current != null && current.content.index >= 0) {
                runCatching {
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
    }

    /** 从后一话往回翻进入 [previousEpisodeId] 之前调用，标记这一话要停在最后一页。 */
    /** 用户在这话里自己翻过页，回翻停末页的标记失效。 */
    fun clearEntryFromNextMark() {
        store.clearEntryFromNextEpisode(workId)
    }

    fun markEntryFromNextEpisode(previousEpisodeId: String) {
        store.markEntryFromNextEpisode(workId, previousEpisodeId)
    }

    companion object {
        /** [initialPage] 取这个值表示「打开时停在最后一页」，页数要等分页完才知道。 */
        const val LAST_PAGE = Int.MAX_VALUE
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
