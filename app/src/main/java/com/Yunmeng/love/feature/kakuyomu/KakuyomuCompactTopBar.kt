package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.feature.editor.EditorIconButton
import androidx.compose.ui.res.stringResource
import com.Yunmeng.love.R

/**
 * 全站统一的紧凑自绘固定头：与底部 CompactBottomBar 使用同一套阴影与层次，
 * 标题行高度约 38dp，非滚动区域可通过 [content] 插槽整体纳入同一 Surface。
 *
 * @param onBack 为 null 时不显示返回按钮（根页面使用）
 * @param subtitle 可选的第二行小字说明
 * @param showQuotaChip 是否在标题行右侧显示翻译额度牌：书架、章节编辑器与阅读模式这些
 * 沉浸窗口里不看额度，用它们自己的动作按钮占满这一行。
 */
@Composable
internal fun KakuyomuCompactTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    actions: @Composable () -> Unit = {},
    showQuotaChip: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    // 状态栏区域与顶栏同色：顶栏自身绘制完成后，再用同色块向上覆盖状态栏那一段。
    // 同色块必须渲染在顶栏之后，否则顶栏 8dp 阴影向上溢出的一截会露在状态栏里，形成一道阴影线。
    // 同色块只做绘制位移（offset），不参与布局测量，页面位置不发生任何变化。
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onBack != null) {
                                                EditorIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            label = stringResource(R.string.action_back),
                            onClick = onBack,
                            buttonSize = 34.dp,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    // 最小高度 34dp 而非固定高度：普通图标按钮仍是 34dp，放 ButtonGroup（40dp）时自适应撑开，不裁切。
                    Box(
                        modifier = Modifier.heightIn(min = 34.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // 额度牌挂在全站统一头部上：翻得慢的时候能直接看到还剩几次、还要等几秒，
                            // 页面的 actions 仍排在其右侧，不改变原有按钮位置。
                            // 书架、章节编辑器与阅读模式传 showQuotaChip = false，这些页面不看额度。
                            if (showQuotaChip) {
                                TranslateQuotaChip(modifier = Modifier.padding(end = 6.dp))
                            }
                            actions()
                        }
                    }
                }
                content()
            }
        }
        if (statusBarTop > 0.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTop)
                    .offset(y = -statusBarTop)
                    .background(containerColor),
            )
        }
    }
}
