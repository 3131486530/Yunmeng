package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication

/**
 * 一次送翻多少条一屏内容。
 *
 * 整页几百条一起排队时，一分钟的额度会全花在开头那几项上，用户滑到底看到的一直是原文；
 * 改成只送当前一屏，滚一屏翻一屏，屏外的等滚到再发。
 */
internal const val TRANSLATE_WINDOW = 15

/** 列表当前停在第几项：跟随滚动更新，用来决定这一屏该翻哪几条。 */
@Composable
internal fun rememberListFirstVisibleIndex(state: LazyListState): Int {
    var index by remember(state) { mutableIntStateOf(0) }
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex }.collect { index = it }
    }
    return index
}

/** 网格（封面墙）当前停在第几项。 */
@Composable
internal fun rememberGridFirstVisibleIndex(state: LazyGridState): Int {
    var index by remember(state) { mutableIntStateOf(0) }
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex }.collect { index = it }
    }
    return index
}

/**
 * 列表当前可见项的 key：按真实可见的卡片收集这一屏要翻的条目。
 *
 * 拿项下标去切数据列表时，栏头、年份分组头、加载页脚这些非卡片项会让下标错位，
 * 换年份、换分栏后错位更明显，屏上的卡片就落不进窗口里；按 key 取就不会错。
 */
@Composable
internal fun rememberListVisibleKeys(state: LazyListState): List<String> {
    var keys by remember(state) { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
            .collect { keys = it }
    }
    return keys
}

/** 从首个可见项开始切一屏，屏外的条目这轮不排队。 */
internal fun <T> translateWindow(
    items: List<T>,
    firstVisible: Int,
    limit: Int = TRANSLATE_WINDOW,
): List<T> {
    if (items.isEmpty()) return emptyList()
    val start = firstVisible.coerceIn(0, items.size - 1)
    return items.subList(start, minOf(items.size, start + limit))
}

/**
 * 按月分组渲染的书籍化列表：先把 Lazy 项下标换算成作品下标再切一屏。
 *
 * 每个月分组的标题自己占一个 Lazy 项，直接拿项下标当作品下标会错位一截。
 */
internal fun publicationTranslateWindow(
    visible: List<KakuyomuPublication>,
    sections: List<PublicationSection>,
    firstVisible: Int,
): List<KakuyomuPublication> {
    if (visible.isEmpty()) return emptyList()
    var cursor = 0
    var start = 0
    for (section in sections) {
        cursor += 1
        if (cursor + section.items.size <= firstVisible) {
            cursor += section.items.size
            start += section.items.size
            continue
        }
        start += (firstVisible - cursor).coerceAtLeast(0)
        break
    }
    // 封面墙一屏三列，多带几条，滚半屏的时候不至于整屏都没轮到
    return translateWindow(visible, start, TRANSLATE_WINDOW + 6)
}
