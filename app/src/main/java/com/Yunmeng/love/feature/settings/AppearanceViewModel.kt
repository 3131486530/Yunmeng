package com.Yunmeng.love.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.Yunmeng.love.core.theme.AppearanceSettings
import com.Yunmeng.love.core.theme.ThemeMode
import com.Yunmeng.love.core.theme.ThemePalette
import com.Yunmeng.love.core.theme.ThemePreferences

import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppearanceViewModel(
    private val preferences: ThemePreferences,
) : ViewModel() {

    val settings: StateFlow<AppearanceSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppearanceSettings.Default)

    fun setMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setMode(mode) }
    }

    fun setPalette(palette: ThemePalette) {
        viewModelScope.launch { preferences.setPalette(palette) }
    }

    /**
     * 全局字体：只写主题偏好，通过 [com.Yunmeng.love.ui.theme.YunmengTheme] 落到界面排版上，
     * 影响除写作台正文、章节标题与阅读页正文以外的所有文字。
     * 这三处字体各自在排版偏好里独立设置，这里不碰，避免全局设置把正文覆盖掉。
     */
    fun setGlobalFont(fontId: String) {
        viewModelScope.launch { preferences.setFontId(fontId) }
    }
}
