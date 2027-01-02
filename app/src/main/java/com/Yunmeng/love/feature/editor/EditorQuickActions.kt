package com.Yunmeng.love.feature.editor

/**
 * 快捷功能栏配置面板与正文自绘光标。
 */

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

import kotlin.math.PI
import kotlin.math.cos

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
    /** 首行续接上一段：块首没有插入缩进，换算要跟显示变换用同一套计划。 */
    startsMidParagraph: Boolean = false,
    layoutCache: EditorDisplayLayoutCache? = null,
    scrollState: ScrollState,
    color: Color,
    caretHeight: Dp,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    // 光标闪烁原来是一条 60fps 的无限动画：正文旁边这一层每秒重绘六十次，
    // 打字时它和输入法、文本排版一起抢同一份帧预算，长章里就是字跟手慢、光标发涩。
    // 5.13.149 改成「打字期间常亮、停手两个节拍之后才闪」，每秒只刷两次；
    // 5.13.167 再换观感：不再是硬亮硬灭地闪，而是停手满 3 秒后进入呼吸。
    // 5.13.168 把呼吸本身调柔：相位起点必须落在最实那一端，跟常亮无缝接上；
    // 幅度按渐入长开；周期放慢到一次 3.6 秒；最虚留三成底，不掉到看不见。
    // 呼吸只改这一层的图层透明度（graphicsLayer），Canvas 的绘制块不重跑，
    // 也不重新换算插入点。
    var caretAlpha by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(Unit) {
        // 打字信号直接从这一层已有的两个取数口读：正文长度变了说明落了字，
        // 光标位置变了说明在移动。两者都没动就是真停手，才轮到呼吸
        var lastCaret = caretOffset()
        var lastLength = sourceText().length
        var idleMs = 0L
        var breathing = false
        // 呼吸相位按真实时间算，不按节拍数累加：delay 会被帧调度拉长几毫秒，
        // 一拍一拍攒出来的相位会让呼吸忽快忽慢，节奏不均匀
        var breathStartNs = 0L
        while (true) {
            // 常亮期用低频巡检，这一层一次都不重绘；进了呼吸才换成细节拍
            delay(if (breathing) CARET_BREATH_TICK_MS else CARET_IDLE_TICK_MS)
            val caret = caretOffset()
            val length = sourceText().length
            if (caret != lastCaret || length != lastLength) {
                // 又动了一下：退回常亮，呼吸时钟清零，下次停手重新数满 3 秒
                lastCaret = caret
                lastLength = length
                idleMs = 0L
                breathing = false
                if (caretAlpha != 1f) caretAlpha = 1f
                continue
            }
            if (!breathing) {
                idleMs += CARET_IDLE_TICK_MS
                if (idleMs < CARET_BREATH_IDLE_MS) continue
                breathing = true
                breathStartNs = System.nanoTime()
                continue
            }
            val elapsedMs = (System.nanoTime() - breathStartNs) / 1_000_000f
            // 半个余弦的起点取到最实（wave = 1），正好接上常亮，起手没有任何台阶；
            // 反向写成 (1 - cos) / 2 会让第一个节拍直接从最实跳到最虚，开头就是一次硬闪
            val turns = (elapsedMs % CARET_BREATH_PERIOD_MS) / CARET_BREATH_PERIOD_MS
            val wave = (1f + cos(turns * 2f * PI.toFloat())) / 2f
            // 幅度渐入：刚停手那一下不直接给满幅，先浅浅地起伏再慢慢张开，
            // 观感上是「光标安静下来了」，而不是「光标开始闪了」
            val ramp = (elapsedMs / CARET_BREATH_RAMP_MS).coerceIn(0f, 1f)
            caretAlpha = 1f - (1f - wave) * ramp * (1f - CARET_BREATH_MIN_ALPHA)
        }
    }
    // 光标位置换算要整篇扫一遍找段间空行与缩进点，原来写在 Canvas 绘制块里，
    // 光标闪烁动画每帧都会触发重绘，等于每秒六十次整篇扫描，长章节里光标输入会明显发涩。
    // 5.13.149 再换一个方向：正文与光标一律放到绘制阶段读。
    // 写在组合阶段读取等于每敲一个字这一层都重组一次，重组完还要拿缓存把正文逐字比一遍；
    // 挪进绘制里读，打字时这一层不重组，插入点换算只在正文真的换了或光标挪了之后才重算
    Canvas(modifier.clipToBounds().graphicsLayer { alpha = caretAlpha }) {
        val layout = layoutState.value ?: return@Canvas
        val maxOffset = layout.layoutInput.text.length
        val source = sourceText()
        val caretPosition = caretOffset()
        val displayOffset = if (indentChars <= 0 && !autoBlankLine) {
            // 段首缩进与自动空一行都关掉时，显示文本与正文逐字相同，源坐标就是显示坐标
            caretPosition
        } else {
            // 插入点布局只跟正文与缩进设置有关：显示变换在测量阶段刚为同一段正文扫过一次，
            // 命中它那份插入点表只花一次逐字比对；命不中就现算一份，正确性不依赖缓存。
            // 续接上一段的那一块首行没有缩进，缓存与现算都要带上同一个标记
            val displayLayout = layoutCache
                ?.layoutFor(source, indentChars, autoBlankLine, startsMidParagraph)
                ?: EditorDisplayTransformation.displayLayoutOf(
                    source = source,
                    indentChars = indentChars,
                    autoBlankLine = autoBlankLine,
                    startsMidParagraph = startsMidParagraph,
                )
            displayLayout.caretMap(caretPosition)
        }
        val caretRect = layout.getCursorRect(displayOffset.coerceIn(0, maxOffset))
        val barHeight = caretHeight.toPx()
        val centerY = caretRect.center.y - scrollState.value
        val top = centerY - barHeight / 2f
        if (top + barHeight < 0f || top > size.height) return@Canvas
        val barWidth = CARET_BAR_WIDTH.toPx()
        drawRoundRect(
            // 透明度交给外层图层（graphicsLayer），这里只画实色：
            // 呼吸时变的是图层 alpha，绘制块本身不重跑
            color = color,
            topLeft = Offset(caretRect.left, top),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(barWidth / 2f),
        )
    }
}

/** 停手判定与常亮期的巡检节拍：每 280ms 看一次有没有在打字。 */
private const val CARET_IDLE_TICK_MS = 280L

/** 停手多久之后才开始呼吸：敲完想一会儿再回看时，光标还是老老实实常亮。 */
private const val CARET_BREATH_IDLE_MS = 3_000L

/** 呼吸期的更新节拍：33ms 一步，一个周期一百多步，明暗是连续渐变而不是一档一档跳。 */
private const val CARET_BREATH_TICK_MS = 33L

/** 一个完整呼吸周期的时长：接近静息呼吸的一次起伏，不催也不拖。 */
private const val CARET_BREATH_PERIOD_MS = 3_600f

/** 呼吸幅度从零长到满所用的时间：刚停手先浅浅起伏，慢慢张开。 */
private const val CARET_BREATH_RAMP_MS = 1_800f

/** 呼吸到最虚那一端的透明度：留三成底，光标不会掉到看不见。 */
private const val CARET_BREATH_MIN_ALPHA = 0.30f
