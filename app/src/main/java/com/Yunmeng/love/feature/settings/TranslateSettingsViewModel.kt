package com.Yunmeng.love.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.translate.AutoTranslate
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

    /** 已缓存译文的字数与条数：清缓存前让用户知道清掉的是多少东西。 */
    private val _cacheStats = MutableStateFlow(0 to 0)
    val cacheStats: StateFlow<Pair<Int, Int>> = _cacheStats.asStateFlow()

    private val _cacheCleared = MutableStateFlow(false)
    val cacheCleared: StateFlow<Boolean> = _cacheCleared.asStateFlow()

    init {
        viewModelScope.launch {
            _draft.value = preferences.settings.first()
        }
        refreshCacheStats()
    }

    /** 重新读一次缓存占用，进设置页与清缓存后都调。 */
    fun refreshCacheStats() {
        viewModelScope.launch {
            _cacheStats.value = AutoTranslate.cacheStats()
        }
    }

    /** 清空全部译文缓存，清完刷新占用。 */
    fun clearCache() {
        viewModelScope.launch {
            AutoTranslate.clearCache()
            _cacheStats.value = AutoTranslate.cacheStats()
            _cacheCleared.value = true
        }
    }

    fun dismissCacheCleared() {
        _cacheCleared.value = false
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

    /** 风格要求留空就是内置默认；超长截断，避免把整段小说贴进提示词。 */
    fun setStylePrompt(value: String) {
        _draft.value = _draft.value.copy(stylePrompt = value.take(MAX_STYLE_PROMPT_LENGTH))
        resetStatus()
    }

    /** 恢复默认风格要求：把内置那段正文填回输入框，不留空。 */
    fun resetStylePrompt() {
        _draft.value = _draft.value.copy(stylePrompt = TranslateSettings.DEFAULT_STYLE_PROMPT)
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

    /**
     * 顶栏额度牌开关：点一下即时落盘，不用等「保存并测试」。
     *
     * 草稿里也同步翻转，回到设置页看到的仍是同一个状态。
     */
    fun setShowQuotaChip(shown: Boolean) {
        _draft.value = _draft.value.copy(showQuotaChip = shown)
        viewModelScope.launch { preferences.saveShowQuotaChip(shown) }
    }

    /** 上下文窗口（token）：编辑框里允许中途是半截数字，落盘与发请求前才夹区间。 */
    fun setContextWindowTokens(value: String) {
        val parsed = value.filter { it.isDigit() }.take(7).toIntOrNull() ?: 0
        _draft.value = _draft.value.copy(
            contextWindowTokens = parsed.coerceIn(0, TranslateSettings.MAX_CONTEXT_WINDOW_TOKENS),
        )
        resetStatus()
    }

    /** 最大输出（token）：同上，输入中途不夹，使用时由 normalized() 收口。 */
    fun setMaxOutputTokens(value: String) {
        val parsed = value.filter { it.isDigit() }.take(7).toIntOrNull() ?: 0
        _draft.value = _draft.value.copy(
            maxOutputTokens = parsed.coerceIn(0, TranslateSettings.MAX_MAX_OUTPUT_TOKENS),
        )
        resetStatus()
    }

    fun saveAndTest() {
        // 空着或越界的 token 值在这里夹回区间，编辑框里不用替用户改数
        val settings = _draft.value.normalized()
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

        /** 风格要求上限：够写清楚语气、称呼与术语口径，又不至于把正文贴进来。 */
        const val MAX_STYLE_PROMPT_LENGTH = 500
    }
}
