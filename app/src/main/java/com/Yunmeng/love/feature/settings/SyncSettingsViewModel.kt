package com.Yunmeng.love.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.sync.SyncEngine
import com.Yunmeng.love.core.sync.SyncPreferences
import com.Yunmeng.love.core.sync.SyncSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 云同步界面的运行状态。 */
sealed interface SyncStatus {
    data object Idle : SyncStatus
    data class Running(val label: String) : SyncStatus
    data class Done(val message: String) : SyncStatus
    data class Failed(val message: String) : SyncStatus
}

/**
 * 云同步设置与动作。
 *
 * 配置改动先留在 [draft] 里，点任意动作时才落盘，避免边输入边写 DataStore。
 */
class SyncSettingsViewModel(
    private val engine: SyncEngine,
    private val preferences: SyncPreferences,
    private val deviceName: String,
) : ViewModel() {

    private val _draft = MutableStateFlow(SyncSettings())
    val draft: StateFlow<SyncSettings> = _draft.asStateFlow()

    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    private val _lastSyncAt = MutableStateFlow(0L)
    val lastSyncAt: StateFlow<Long> = _lastSyncAt.asStateFlow()

    private val _lastSyncSummary = MutableStateFlow("")
    val lastSyncSummary: StateFlow<String> = _lastSyncSummary.asStateFlow()

    init {
        viewModelScope.launch {
            val stored = preferences.settings.first()
            _draft.value = stored
            _lastSyncAt.value = stored.lastSyncAt
            _lastSyncSummary.value = stored.lastSyncSummary
        }
    }

    fun setServerUrl(value: String) {
        _draft.value = _draft.value.copy(serverUrl = value)
    }

    fun setUsername(value: String) {
        _draft.value = _draft.value.copy(username = value)
    }

    fun setPassword(value: String) {
        _draft.value = _draft.value.copy(password = value)
    }

    fun setFileName(value: String) {
        _draft.value = _draft.value.copy(fileName = value)
    }

    fun testConnection() = launchAndRun("正在测试连接") {
        val config = _draft.value.toConfig()
        check(_draft.value.configured) { "请先填写服务器地址、账号与应用密码" }
        engine.testConnection(config).getOrThrow()
        "连接正常，远端目录可访问"
    }

    fun smartSync() = launchAndRun("正在双向同步") {
        val settings = _draft.value
        check(settings.configured) { "请先填写服务器地址、账号与应用密码" }
        val outcome = engine.syncBoth(settings.toConfig(), deviceName).getOrThrow()
        outcome.headline + "：" + outcome.detail
    }

    fun uploadLocal() = launchAndRun("正在上传本地数据") {
        val settings = _draft.value
        check(settings.configured) { "请先填写服务器地址、账号与应用密码" }
        val outcome = engine.uploadLocal(settings.toConfig(), deviceName).getOrThrow()
        outcome.headline + "：" + outcome.detail
    }

    fun downloadRemote() = launchAndRun("正在下载云端数据") {
        val settings = _draft.value
        check(settings.configured) { "请先填写服务器地址、账号与应用密码" }
        val outcome = engine.downloadRemote(settings.toConfig()).getOrThrow()
        outcome.headline + "：" + outcome.detail
    }

    private fun launchAndRun(label: String, block: suspend () -> String) {
        if (_status.value is SyncStatus.Running) return
        _status.value = SyncStatus.Running(label)
        viewModelScope.launch {
            val settings = _draft.value
            preferences.save(settings)
            runCatching { block() }
                .onSuccess { message ->
                    val now = System.currentTimeMillis()
                    preferences.recordSync(now, message)
                    _lastSyncAt.value = now
                    _lastSyncSummary.value = message
                    _status.value = SyncStatus.Done(message)
                }
                .onFailure { error ->
                    _status.value = SyncStatus.Failed(error.message ?: "同步失败，请检查网络与服务配置")
                }
        }
    }
}
