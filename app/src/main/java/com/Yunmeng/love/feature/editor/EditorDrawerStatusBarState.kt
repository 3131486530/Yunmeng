package com.Yunmeng.love.feature.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * 目录侧滑栏在状态栏那一条上的覆盖进度。
 *
 * 编辑器页面落在根 Scaffold 的内容区里，顶边已经让位给状态栏，抽屉自己画不到状态栏那一条；
 * 根层统一涂状态栏色的那一块又画在页面之上，抽屉的右缘阴影到那里就断了。
 * 所以抽屉把面板宽度和开合进度放到这里，由根层按同样的宽度、同样的阴影把状态栏那一条
 * 画成抽屉面板，阴影从状态栏一路连到面板底部。
 */
object EditorDrawerStatusBarState {

    /** 抽屉面板宽度（px）；不在编辑器页或抽屉未测量时为 0。 */
    var panelWidthPx by mutableIntStateOf(0)

    /** 开合进度：0 = 完全收起，1 = 完全打开。 */
    var progress by mutableFloatStateOf(0f)
}
