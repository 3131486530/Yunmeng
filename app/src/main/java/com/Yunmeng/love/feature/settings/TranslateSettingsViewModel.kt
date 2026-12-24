package com.Yunmeng.love.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.translate.TranslateClient
import com.Yunmeng.love.core.translate.TranslatePreferences
import com.Yunmeng.love.core.translate.TranslateSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface TranslateStatus {
    data object Idle : TranslateStatus
    data object Running : TranslateStatus

    /** 排队中：已达每分钟上限，等到窗口重置再发。 */
    data class Queued(val waitSeconds: Int) : TranslateStatus
    data class Done(val message: String) : TranslateStatus
    data class Failed(val message: String) : TranslateStatus
}

/**
 * 翻译设置：草稿留在内存，点「保存并测试」才落盘并发一次真实翻译请求，
 * 这样用户能立刻知道地址、模型、Key 是否真的可用。
 */
class TranslateSettingsViewModel(
    private val preferences: TranslatePreferences,
    private val client: TranslateClient,
) : ViewModel() {

    private val _draft = MutableStateFlow(TranslateSettings())
    val draft: StateFlow<TranslateSettings> = _draft.asStateFlow()

    private val _status = MutableStateFlow<TranslateStatus>(TranslateStatus.Idle)
    val status: StateFlow<TranslateStatus> = _status.asStateFlow()

    init {
        viewModelScope.launch {
            _draft.value = preferences.settings.first()
        }
    }

    fun setEndpoint(value: String) {
        _draft.value = _draft.value.copy(endpoint = value)
        resetStatus()
    }

    fun setApiKey(value: String) {
        _draft.value = _draft.value.copy(apiKey = value)
        resetStatus()
    }

    fun setModel(value: String) {
        _draft.value = _draft.value.copy(model = value)
        resetStatus()
    }

    fun setTargetLanguage(value: String) {
        _draft.value = _draft.value.copy(targetLanguage = value)
        resetStatus()
    }

    /** 只接受纯数字；留空或 0 表示不限速。 */
    fun setRequestsPerMinute(value: String) {
        val digits = value.filter { it.isDigit() }.take(3)
        val parsed = digits.toIntOrNull() ?: 0
        _draft.value = _draft.value.copy(
            requestsPerMinute = parsed.coerceIn(0, TranslateSettings.MAX_REQUESTS_PER_MINUTE),
        )
        resetStatus()
    }

    fun saveAndTest() {
        val settings = _draft.value
        if (!settings.configured) {
            _status.value = TranslateStatus.Failed("接口地址、模型名与 API Key 都要填")
            return
        }
        viewModelScope.launch {
            _status.value = TranslateStatus.Running
            preferences.save(settings)
            client.translate(
                settings = settings,
                text = PROBE_TEXT,
                onQueued = { waitMillis ->
                    _status.value = TranslateStatus.Queued(
                        ((waitMillis + 999L) / 1000L).toInt().coerceAtLeast(1),
                    )
                },
            ).fold(
                onSuccess = { result ->
                    _status.value = TranslateStatus.Done(
                        "连通正常，示例译文：" + result.replace('\n', ' ').take(40),
                    )
                },
                onFailure = { error ->
                    _status.value = TranslateStatus.Failed(error.message ?: "接口调用失败")
                },
            )
        }
    }

    private fun resetStatus() {
        when (_status.value) {
            is TranslateStatus.Done, is TranslateStatus.Failed, is TranslateStatus.Queued ->
                _status.value = TranslateStatus.Idle
            else -> Unit
        }
    }

    private companion object {
        const val PROBE_TEXT = "雨下了一整夜，她坐在窗前，一直等到天亮。"
    }
}
