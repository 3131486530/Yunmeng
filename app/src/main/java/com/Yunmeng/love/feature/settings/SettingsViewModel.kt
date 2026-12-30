package com.Yunmeng.love.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.update.UpdateChecker
import com.Yunmeng.love.core.update.UpdateInstaller
import com.Yunmeng.love.core.update.UpdateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
                    size = result.size,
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
            // cachedApk 会先核一遍包是否完好，坏包就地删掉，这里拿到的要么能用要么是 null。
            val cached = withContext(Dispatchers.IO) { updateInstaller.cachedApk(fileName) }
            withContext(Dispatchers.IO) { updateInstaller.clearStaleApks(keep = cached) }
            val result = if (cached != null) {
                _downloadState.value = DownloadUiState.Downloading(100)
                Result.success(cached)
            } else {
                val progress: (Int) -> Unit = { percent ->
                    _downloadState.value = DownloadUiState.Downloading(percent)
                }
                val viaProxy = updateInstaller.download(
                    url = available.downloadUrl,
                    fileName = fileName,
                    expectedSize = available.size,
                    onProgress = progress,
                )
                if (viaProxy.isSuccess) {
                    viaProxy
                } else {
                    // 加速代理丢包、截断时直连 github 再试一次；直连也失败就把代理那边的原因报出来
                    val direct = UpdateChecker.directDownloadUrl(available.downloadUrl)
                    if (direct.isBlank()) {
                        viaProxy
                    } else {
                        _downloadState.value = DownloadUiState.Downloading(0)
                        val viaDirect = updateInstaller.download(
                            url = direct,
                            fileName = fileName,
                            expectedSize = available.size,
                            onProgress = progress,
                        )
                        if (viaDirect.isSuccess) {
                            viaDirect
                        } else {
                            Result.failure(
                                viaProxy.exceptionOrNull() ?: IllegalStateException("下载失败"),
                            )
                        }
                    }
                }
            }
            val apk = result.getOrNull()
            if (apk == null) {
                // 坏包、半成品一律丢掉，下次点下载重新拉，不会拿同一份坏文件反复试
                updateInstaller.discard(fileName)
                _downloadState.value = DownloadUiState.Failed(
                    result.exceptionOrNull()?.message ?: "download failed",
                )
                return@launch
            }
            if (!updateInstaller.canInstallPackages()) {
                _downloadState.value = DownloadUiState.NeedPermission
                updateInstaller.openInstallPermissionSettings()
                return@launch
            }
            withContext(Dispatchers.IO) { updateInstaller.install(apk) }
                .onSuccess { _downloadState.value = DownloadUiState.Ready }
                .onFailure { error ->
                    _downloadState.value = DownloadUiState.Failed(error.message ?: "install failed")
                }
        }
    }
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState

    data object Checking : UpdateUiState

    data class Available(
        val versionName: String,
        val downloadUrl: String,
        /** 发布页资产字节数，0 表示未知：用来核对下载是否完整。 */
        val size: Long = 0L,
    ) : UpdateUiState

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
