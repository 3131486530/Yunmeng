package com.Yunmeng.love.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

/**
 * Material3 Expressive 菜单项圆角：组内首项取上圆角、末项取下圆角、中间项取中段形状，
 * 单项菜单取独立圆角，使同一 [androidx.compose.material3.DropdownMenuGroup] 内的项拼成一块连续面板。
 */
@Composable
fun ExpressiveMenuItemShape(index: Int, count: Int): Shape = when {
    count <= 1 -> MenuDefaults.standaloneItemShape
    index <= 0 -> MenuDefaults.leadingItemShape
    index >= count - 1 -> MenuDefaults.trailingItemShape
    else -> MenuDefaults.middleItemShape
}

/** Expressive 菜单组之间的标准间距。 */
@Composable
fun ExpressiveMenuGroupGap() {
    Spacer(modifier = Modifier.height(MenuDefaults.GroupSpacing))
}
