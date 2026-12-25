package com.Yunmeng.love.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.core.editor.EditorTextColor
import com.Yunmeng.love.core.reader.ReaderPreferences
import com.Yunmeng.love.core.reader.ReaderStyle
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

    /** 写作台排版，用于在全局字体卡片里回显当前字号与正文颜色。 */
    val editorStyle: StateFlow<EditorStyle> = editorPreferences.style
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditorStyle())

    /** 阅读页排版，同上。 */
    val readerStyle: StateFlow<ReaderStyle> = readerPreferences.style
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReaderStyle())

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

    /** 全局字号：写作台与阅读页共用同一个值。 */
    fun setGlobalFontSize(sp: Int) {
        viewModelScope.launch {
            editorPreferences.setFontSize(sp)
            readerPreferences.setFontSize(sp)
        }
    }

    /** 全局字体颜色：写作台切到自定义档位，阅读页记同一个自定义色。 */
    fun setGlobalFontColor(argb: Int) {
        viewModelScope.launch {
            editorPreferences.setTextCustomColor(argb)
            readerPreferences.setFontColor(argb)
        }
    }

    /** 全局字体颜色恢复跟随主题。 */
    fun resetGlobalFontColor() {
        viewModelScope.launch {
            editorPreferences.setTextColor(EditorTextColor.Theme)
            readerPreferences.setFontColor(ReaderStyle.COLOR_FOLLOW_THEME)
        }
    }
}
