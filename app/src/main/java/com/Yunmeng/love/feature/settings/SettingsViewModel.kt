package com.Yunmeng.love.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.update.UpdateChecker
import com.Yunmeng.love.core.update.UpdateResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val updateChecker: UpdateChecker = UpdateChecker(),
    private val currentVersionName: String,
) : ViewModel() {

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState

    fun checkForUpdate() {
        if (_updateState.value is UpdateUiState.Checking) return
        _updateState.value = UpdateUiState.Checking
        viewModelScope.launch {
            _updateState.value = when (val result = updateChecker.checkLatest(currentVersionName)) {
                is UpdateResult.Available -> UpdateUiState.Available(
                    versionName = result.versionName,
                    downloadUrl = result.downloadUrl,
                )

                is UpdateResult.UpToDate -> UpdateUiState.UpToDate(result.versionName)
                is UpdateResult.Failed -> UpdateUiState.Failed(result.reason)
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