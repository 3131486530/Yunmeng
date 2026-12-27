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
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.Yunmeng.love.feature.editor.EditorTooltip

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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveMenuSheet(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        if (title != null) {
            ExpressiveSheetHeader(title = title, onClose = onDismissRequest)
        }
        ExpressiveSheetStack(content = content)
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun ExpressiveMenuPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ExpressiveMenuSheet(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        content = content,
    )
}


/**
 * 菜单分组容器：组自身负责圆角与容器色，并裁切组内内容。
 * 组内菜单项是直角矩形、与组同宽，因此点击涟漪会铺满整块，
 * 底边与左右角都由组容器统一裁出，不会出现一小片未被覆盖的区域。
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ExpressiveMenuGroup(
    shapes: MenuGroupShapes,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 底部面板内不再叠加带圆角、色调抬升与阴影的卡片容器：
    // 组与组之间只保留标准组间距，点击反馈仍由菜单项整行铺满整块。
    Column(modifier = modifier.fillMaxWidth(), content = content)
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
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    ExpressiveMenuItem(
        onClick = { onCheckedChange(!checked) },
        text = text,
        shape = shape,
        modifier = modifier,
        leadingIcon = leadingIcon,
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

/* 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。 */
@Composable
fun expressiveMenuPanelMaxHeight(): Dp {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    return (screenHeightDp * MenuPanelHeightFraction).coerceAtLeast(MenuPanelMinHeightDp).dp
}

/**
 * 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。
 * 内容较多时由调用方决定滚动方式：纯列表用 LazyColumn，普通内容用 [ExpressiveMenuPanelScrollColumn]。
 */
@Composable
fun ExpressiveMenuPanel(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ExpressiveMenuSheet(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        content = content,
    )
}


/** 面板内可滚动内容区：高度受限，内容超出时在面板内部滚动。 */
@Composable
fun ExpressiveMenuPanelScrollColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 限高与滚动统一由外层 ExpressiveSheetStack 承担，这里只负责纵向排列，
    // 避免滚动容器套滚动容器造成的限高叠加与手势归属不清。
    Column(modifier = modifier.fillMaxWidth(), content = content)
}


/** 面板标题行：面板顶部的小标题与关闭入口。 */
@Composable
fun ExpressiveMenuPanelHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 面板标题统一走 ExpressiveSheetHeader，与筛选面板、确认面板保持同一层级与留白。
    ExpressiveSheetHeader(
        title = title,
        modifier = modifier,
        onClose = onClose,
        startPadding = 4.dp,
        topPadding = 0.dp,
        bottomPadding = 8.dp,
    )
}


/**
 * 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。
 * 仍然是浮层——独立窗口、圆角阴影、点击外部关闭，既不从底部滑出，也不是 AlertDialog。
 */
@Composable
fun ExpressiveFloatingPanel(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ExpressiveMenuSheet(
        expanded = visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        content = content,
    )
}


private val ExpressiveFloatingPanelCorner = 28.dp

private const val MenuPanelHorizontalMargin = 12
private const val MenuPanelMinWidth = 240
private const val MenuPanelHeightFraction = 0.68f
private const val MenuPanelMinHeightDp = 260f

/**
 * 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。
 * 不再使用系统对话框的居中模态框。键盘弹出时贴顶展开，保证输入框不被遮挡。
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ExpressiveFloatingDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    ExpressiveBottomSheetDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        title = title,
        text = text,
    )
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
 * 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。
 */
@Composable
fun ExpressiveTopMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ExpressiveMenuSheet(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        content = content,
    )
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
    ExpressiveMenuSheet(
        expanded = visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        content = content,
    )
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
    imageVector: ImageVector = Icons.Filled.Category,
) {
    // 长按显示图标名，短按执行
    EditorTooltip(contentDescription.orEmpty()) {
        IconButton(
            onClick = onClick,
            modifier = modifier.size(ExpressiveTopBarHeight - 4.dp),
        ) {
            Icon(
                imageVector = imageVector,
                contentDescription = contentDescription,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
