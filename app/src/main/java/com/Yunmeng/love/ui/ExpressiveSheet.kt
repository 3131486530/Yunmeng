package com.Yunmeng.love.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider

/**
 * 底部面板默认状态：只开放 Hidden 与 Expanded 两档，
 * 打开即全展开，避免先停在部分展开位置。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberExpressiveSheetState(): SheetState = rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
)

/**
 * Material3 Expressive 底部面板：顶部 28dp 大圆角、surfaceContainerLow 容器色、
 * 居中胶囊拖柄，全站 ModalBottomSheet 统一走这里。
 *
 * 状态用最新版 [rememberBottomSheetState]；默认值在函数体内计算，
 * 这样调用方无需为实验 API 单独 opt-in。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = sheetState ?: rememberExpressiveSheetState()
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = state,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
                )
            }
        },
        content = { Column(modifier = Modifier.fillMaxWidth()) { content() } },
    )
}

/**
 * 分类筛选底部面板：标题固定在上方，选项区可滚动。
 * visible 为 false 时不组合任何内容，重新打开时由底部面板自身的动画重新展开。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveFilterSheet(
    visible: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = sheetState ?: rememberExpressiveSheetState()
    if (!visible) {
        return
    }
    val maxContentHeight = (LocalConfiguration.current.screenHeightDp * 0.62f).dp
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = state,
    ) {
        ExpressiveSheetHeader(title = title, onClose = onDismissRequest)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxContentHeight)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
    }
}

/**
 * 底部面板内的内容栈：整块限高可滚动，块与块之间使用标准组间距。
 * 菜单、顶栏面板等浮层转为底部面板后共用这一层布局。
 */
@Composable
fun ExpressiveSheetStack(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.7f).dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(MenuDefaults.GroupSpacing),
        content = content,
    )
}

/**
 * 动作型底部面板：图标 + 标题 + 可滚动正文 + 底部右对齐按钮。
 * 全站确认、输入、列表类弹窗统一走这里；输入内容由 imePadding 避让键盘。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveBottomSheetDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    val maxBodyHeight = (LocalConfiguration.current.screenHeightDp * 0.58f).dp
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier.imePadding(),
        containerColor = containerColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 20.dp),
        ) {
            icon?.let { iconContent ->
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.secondary) {
                    Box(modifier = Modifier.padding(bottom = 16.dp)) { iconContent() }
                }
            }
            title?.let { titleContent ->
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    ProvideTextStyle(value = MaterialTheme.typography.headlineSmall) {
                        titleContent()
                    }
                }
            }
            text?.let { textContent ->
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                    ProvideTextStyle(value = MaterialTheme.typography.bodyMedium) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = maxBodyHeight)
                                .verticalScroll(rememberScrollState()),
                        ) { textContent() }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}
