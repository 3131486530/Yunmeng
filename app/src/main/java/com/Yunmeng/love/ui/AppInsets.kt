package com.Yunmeng.love.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 应用内统一使用的状态栏占位高度。
 *
 * 「隐藏手机状态栏」只把时间、网络、Wi-Fi、电量这些图标隐掉，那一条的高度照旧保留：
 * 系统把状态栏藏起来以后 WindowInsets.statusBars 会归零，页面要是跟着让位就会整体上移，
 * 顶栏贴到屏幕最上沿、状态栏那层同色块也一起消失，顶栏的阴影就露在屏幕顶上。
 *
 * 根组合按「普通 insets → ignoringVisibility insets → 系统资源 status_bar_height」取最大，
 * 图标显隐前后布局完全一致。
 */
internal val LocalStatusBarHeight = compositionLocalOf { 0.dp }

/**
 * 页面顶边要让给状态栏的高度。
 *
 * 取值先看根组合下发的固定高度（隐藏状态栏时 insets 会是 0，只有它还留着真实高度），
 * 再与当前实测 insets 取大的一个：没有被根组合包住的复用场景（例如词库编辑器里复用编辑器页）
 * 也能拿到正确的让位高度。
 */
@Composable
internal fun statusBarKeepHeight(): Dp {
    val measured = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // 状态栏藏起来以后普通 insets 归零，ignoringVisibility 那个还留着真实高度
    val ignoring = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    return maxOf(measured, ignoring, LocalStatusBarHeight.current)
}