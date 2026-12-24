package com.Yunmeng.love.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.update.UpdateChecker
import com.Yunmeng.love.core.update.UpdateInstaller
import com.Yunmeng.love.core.update.UpdateResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(
    updateChecker: UpdateChecker = UpdateChecker(),
    private val updateInstaller: UpdateInstaller,
    private val currentVersionName: String,
) : ViewModel() {

    private val checker: UpdateChecker = updateChecker

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState

    private val _downloadState = MutableStateFlow<DownloadUiState>(DownloadUiState.Idle)
    val downloadState: StateFlow<DownloadUiState> = _downloadState

    fun checkForUpdate() {
        if (_updateState.value is UpdateUiState.Checking) return
        _updateState.value = UpdateUiState.Checking
        viewModelScope.launch {
            _updateState.value = when (val result = checker.checkLatest(currentVersionName)) {
                is UpdateResult.Available -> UpdateUiState.Available(
                    versionName = result.versionName,
                    downloadUrl = result.downloadUrl,
                )

                is UpdateResult.UpToDate -> UpdateUiState.UpToDate(result.versionName)
                is UpdateResult.Failed -> UpdateUiState.Failed(result.reason)
            }
        }
    }

    fun downloadAndInstall() {
        val available = _updateState.value as? UpdateUiState.Available ?: return
        if (_downloadState.value is DownloadUiState.Downloading) return
        _downloadState.value = DownloadUiState.Downloading(0)
        viewModelScope.launch {
            val fileName = available.downloadUrl.substringAfterLast('/').ifBlank { "update.apk" }
            // 已有同版本安装包直接复用；顺手清理旧版本安装包，避免重复下载与堆积垃圾。
            val cached = updateInstaller.cachedApk(fileName)
            updateInstaller.clearStaleApks(keep = cached)
            val result = if (cached != null) {
                _downloadState.value = DownloadUiState.Downloading(100)
                Result.success(cached)
            } else {
                updateInstaller.download(
                    url = available.downloadUrl,
                    fileName = fileName,
                    onProgress = { percent ->
                        _downloadState.value = DownloadUiState.Downloading(percent)
                    },
                )
            }
            result
                .onSuccess { apk ->
                    if (!updateInstaller.canInstallPackages()) {
                        _downloadState.value = DownloadUiState.NeedPermission
                        updateInstaller.openInstallPermissionSettings()
                        return@onSuccess
                    }
                    updateInstaller.install(apk)
                        .onSuccess { _downloadState.value = DownloadUiState.Ready }
                        .onFailure { error ->
                            _downloadState.value =
                                DownloadUiState.Failed(error.message ?: "install failed")
                        }
                }
                .onFailure { error ->
                    _downloadState.value = DownloadUiState.Failed(error.message ?: "download failed")
                }
        }
    }
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState

    data object Checking : UpdateUiState

    data class Available(val versionName: String, val downloadUrl: String) : UpdateUiState

    data class UpToDate(val versionName: String) : UpdateUiState

    data class Failed(val reason: String) : UpdateUiState
}

sealed interface DownloadUiState {
    data object Idle : DownloadUiState

    data class Downloading(val percent: Int) : DownloadUiState

    data object NeedPermission : DownloadUiState

    data object Ready : DownloadUiState

    data class Failed(val reason: String) : DownloadUiState
}
