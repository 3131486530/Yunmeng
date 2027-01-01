package com.Yunmeng.love.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * 底栏自身的高度（不含系统导航条那一截）。
 *
 * 根页面自己按这个常量给底部让位，导航容器不去读「底栏在不在」，
 * 这样底栏随路由出现或消失时，页面的底边不会跟着抽一下。
 */
internal val CompactBottomBarHeight = 60.dp

/**
 * 紧凑底部导航栏。
 *
 * 复刻旧版 _CompactBottomBar 的形态：
 * - 高度固定 60dp，背景取 surface，无胶囊选中指示；
 * - 每项为图标 24dp + 4dp 间距 + 文字；
 * - 选中项使用主色，未选中项使用 onSurfaceVariant；
 * - 点击不播放水波纹，避免矩形按压动效。
 */
@Composable
fun CompactBottomBar(
    currentBaseRoute: String?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(CompactBottomBarHeight)) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = currentBaseRoute == destination.route
                val color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                val interactionSource = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelect(destination) },
                        ),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = color,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(destination.labelResId),
                        style = MaterialTheme.typography.labelMedium,
                        color = color,
                    )
                }
            }
        }
    }
}