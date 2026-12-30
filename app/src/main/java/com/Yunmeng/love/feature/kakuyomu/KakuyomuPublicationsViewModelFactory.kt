package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.Yunmeng.love.core.kakuyomu.KakuyomuLocalStore

class KakuyomuPublicationsViewModelFactory(
    private val store: KakuyomuLocalStore,
    private val labelId: String = "",
    private val labelName: String = "",
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(KakuyomuPublicationsViewModel::class.java)) {
            "未知的 ViewModel：${modelClass.name}"
        }
        return KakuyomuPublicationsViewModel(
            store = store,
            initialLabelId = labelId,
            initialLabelName = labelName,
        ) as T
    }
}

fun kakuyomuPublicationsViewModelFactory(
    store: KakuyomuLocalStore,
    labelId: String = "",
    labelName: String = "",
): ViewModelProvider.Factory =
    KakuyomuPublicationsViewModelFactory(store = store, labelId = labelId, labelName = labelName)
