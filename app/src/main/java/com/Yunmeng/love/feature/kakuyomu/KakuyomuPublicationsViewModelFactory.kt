package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.Yunmeng.love.core.kakuyomu.KakuyomuLocalStore

class KakuyomuPublicationsViewModelFactory(
    private val store: KakuyomuLocalStore,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(KakuyomuPublicationsViewModel::class.java)) {
            "未知的 ViewModel：${modelClass.name}"
        }
        return KakuyomuPublicationsViewModel(store = store) as T
    }
}

fun kakuyomuPublicationsViewModelFactory(store: KakuyomuLocalStore): ViewModelProvider.Factory =
    KakuyomuPublicationsViewModelFactory(store = store)
