package com.Yunmeng.love.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.reader.ReaderPreferences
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
    private val editorPreferences: EditorPreferences,
    private val readerPreferences: ReaderPreferences,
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
     * 全局字体：同时写进主题、写作台排版与阅读页三份偏好，
     * 让写作与阅读两处正文跟着一起换，不必分别设置。
     */
    fun setGlobalFont(fontId: String) {
        viewModelScope.launch {
            preferences.setFontId(fontId)
            editorPreferences.setFontId(fontId)
            readerPreferences.setFontId(fontId)
        }
    }
}
