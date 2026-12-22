package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuWork
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 轻小说页状态。 */
sealed interface KakuyomuUiState {
    data object Loading : KakuyomuUiState
    data class Success(val works: List<KakuyomuWork>) : KakuyomuUiState
    data class Failure(val message: String) : KakuyomuUiState
}

/**
 * 轻小说视图模型。
 *
 * 进入页面即拉取周榜，失败保留可读原因并支持重试；
 * 榜单为空视为解析失效，同样走失败态，避免展示空白页。
 */
class KakuyomuViewModel : ViewModel() {

    private val _state = MutableStateFlow<KakuyomuUiState>(KakuyomuUiState.Loading)
    val state: StateFlow<KakuyomuUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = KakuyomuUiState.Loading
            val result = runCatching { KakuyomuClient.fetchWeeklyRanking() }
            result.onSuccess { works ->
                _state.value = if (works.isEmpty()) {
                    KakuyomuUiState.Failure("榜单没有取到作品，可能站点结构已调整")
                } else {
                    KakuyomuUiState.Success(works)
                }
            }.onFailure { error ->
                _state.value = KakuyomuUiState.Failure(error.message ?: "网络请求失败")
            }
        }
    }
}