package com.Yunmeng.love.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.theme.AppearanceSettings
import com.Yunmeng.love.core.theme.ThemeMode
import com.Yunmeng.love.core.theme.ThemePreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 外观设置：主题模式与动态取色，写入后由 MainActivity 立即套用。 */
class AppearanceViewModel(
    private val preferences: ThemePreferences,
) : ViewModel() {

    val settings: StateFlow<AppearanceSettings> = preferences.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppearanceSettings.Default,
    )

    fun setMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setMode(mode) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColorEnabled(enabled) }
    }
}
