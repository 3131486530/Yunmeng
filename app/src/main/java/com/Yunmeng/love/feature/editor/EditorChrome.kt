package com.Yunmeng.love.feature.editor

/**
 * 编辑器外壳的组件与偏好映射：长按提示、图标按钮、底部工具栏、符号键、常驻滚动条，
 * 以及各类偏好枚举到文案 / 颜色 / 对齐方式的转换。
 *
 * 这些东西原来都堆在 EditorScreen.kt 里，和屏幕级状态机混在一起，
 * 改一个配色或加一个快捷动作的图标都要在千行文件里翻。拆开以后：
 * 界面零件只动本文件，EditorScreen 只管状态、副作用与页面骨架。
 */

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardReturn
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.editor.EditorCursorStore
import com.Yunmeng.love.core.editor.EditorDialogueColor
import com.Yunmeng.love.core.editor.EditorDisplayTransformation
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.editor.EditorInputSettings
import com.Yunmeng.love.core.editor.EditorInputTransformation
import com.Yunmeng.love.core.editor.EditorLineRuleColor
import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.editor.EditorQuickAction
import com.Yunmeng.love.core.editor.EditorReadingPosition
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.core.editor.EditorSymbol
import com.Yunmeng.love.core.editor.EditorSymbols
import com.Yunmeng.love.core.editor.EditorTextAlign
import com.Yunmeng.love.core.editor.EditorTextColor
import com.Yunmeng.love.core.editor.FindMatches
import com.Yunmeng.love.core.editor.FindReplaceEngine
import com.Yunmeng.love.core.editor.FocusModeEngine
import com.Yunmeng.love.core.editor.ParagraphFormatPreferences
import com.Yunmeng.love.core.editor.ParagraphFormatSettings
import com.Yunmeng.love.core.editor.ParagraphRange
import com.Yunmeng.love.core.text.TextMetrics
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.feature.naming.NameGenDialog
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveAlertDialog
import com.Yunmeng.love.ui.ExpressiveMenuPanelHeader
import com.Yunmeng.love.ui.ExpressiveMenuPanelScrollColumn
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuGroupGap
import com.Yunmeng.love.ui.ExpressiveMenuItem
import com.Yunmeng.love.ui.ExpressiveMenuItemShape
import com.Yunmeng.love.ui.ExpressiveStepperRow
import com.Yunmeng.love.ui.ExpressiveSwitchRow
import com.Yunmeng.love.ui.ExpressiveMenuSwitchItem
import android.content.ClipData
import android.content.ClipboardManager
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.MutableState

/** 底部工具栏行高，与顶部紧凑固定头保持一致。 */
private val BOTTOM_TOOL_BAR_HEIGHT = 38.dp

/**
 * 顶部工具栏的标题行高度：34dp 按钮 + 上下各 2dp。
 *
 * 章节编辑器的顶栏与目录侧滑栏的书名行共用这一个常量，两处都由
 * [com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar] 渲染并传 [EDITOR_TOP_BAR_ROW_HEIGHT]，
 * 行高、内边距、按钮尺寸、文字排版全部同源，抽屉拉开时书名行和顶栏必然等高对齐。
 */
internal val EDITOR_TOP_BAR_ROW_HEIGHT = 38.dp

/** 快捷功能栏占屏宽的比例：与符号栏各占一半。 */
private const val QUICK_BAR_WIDTH_FRACTION = 1f / 2f

/** 长按提示的统一外壳：长按弹说明，短按行为交给内容自己处理。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorTooltip(text: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(text) } },
        state = rememberTooltipState(),
    ) {
        content()
    }
}

/**
 * 带长按提示的图标按钮：全站图标统一走这里，短按执行、长按显示图标名。
 *
 * 按下反馈也统一在这里：手指压上去图标先收一下（0.86 倍、90ms），松开弹回原大小。
 * 顶栏里按钮挨得紧、图标又只有 20dp，只靠水波纹很难判断到底压中了哪一个，
 * 图标自身收一下是最直接的「我压到了」提示，且不改变任何布局尺寸。
 */
@Composable
internal fun EditorIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    iconSize: Dp = 20.dp,
    buttonSize: Dp? = null,
    tint: Color = LocalContentColor.current,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "editorIconPressScale",
    )
    EditorTooltip(label) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            modifier = if (buttonSize != null) Modifier.size(buttonSize) else Modifier,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    },
                tint = tint,
            )
        }
    }
}

/**
 * 编辑器底部常驻工具栏。
 *
 * 样式与顶部工具栏一致：贴边、surface 同色、8dp 阴影、38dp 行高，
 * 左侧是插入符号栏，右侧固定三分之一屏宽的是自定义快捷功能栏。
 * 符号与图标都支持长按提示，避免只有图形没有文字说明。
 */
@Composable
internal fun EditorBottomToolBar(
    symbolBarVisible: Boolean,
    symbols: List<EditorSymbol>,
    onSymbol: (EditorSymbol) -> Unit,
    quickActions: List<EditorQuickAction>,
    onQuickAction: (EditorQuickAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val quickBarWidth = maxWidth * QUICK_BAR_WIDTH_FRACTION
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().height(BOTTOM_TOOL_BAR_HEIGHT),
            ) {
                if (symbolBarVisible) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp),
                    ) {
                        symbols.forEach { symbol ->
                            EditorSymbolKey(symbol = symbol, onSymbol = onSymbol)
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .width(quickBarWidth)
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 2.dp),
                ) {
                    quickActions.forEach { action ->
                        EditorIconButton(
                            icon = action.icon(),
                            label = stringResource(action.labelRes()),
                            iconSize = 18.dp,
                            buttonSize = 34.dp,
                            onClick = { onQuickAction(action) },
                        )
                    }
                }
            }
        }
    }
}

/** 符号键：短按插入，长按提示这一栏会插入什么符号。 */
@Composable
private fun EditorSymbolKey(symbol: EditorSymbol, onSymbol: (EditorSymbol) -> Unit) {
    EditorTooltip(text = stringResource(R.string.editor_symbol_insert, symbol.label)) {
        Text(
            text = symbol.label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { onSymbol(symbol) }
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/** 快捷功能对应的图标。 */
internal fun EditorQuickAction.icon(): ImageVector = when (this) {
    EditorQuickAction.NameGen -> Icons.Filled.AutoFixHigh
    EditorQuickAction.Reader -> Icons.Filled.MenuBook
    EditorQuickAction.Graph -> Icons.Filled.Hub
    EditorQuickAction.NewChapter -> Icons.Filled.Add
    EditorQuickAction.CopyAll -> Icons.Filled.ContentCopy
    EditorQuickAction.Find -> Icons.Filled.Search
    EditorQuickAction.Style -> Icons.Filled.Tune
    EditorQuickAction.SymbolBar -> Icons.Filled.TextFields
    EditorQuickAction.Undo -> Icons.AutoMirrored.Filled.Undo
    EditorQuickAction.Redo -> Icons.AutoMirrored.Filled.Redo
    EditorQuickAction.LineSelect -> Icons.Filled.SelectAll
    EditorQuickAction.LineDelete -> Icons.Filled.Delete
    EditorQuickAction.LineMoveUp -> Icons.Filled.ArrowUpward
    EditorQuickAction.LineMoveDown -> Icons.Filled.ArrowDownward
    EditorQuickAction.FormatParagraph -> Icons.AutoMirrored.Filled.FormatAlignLeft
}

/** 快捷功能对应的文案资源，同时作为长按提示的图标名。 */
internal fun EditorQuickAction.labelRes(): Int = when (this) {
    EditorQuickAction.NameGen -> R.string.editor_more_name_gen
    EditorQuickAction.Reader -> R.string.editor_quick_reader
    EditorQuickAction.Graph -> R.string.editor_quick_graph
    EditorQuickAction.NewChapter -> R.string.editor_quick_new_chapter
    EditorQuickAction.CopyAll -> R.string.editor_quick_copy_all
    EditorQuickAction.Find -> R.string.editor_find_replace
    EditorQuickAction.Style -> R.string.editor_quick_style
    EditorQuickAction.SymbolBar -> R.string.editor_symbol_bar
    EditorQuickAction.Undo -> R.string.editor_quick_undo
    EditorQuickAction.Redo -> R.string.editor_quick_redo
    EditorQuickAction.LineSelect -> R.string.editor_line_select
    EditorQuickAction.LineDelete -> R.string.editor_line_delete
    EditorQuickAction.LineMoveUp -> R.string.editor_line_move_up
    EditorQuickAction.LineMoveDown -> R.string.editor_line_move_down
    EditorQuickAction.FormatParagraph -> R.string.editor_quick_format_paragraph
}

/** 对齐偏好转成显示层的对齐方式。 */
internal fun EditorTextAlign.toTextAlign(): TextAlign = when (this) {
    EditorTextAlign.Start -> TextAlign.Start
    EditorTextAlign.Center -> TextAlign.Center
    EditorTextAlign.End -> TextAlign.End
    EditorTextAlign.Justify -> TextAlign.Justify
}

/** 对齐偏好对应的文案资源。 */
internal fun EditorTextAlign.labelRes(): Int = when (this) {
    EditorTextAlign.Start -> R.string.editor_style_align_start
    EditorTextAlign.Center -> R.string.editor_style_align_center
    EditorTextAlign.End -> R.string.editor_style_align_end
    EditorTextAlign.Justify -> R.string.editor_style_align_justify
}

/**
 * 字色偏好转成实际写进正文样式的颜色：跟随主题时用主题前景色，
 * 自定义档位取用户自选色值 [customArgb]。
 */
internal fun EditorTextColor.toColor(themeColor: Color, customArgb: Int): Color = when (this) {
    EditorTextColor.Theme -> themeColor
    EditorTextColor.Ink -> Color(0xFF1A1A1A)
    EditorTextColor.Sepia -> Color(0xFF5B4636)
    EditorTextColor.Green -> Color(0xFF1F4D3A)
    EditorTextColor.Navy -> Color(0xFF1B2A4A)
    EditorTextColor.Custom -> Color(customArgb)
}

/** 字色偏好对应的文案资源。 */
internal fun EditorTextColor.labelRes(): Int = when (this) {
    EditorTextColor.Theme -> R.string.editor_style_text_color_theme
    EditorTextColor.Ink -> R.string.editor_style_text_color_ink
    EditorTextColor.Sepia -> R.string.editor_style_text_color_sepia
    EditorTextColor.Green -> R.string.editor_style_text_color_green
    EditorTextColor.Navy -> R.string.editor_style_text_color_navy
    EditorTextColor.Custom -> R.string.editor_color_custom
}

/** 行间线条配色对应的实际颜色。 */
internal fun EditorLineRuleColor.toColor(
    bodyColor: Color,
    accentColor: Color,
    mutedColor: Color,
): Color = when (this) {
    EditorLineRuleColor.Body -> bodyColor
    EditorLineRuleColor.Accent -> accentColor
    EditorLineRuleColor.Muted -> mutedColor
}

/** 行间线条配色对应的文案资源。 */
internal fun EditorLineRuleColor.labelRes(): Int = when (this) {
    EditorLineRuleColor.Body -> R.string.editor_style_line_rule_color_body
    EditorLineRuleColor.Accent -> R.string.editor_style_line_rule_color_accent
    EditorLineRuleColor.Muted -> R.string.editor_style_line_rule_color_muted
}

/** 滚动条手指热区宽度：视觉只画几 dp，热区得给足，不然拖不住。 */
internal const val SCROLL_BAR_TOUCH_WIDTH_DP = 14

/** 滚动条轨道宽度：画一条淡底槽，滑块才有「在这条轨道上走」的方向感。 */
internal const val SCROLL_BAR_TRACK_WIDTH_DP = 6

/** 滚动条滑块常态宽度。 */
internal const val SCROLL_BAR_THUMB_WIDTH_DP = 8

/** 滚动条滑块被按住时的宽度：变粗表示抓住了。 */
internal const val SCROLL_BAR_THUMB_DRAG_WIDTH_DP = 12

/** 轨道底色不透明度：看得见槽，又不和正文抢。 */
internal const val SCROLL_BAR_TRACK_ALPHA = 0.12f

/** 滑块不透明度：常态就足够醒目。 */
internal const val SCROLL_BAR_THUMB_ALPHA = 0.9f

/** 旧版常驻滚动条宽度与不透明度：块列表已改自绘滚动条，这两个值留给单篇滚动条调用方。 */
internal const val SCROLL_BAR_WIDTH_DP = 3

/** 旧版常驻滚动条不透明度。 */
internal const val SCROLL_BAR_ALPHA = 0.45f

/** 滑块最短高度：短章节也要看得见、摸得着。 */
internal const val SCROLL_BAR_MIN_THUMB_DP = 48

/** 跨块选区按块铺底色时的透明度：看得见选到哪，又不盖住正文。 */
internal const val SELECTION_FILL_ALPHA = 0.16f

/** 滑块最短高度，短章节也要能被看到、被摸到。 */
private const val MIN_SCROLL_BAR_THUMB_DP = 28

/**
 * 按编辑区真实排版结果逐行绘制细线。
 *
 * 坐标以文本内容左上角为原点，这里用与 BasicTextField 相同的 padding 链对齐，再整体减去
 * scrollState.value 得到当前可视位置；首行缩进与段间空行已由 OutputTransformation 体现在
 * 同一份排版结果里，因此线条不会与之错位。
 */
/**
 * 常驻滚动条：不依赖滚动时才出现的手势提示，长章节里始终给出当前位置。
 *
 * 滑块高度按可视区与总内容的比例换算，位置按当前 scrollState.value 换算出偏移，
 * 只读 scrollState，不参与拖拽，避免和正文自身的滚动嵌套冲突。
 */
@Composable
internal fun EditorScrollBar(
    scrollState: ScrollState,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var viewportHeightPx by remember { mutableStateOf(0) }
    Box(modifier = modifier.onSizeChanged { viewportHeightPx = it.height }) {
        val maxScroll = scrollState.maxValue
        val total = viewportHeightPx + maxScroll
        if (viewportHeightPx > 0 && maxScroll > 0 && total > 0) {
            val minThumbPx = with(density) { MIN_SCROLL_BAR_THUMB_DP.dp.toPx() }
            val thumbHeightPx = (viewportHeightPx.toFloat() * viewportHeightPx / total)
                .coerceAtLeast(minThumbPx)
            val offsetPx = (viewportHeightPx.toFloat() * scrollState.value / total).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, offsetPx) }
                    .fillMaxWidth()
                    .height(with(density) { thumbHeightPx.toDp() })
                    .clip(RoundedCornerShape(percent = 50))
                    .background(color),
            )
        }
    }
}

/**
 * 样式面板里的字体选择段：内置字体族 + 已导入字体，尾部提供导入入口。
 */
/** 对话高亮配色，全部取中低饱和度的可读色，夜间模式下也不刺眼。 */
internal fun EditorDialogueColor.toColor(themeColor: Color, customArgb: Int): Color = when (this) {
    EditorDialogueColor.Theme -> themeColor
    EditorDialogueColor.Blue -> Color(0xFF1D6FB8)
    EditorDialogueColor.Amber -> Color(0xFFB07D1A)
    EditorDialogueColor.Green -> Color(0xFF2E7D4F)
    EditorDialogueColor.Purple -> Color(0xFF6A4CA8)
    EditorDialogueColor.Rose -> Color(0xFFB3456A)
    EditorDialogueColor.Teal -> Color(0xFF1C7E7A)
    EditorDialogueColor.Gray -> Color(0xFF6B6B6B)
    EditorDialogueColor.Custom -> Color(customArgb)
}

internal fun EditorDialogueColor.labelRes(): Int = when (this) {
    EditorDialogueColor.Theme -> R.string.editor_dialogue_color_theme
    EditorDialogueColor.Blue -> R.string.editor_dialogue_color_blue
    EditorDialogueColor.Amber -> R.string.editor_dialogue_color_amber
    EditorDialogueColor.Green -> R.string.editor_dialogue_color_green
    EditorDialogueColor.Purple -> R.string.editor_dialogue_color_purple
    EditorDialogueColor.Rose -> R.string.editor_dialogue_color_rose
    EditorDialogueColor.Teal -> R.string.editor_dialogue_color_teal
    EditorDialogueColor.Gray -> R.string.editor_dialogue_color_gray
    EditorDialogueColor.Custom -> R.string.editor_color_custom
}

