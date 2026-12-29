package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestDetail
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 赛事要项页：一页说明，取到就渲染，取不到给原因与重试。 */
data class KakuyomuContestDetailState(
    val slug: String = "",
    val initialTitle: String = "",
    val loading: Boolean = false,
    val error: String = "",
    val detail: KakuyomuContestDetail? = null,
) {
    val title: String get() = detail?.title?.takeIf { it.isNotEmpty() } ?: initialTitle
}

class KakuyomuContestDetailViewModel(
    private val slug: String,
    private val initialTitle: String,
    private val closed: Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(
        KakuyomuContestDetailState(slug = slug, initialTitle = initialTitle, loading = true),
    )
    val state: StateFlow<KakuyomuContestDetailState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    fun retry() {
        load()
    }

    private fun load() {
        job?.cancel()
        _state.update { it.copy(loading = true, error = "") }
        job = viewModelScope.launch {
            runCatching { KakuyomuClient.fetchContestDetail(slug = slug, closed = closed) }
                .onSuccess { detail ->
                    _state.update { it.copy(detail = detail, loading = false) }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            loading = false,
                            error = error.message.orEmpty().ifEmpty { "取不到赛事要项" },
                        )
                    }
                }
        }
    }
}

class KakuyomuContestDetailViewModelFactory(
    private val slug: String,
    private val initialTitle: String,
    private val closed: Boolean,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(KakuyomuContestDetailViewModel::class.java)) {
            "未知的 ViewModel：${modelClass.name}"
        }
        return KakuyomuContestDetailViewModel(
            slug = slug,
            initialTitle = initialTitle,
            closed = closed,
        ) as T
    }
}
