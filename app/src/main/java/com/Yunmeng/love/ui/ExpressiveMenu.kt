package com.Yunmeng.love.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuGroupShapes
import androidx.compose.material3.MenuItemShapes
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

/**
 * Material3 Expressive 菜单项圆角：组内首项取上圆角、末项取下圆角、中间项取中段形状，
 * 单项菜单取独立圆角，使同一组的项拼成一块连续面板。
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

/**
 * Expressive 菜单面板：宽度铺满屏幕（左右各留 12dp），
 * 使组与组内的菜单项都撑满整块区域，点击反馈覆盖所在块的全部范围而不是只有文字附近。
 */
@Composable
fun ExpressiveMenuPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val maxPanelWidth = (screenWidthDp - MenuPanelHorizontalMargin * 2).coerceAtLeast(MenuPanelMinWidth)
    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier
            .widthIn(min = MenuPanelMinWidth.dp, max = maxPanelWidth.dp)
            .padding(vertical = 8.dp),
        content = content,
    )
}

/** 菜单分组容器：组内零内缩，菜单项与组同宽，点击反馈铺满整个块。 */
@Composable
fun ExpressiveMenuGroup(
    shapes: MenuGroupShapes,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenuGroup(
        shapes = shapes,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp),
        content = content,
    )
}

/**
 * Expressive 菜单项：整行撑满所在块，点击（涟漪与指示）覆盖整行全部区域，
 * 左右无额外内缩；文本区固定占满中间，勾选/开关等状态通过尾部槽位展示，避免文字位移。
 */
@Composable
fun ExpressiveMenuItem(
    onClick: () -> Unit,
    text: @Composable () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    containerColor: Color = Color.Transparent,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leadingIcon?.let { icon -> Box(contentAlignment = Alignment.Center) { icon() } }
            Box(modifier = Modifier.weight(1f)) {
                ProvideTextStyle(value = MaterialTheme.typography.labelLarge) { text() }
            }
            trailingContent?.let { trailing -> Box(contentAlignment = Alignment.Center) { trailing() } }
        }
    }
}

/** 可单选的菜单项：选中态用尾部勾选与高亮容器色表示，文本位置不随选中变化。 */
@Composable
fun ExpressiveMenuSelectableItem(
    selected: Boolean,
    onClick: () -> Unit,
    text: @Composable () -> Unit,
    shapes: MenuItemShapes,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    ExpressiveMenuItem(
        onClick = onClick,
        text = text,
        shape = if (selected) shapes.selectedShape else shapes.shape,
        modifier = modifier,
        leadingIcon = leadingIcon,
        trailingContent = if (selected) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            null
        },
        enabled = enabled,
        containerColor = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
    )
}

/** 功能开关菜单项：独占一个分组块，尾部用 Switch 表示开关状态，点击整行即可切换。 */
@Composable
fun ExpressiveMenuSwitchItem(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    text: @Composable () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    ExpressiveMenuItem(
        onClick = { onCheckedChange(!checked) },
        text = text,
        shape = shape,
        modifier = modifier,
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
            )
        },
        enabled = enabled,
    )
}

private const val MenuPanelHorizontalMargin = 12
private const val MenuPanelMinWidth = 240
