package com.Yunmeng.love.feature.editor

/**
 * 排版设置里反复出现的行式控件：开关行、取色行、步进行、行间线条绘制与字体选择。
 * 从 EditorPanels.kt 按职责搬出，只改可见性不改实现。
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.Yunmeng.love.R
import com.Yunmeng.love.core.editor.EditorDialogueColor
import com.Yunmeng.love.core.editor.EditorDisplayTransformation
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.editor.EditorFontOption
import com.Yunmeng.love.core.editor.EditorLineRuleColor
import com.Yunmeng.love.core.editor.EditorLineRuleStyle
import com.Yunmeng.love.core.editor.EditorLineGeometry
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

private val LINE_RULE_STROKE_WIDTH = 1f

/** 分组小标题，替代原先一长串没有层次的开关行。 */
@Composable
internal fun PanelSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
fun StyleSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/**
 * 颜色行：展示当前色值与色块，点击进入取色面板。
 * 颜色可自定义后不再适合「−/+」三列步进，改为点开面板选择。
 */
@Composable
fun StyleColorRow(
    label: String,
    value: String,
    color: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun StyleStepperRow(
    label: String,
    value: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDecrease) { Text("−") }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(64.dp),
        )
        TextButton(onClick = onIncrease) { Text("+") }
    }
}

/** 行间线条样式的中文名。 */
internal fun EditorLineRuleStyle.labelRes(): Int = when (this) {
    EditorLineRuleStyle.Solid -> R.string.line_rule_style_solid
    EditorLineRuleStyle.Dashed -> R.string.line_rule_style_dashed
}

/**
 * 行间线条的线宽像素：只随屏幕密度变，不必每帧换算。
 */
@Composable
private fun rememberLineRuleStrokeWidth(): Float {
    val density = LocalDensity.current
    return remember(density) { with(density) { LINE_RULE_STROKE_WIDTH.dp.toPx() } }
}

/**
 * 行间线条的虚线效果：只随线宽与样式变，实线返回 null。
 *
 * 以前在绘制里现建 PathEffect，打字和滚动时这层每帧重画，等于每秒新建几十个对象。
 */
@Composable
private fun rememberLineRuleDash(strokeWidthPx: Float, style: EditorLineRuleStyle): PathEffect? =
    remember(strokeWidthPx, style) {
        if (style == EditorLineRuleStyle.Dashed) {
            PathEffect.dashPathEffect(floatArrayOf(strokeWidthPx * 6f, strokeWidthPx * 4f))
        } else {
            null
        }
    }

/**
 * 正文行间线条。位置完全取自真实排版结果，滚动时按行底位置偏移绘制。
 *
 * 样式只保留实线与虚线，由 [EditorLineRuleStyle] 决定。
 */
@Composable
fun EditorLineRules(
    layoutState: State<TextLayoutResult?>,
    scrollState: ScrollState,
    color: Color,
    alpha: Float,
    style: EditorLineRuleStyle,
    modifier: Modifier = Modifier,
    /**
     * 行几何缓存：给了它就只认这一份行上下沿，不再读排版结果——一个字落下而各行位置
     * 都没动时，画线这一层连重绘都不会发生（见 [EditorLineGeometry.of]）。
     * 阅读页那种整页一次排版的地方照旧传 null，走排版结果原路。
     */
    geometry: State<EditorLineGeometry?>? = null,
) {
    val strokeWidthPx = rememberLineRuleStrokeWidth()
    val dashEffect = rememberLineRuleDash(strokeWidthPx, style)
    Canvas(modifier.clipToBounds()) {
        // 行上下沿先落到两个 IntArray 上：有几何缓存就直接用缓存里那份，
        // 没有（首帧、阅读页）才去读排版结果。两条路下面是同一份绘制逻辑
        val cached = geometry?.value
        val tops: IntArray
        val bottoms: IntArray
        if (cached != null) {
            tops = cached.tops
            bottoms = cached.bottoms
        } else {
            val layout = layoutState.value ?: return@Canvas
            val count = layout.lineCount
            tops = IntArray(count)
            bottoms = IntArray(count)
            var build = 0
            while (build < count) {
                tops[build] = layout.getLineTop(build).toInt()
                bottoms[build] = layout.getLineBottom(build).toInt()
                build++
            }
        }
        val ruleColor = color.copy(alpha = alpha)
        val strokeWidth = strokeWidthPx
        val scrollTop = scrollState.value
        val visibleBottom = scrollTop + size.height
        val lineCount = tops.size
        // 段间空行是显示层插入的零宽占位行，行高极小，跳过不画，避免段间多出一条假线
        val minLineHeight = LINE_RULE_MIN_LINE_HEIGHT.toPx()
        var index = 0
        while (index < lineCount && bottoms[index] <= scrollTop) {
            index++
        }
        while (index < lineCount) {
            val top = tops[index]
            val bottom = bottoms[index]
            if (bottom > visibleBottom + strokeWidth) break
            if (bottom - top >= minLineHeight) {
                // 线条落在该行内容底部之内（文字下方），不再压在字形下缘或飘到行外；
                // 内边距与正文一致，调字号、行高、段距都只跟着这一行移动
                val y = bottom - scrollTop - strokeWidth
                drawRule(
                    ruleColor = ruleColor,
                    style = style,
                    strokeWidth = strokeWidth,
                    y = y,
                    width = size.width,
                    dashEffect = dashEffect,
                )
            }
            index++
        }
    }
}

/**
 * 分页阅读页的行间线条：与写作台正文同一套绘制规则，只是整页不滚动，取滚动偏移为 0。
 *
 * 位置同样取自真实排版结果，字号、行高、字体变化都只让线条跟着那一行走。
 */
@Composable
fun PagedLineRules(
    layout: TextLayoutResult?,
    color: Color,
    alpha: Float,
    style: EditorLineRuleStyle,
    modifier: Modifier = Modifier,
) {
    val strokeWidthPx = rememberLineRuleStrokeWidth()
    val dashEffect = rememberLineRuleDash(strokeWidthPx, style)
    Canvas(modifier.clipToBounds()) {
        if (layout == null) return@Canvas
        val ruleColor = color.copy(alpha = alpha)
        val strokeWidth = strokeWidthPx
        val visibleBottom = size.height
        val lineCount = layout.lineCount
        val minLineHeight = LINE_RULE_MIN_LINE_HEIGHT.toPx()
        var index = 0
        while (index < lineCount) {
            val top = layout.getLineTop(index)
            val bottom = layout.getLineBottom(index)
            if (top > visibleBottom) break
            if (bottom - top >= minLineHeight) {
                val y = bottom - strokeWidth
                if (y >= 0f) {
                    drawRule(
                        ruleColor = ruleColor,
                        style = style,
                        strokeWidth = strokeWidth,
                        y = y,
                        width = size.width,
                        dashEffect = dashEffect,
                    )
                }
            }
            index++
        }
    }
}

/** 低于该行高的行（段间空行占位）不画行间线条。 */
private val LINE_RULE_MIN_LINE_HEIGHT = 4.dp

/**
 * 画一条行间线。
 *
 * 虚线画笔由调用方按一次绘制准备一份传进来：以前每行都新建一次 PathEffect，
 * 一屏二三十行就是几十次分配，翻页时白白压在主线程上。
 */
private fun DrawScope.drawRule(
    ruleColor: Color,
    style: EditorLineRuleStyle,
    strokeWidth: Float,
    y: Float,
    width: Float,
    dashEffect: PathEffect? = null,
) {
    when (style) {
        EditorLineRuleStyle.Solid -> drawLine(
            color = ruleColor,
            start = Offset(0f, y),
            end = Offset(width, y),
            strokeWidth = strokeWidth,
        )

        EditorLineRuleStyle.Dashed -> drawLine(
            color = ruleColor,
            start = Offset(0f, y),
            end = Offset(width, y),
            strokeWidth = strokeWidth,
            pathEffect = dashEffect,
        )

    }
}

private fun Float.toDrawStyle() = androidx.compose.ui.graphics.drawscope.Stroke(width = this)

/**
 * 字体选择行：内置只保留系统字体，其余为导入字体，导入项可单项删除。
 */
@Composable
fun EditorFontSelector(
    fontId: String,
    importedFonts: List<File>,
    onSelect: (String) -> Unit,
    onImportFont: () -> Unit,
    onDeleteFont: (File) -> Unit,
) {
    val options = remember(importedFonts) { EditorFontCatalog.builtInOptions }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option: EditorFontOption ->
                FilterChip(
                    selected = fontId == option.id,
                    onClick = { onSelect(option.id) },
                    label = { Text(stringResource(option.labelRes)) },
                )
            }
            importedFonts.forEach { file ->
                val id = EditorFontCatalog.idOf(file)
                FilterChip(
                    selected = fontId == id,
                    onClick = { onSelect(id) },
                    label = {
                        Text(
                            text = file.nameWithoutExtension,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = { onDeleteFont(file) }, modifier = Modifier.size(20.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.editor_style_font_delete),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    },
                )
            }
            FilterChip(
                selected = false,
                onClick = onImportFont,
                label = { Text(stringResource(R.string.editor_style_font_import)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
        }
        if (importedFonts.isEmpty()) {
            Text(
                text = stringResource(R.string.editor_style_font_delete_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 2.dp),
            )
        }
    }
}

