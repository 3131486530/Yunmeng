package com.Yunmeng.love.feature.editor

/**
 * 快捷功能栏配置面板与正文自绘光标。
 */

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.Yunmeng.love.R
import com.Yunmeng.love.core.editor.EditorDialogueColor
import com.Yunmeng.love.core.editor.EditorDisplayLayoutCache
import com.Yunmeng.love.core.editor.EditorDisplayTransformation
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.editor.EditorFontOption
import com.Yunmeng.love.core.editor.EditorLineRuleColor
import com.Yunmeng.love.core.editor.EditorLineRuleStyle
import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.editor.EditorQuickAction
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.core.editor.EditorTextAlign
import com.Yunmeng.love.core.editor.EditorTextColor
import com.Yunmeng.love.core.editor.FindMatches
import com.Yunmeng.love.core.editor.ParagraphFormatPreferences
import com.Yunmeng.love.core.editor.ParagraphFormatSettings
import com.Yunmeng.love.ui.ExpressiveMenuSheet

import java.io.File

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 快捷功能栏配置面板。
 *
 * 左到右的顺序就是功能栏的显示顺序：已启用的项可以上移、下移、移除，
 * 未启用的项点一下加到末尾。全部操作即时生效并立即持久化。
 */
@Composable
internal fun EditorQuickActionsSheet(
    expanded: Boolean,
    selected: List<EditorQuickAction>,
    onToggle: (EditorQuickAction, Boolean) -> Unit,
    onMove: (EditorQuickAction, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedKeys = selected.map { it.key }.toSet()
    val available = EditorQuickAction.entries.filter { it.key !in selectedKeys }
    ExpressiveMenuSheet(
        expanded = expanded,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.editor_quick_configure),
    ) {
        PanelSectionTitle(stringResource(R.string.editor_quick_configure_hint))
        selected.forEachIndexed { index, action ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            ) {
                Icon(
                    imageVector = action.icon(),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(action.labelRes()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { onMove(action, -1) },
                    enabled = index > 0,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.editor_quick_move_left),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { onMove(action, 1) },
                    enabled = index < selected.lastIndex,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.editor_quick_move_right),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { onToggle(action, false) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.editor_quick_remove),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        PanelSectionTitle(stringResource(R.string.editor_quick_available_section))
        if (available.isEmpty()) {
            Text(
                text = stringResource(R.string.editor_quick_all_added),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            )
        } else {
            available.forEach { action ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                        .clickable { onToggle(action, true) }
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = action.icon(),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(action.labelRes()),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.editor_quick_add),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.editor_quick_configure_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 自绘光标的宽度，两像素宽与系统光标观感一致。 */
private val CARET_BAR_WIDTH = 2.dp

/**
 * 自绘录入光标。
 *
 * BasicTextField 自带光标的高度直接取行高，行高倍数一调大，光标就比字高出一大截，
 * 只改 TextStyle 的 includeFontPadding 与 LineHeightStyle 完全管不到它。
 * 这里把原生光标设成透明，按文字布局自己画一根高度贴合字号的光标：
 * 垂直方向在当前行居中，水平取文字布局给出的插入点；段间空行属于显示层插入，
 * 位置统一走 [EditorDisplayTransformation.displayOffset] 换算，避免上下错行。
 */
@Composable
internal fun EditorCaret(
    layoutState: State<TextLayoutResult?>,
    caretOffset: () -> Int,
    sourceText: () -> CharSequence,
    indentChars: Int = 0,
    autoBlankLine: Boolean = false,
    layoutCache: EditorDisplayLayoutCache? = null,
    scrollState: ScrollState,
    color: Color,
    caretHeight: Dp,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val transition = rememberInfiniteTransition(label = "caret")
    val blinkAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 560, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "caretAlpha",
    )
    // 光标位置换算要整篇扫一遍找段间空行与缩进点，原来写在 Canvas 绘制块里，
    // 光标闪烁动画每帧都会触发重绘，等于每秒六十次整篇扫描，长章节里光标输入会明显发涩。
    // 这里把它提到绘制块外，只在正文或光标位置变化时重算，闪烁只改透明度。
    //
    // 正文与光标改为在光标图层内部读取：原来由编辑器整屏把 textState.text 与 selection.end
    // 当作参数算好再传进来，等于每敲一个字都让整屏订阅正文变化、连带顶栏底栏一起重组；
    // 现在读取点收在这一层，重组范围只到光标自己，父级不再跟着正文刷新。
    val caretPosition = caretOffset()
    val source = sourceText()
    // 段首缩进与自动空一行都关掉时，显示文本与正文逐字相同，源坐标就是显示坐标：
    // 整篇扫描、四个坐标数组、二分换算全都省掉，纯写字场景按键只剩一次取光标位置。
    val displayOffset = if (indentChars <= 0 && !autoBlankLine) {
        caretPosition
    } else {
        // 插入点布局只跟正文与缩进设置有关，先单独缓存一层：
        // 点击定位、方向键移动光标时正文没变，这一层直接命中，不必再整篇扫一遍重新找空行与缩进点。
        // 打字时正文变了，但显示变换刚为同一段正文扫过一次，优先复用它那份插入点表。
        val displayLayout = remember(source, indentChars, autoBlankLine) {
            layoutCache?.layoutFor(source, indentChars, autoBlankLine)
                ?: EditorDisplayTransformation.displayLayoutOf(
                    source = source,
                    indentChars = indentChars,
                    autoBlankLine = autoBlankLine,
                )
        }
        // 光标在布局里的位置单独一层缓存：光标一动只重算这一步换算，四个位置数组不再重建。
        remember(displayLayout, caretPosition) {
            displayLayout.caretMap(caretPosition)
        }
    }
    Canvas(modifier.clipToBounds()) {
        val layout = layoutState.value ?: return@Canvas
        val maxOffset = layout.layoutInput.text.length
        val caretRect = layout.getCursorRect(displayOffset.coerceIn(0, maxOffset))
        val barHeight = caretHeight.toPx()
        val centerY = caretRect.center.y - scrollState.value
        val top = centerY - barHeight / 2f
        if (top + barHeight < 0f || top > size.height) return@Canvas
        val barWidth = CARET_BAR_WIDTH.toPx()
        drawRoundRect(
            color = color.copy(alpha = color.alpha * blinkAlpha),
            topLeft = Offset(caretRect.left, top),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(barWidth / 2f),
        )
    }
}
