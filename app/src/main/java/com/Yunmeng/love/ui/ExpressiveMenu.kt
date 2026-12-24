package com.Yunmeng.love.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuGroupShapes
import androidx.compose.material3.MenuItemShapes
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars

/**
 * 菜单项形状：组内项一律为直角矩形，圆角只由所属分组容器裁切，
 * 这样点击涟漪可铺满整行整块，底部与左右圆角处不会留下未覆盖的白边。
 * 保留 index / count 参数以兼容各调用点。
 */
@Composable
fun ExpressiveMenuItemShape(index: Int, count: Int): Shape = RectangleShape

/** Expressive 菜单组之间的标准间距。 */
@Composable
fun ExpressiveMenuGroupGap() {
    Spacer(modifier = Modifier.height(MenuDefaults.GroupSpacing))
}

/**
 * Expressive 菜单面板：宽度铺满屏幕（左右各留 12dp），上下不再留空白填充，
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
        modifier = modifier.widthIn(min = MenuPanelMinWidth.dp, max = maxPanelWidth.dp),
        content = content,
    )
}

/**
 * 菜单分组容器：组自身负责圆角与容器色，并裁切组内内容。
 * 组内菜单项是直角矩形、与组同宽，因此点击涟漪会铺满整块，
 * 底边与左右角都由组容器统一裁出，不会出现一小片未被覆盖的区域。
 */
@Composable
fun ExpressiveMenuGroup(
    shapes: MenuGroupShapes,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shapes.shape,
        color = MenuDefaults.groupStandardContainerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = MenuDefaults.TonalElevation,
        shadowElevation = MenuDefaults.ShadowElevation,
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * Expressive 菜单项：整行撑满所在块，点击（涟漪与指示）覆盖整行全部区域，
 * 左右无额外内缩；文本区固定占满中间，勾选/开关等状态通过尾部槽位展示，避免文字位移。
 * 项自身固定为直角矩形，圆角由 [ExpressiveMenuGroup] 裁切，保证涟漪铺满整块到底边与两角。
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
        shape = RectangleShape,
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

/** 功能开关菜单项：与同组功能项并排放在一个块内（不单独成块），尾部用 Switch 表示状态，点击整行即可切换。 */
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

/** 悬浮面板的最大高度：屏幕高度的 68%，最小 260dp，保证面板不会铺满整屏。 */
@Composable
fun expressiveMenuPanelMaxHeight(): Dp {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    return (screenHeightDp * MenuPanelHeightFraction).coerceAtLeast(MenuPanelMinHeightDp).dp
}

/**
 * 悬浮面板外壳：与「更多」按钮、长按条目弹出的菜单是同一种浮层（DropdownMenuPopup + 圆角容器），
 * 面板锚定在触发它的按钮或条目上，不再从屏幕底部滑出。
 * 内容较多时由调用方决定滚动方式：纯列表用 LazyColumn，普通内容用 [ExpressiveMenuPanelScrollColumn]。
 */
@Composable
fun ExpressiveMenuPanel(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ExpressiveMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1), content = content)
    }
}

/** 面板内可滚动内容区：高度受限，内容超出时在面板内部滚动。 */
@Composable
fun ExpressiveMenuPanelScrollColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = expressiveMenuPanelMaxHeight())
            .verticalScroll(rememberScrollState()),
        content = content,
    )
}

/** 面板标题行：面板顶部的小标题与关闭入口。 */
@Composable
fun ExpressiveMenuPanelHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f, fill = false),
        )
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 居中悬浮面板：触发控件位于屏幕边缘（如顶部工具栏）时使用。
 * 仍然是浮层——独立窗口、圆角阴影、点击外部关闭，既不从底部滑出，也不是 AlertDialog。
 */
@Composable
fun ExpressiveFloatingPanel(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!visible) return
    val configuration = LocalConfiguration.current
    val maxWidthDp = minOf((configuration.screenWidthDp - 32).coerceAtLeast(MenuPanelMinWidth), 420)
    val maxHeightDp = maxOf(
        (configuration.screenHeightDp * MenuPanelHeightFraction).toInt(),
        MenuPanelMinHeightDp.toInt(),
    )
    Popup(
        alignment = Alignment.Center,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = modifier
                .widthIn(min = MenuPanelMinWidth.dp, max = maxWidthDp.dp)
                .heightIn(max = maxHeightDp.dp),
            shape = RoundedCornerShape(ExpressiveFloatingPanelCorner),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = MenuDefaults.TonalElevation,
            shadowElevation = MenuDefaults.ShadowElevation,
        ) {
            Column(content = content)
        }
    }
}

private val ExpressiveFloatingPanelCorner = 28.dp

private const val MenuPanelHorizontalMargin = 12
private const val MenuPanelMinWidth = 240
private const val MenuPanelHeightFraction = 0.68f
private const val MenuPanelMinHeightDp = 260f

/**
 * 居中悬浮输入面板：标题 + 可滚动正文 + 底部右对齐操作。
 * 与「更多」「长按条目」同属浮层形态：独立窗口、圆角阴影、点击外部或取消收起，
 * 不再使用系统对话框的居中模态框。键盘弹出时贴顶展开，保证输入框不被遮挡。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpressiveFloatingDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    val configuration = LocalConfiguration.current
    val maxWidthDp = minOf((configuration.screenWidthDp - 32).coerceAtLeast(MenuPanelMinWidth), 420)
    val maxHeightDp = maxOf(
        (configuration.screenHeightDp * MenuPanelHeightFraction).toInt(),
        MenuPanelMinHeightDp.toInt(),
    )
    val imeVisible = WindowInsets.isImeVisible
    Popup(
        alignment = if (imeVisible) Alignment.TopCenter else Alignment.Center,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = modifier
                .widthIn(min = MenuPanelMinWidth.dp, max = maxWidthDp.dp)
                .heightIn(max = maxHeightDp.dp)
                .then(if (imeVisible) Modifier.statusBarsPadding() else Modifier),
            shape = RoundedCornerShape(ExpressiveFloatingPanelCorner),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = MenuDefaults.TonalElevation,
            shadowElevation = MenuDefaults.ShadowElevation,
        ) {
            Column {
                Column(
                    modifier = Modifier
                        .heightIn(max = (maxHeightDp - 96).coerceAtLeast(160).dp)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp),
                ) {
                    if (title != null) {
                        ProvideTextStyle(
                            value = MaterialTheme.typography.headlineSmall.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        ) { title() }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (text != null) {
                        ProvideTextStyle(
                            value = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        ) { text() }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

/**
 * 顶部工具栏高度：标题行 34dp 与上下各 2dp 内边距，与 KakuyomuCompactTopBar 的标题行一致。
 * 顶栏下沿浮层以此为起点向下展开。
 */
val ExpressiveTopBarHeight = 38.dp

/** 顶栏下沿浮层的起始位置：状态栏高度 + 工具栏高度 + 6dp 间隙。 */
@Composable
internal fun expressiveTopPopoverOffset(): Dp {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return statusBarTop + ExpressiveTopBarHeight + 6.dp
}

/** 顶栏下沿浮层的最大高度：屏幕高度减去起始位置与底部留白后的剩余空间。 */
@Composable
internal fun expressiveTopPopoverMaxHeight(): Dp {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    return (screenHeightDp.dp - expressiveTopPopoverOffset() - 24.dp).coerceAtLeast(200.dp)
}

/**
 * 顶栏下沿菜单：弹出的菜单顶端贴在顶部工具栏下面，整条向下展开。
 * 用于顶栏按钮触发的「更多」等菜单——锚定顶栏按钮会被屏幕边界夹住并盖住工具栏。
 */
@Composable
fun ExpressiveTopMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    val configuration = LocalConfiguration.current
    val maxWidthDp = (configuration.screenWidthDp - MenuPanelHorizontalMargin * 2).coerceAtLeast(MenuPanelMinWidth)
    Popup(
        alignment = Alignment.TopCenter,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            modifier = modifier
                .padding(top = expressiveTopPopoverOffset(), start = MenuPanelHorizontalMargin.dp, end = MenuPanelHorizontalMargin.dp)
                .widthIn(min = MenuPanelMinWidth.dp, max = maxWidthDp.dp)
                .heightIn(max = expressiveTopPopoverMaxHeight())
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MenuDefaults.GroupSpacing),
            content = content,
        )
    }
}

/**
 * 顶栏下沿面板：自带圆角容器的浮层，顶端同样贴在顶部工具栏下面。
 * 用于资料较多的面板（如编辑器排版），与 [ExpressiveTopMenu] 只差一层容器。
 */
@Composable
fun ExpressiveTopPanel(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!visible) return
    val configuration = LocalConfiguration.current
    val maxWidthDp = minOf((configuration.screenWidthDp - 32).coerceAtLeast(MenuPanelMinWidth), 420)
    Popup(
        alignment = Alignment.TopCenter,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = modifier
                .padding(top = expressiveTopPopoverOffset())
                .widthIn(min = MenuPanelMinWidth.dp, max = maxWidthDp.dp)
                .heightIn(max = expressiveTopPopoverMaxHeight()),
            shape = RoundedCornerShape(ExpressiveFloatingPanelCorner),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = MenuDefaults.TonalElevation,
            shadowElevation = MenuDefaults.ShadowElevation,
        ) {
            Column(content = content)
        }
    }
}

/**
 * 顶栏筛选按钮：点击后在顶部工具栏下方展开分类/筛选弹窗。
 * 尺寸与顶栏其它图标一致，有生效中的筛选时用主色提示。
 */
@Composable
fun ExpressiveFilterIconButton(
    onClick: () -> Unit,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(ExpressiveTopBarHeight - 4.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.FilterList,
            contentDescription = contentDescription,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
