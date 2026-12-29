package com.Yunmeng.love.feature.editor

/**
 * 章节编辑器的正文区：正文输入框、自绘光标、行间线条、底部工具栏与常驻滚动条。
 *
 * 从 EditorScreen.kt 整段搬出，只改可见性不改实现，确保顶层的状态机不再和正文渲染
 * 挤在同一文件里，也让「正文相关状态不外溢」这条边界在文件层面固定下来。
 */

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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

/**
 * 正文编辑区。
 *
 * 原来正文、自绘光标、行间线条、底栏和滚动条都直接铺在 [EditorScreen] 里，而 [EditorScreen]
 * 顶层要读正文与光标（自绘光标得算显示偏移），于是每敲一个字整个屏幕的顶栏、面板一起重建，
 * 长章节里一个按键的重组成本被放大成整屏。
 *
 * 现在正文相关的状态和组件全收在这里：专注模式范围改成 derivedStateOf 按读取惰性计算，
 * 光标位置与正文快照以 lambda 交给自绘光标层，重组范围被限制在这一块。
 * 显示变换的局部插入形态、样式应用顺序、坐标映射一律保持原样，不碰交互。
 */
@Composable
internal fun ColumnScope.EditorBodyArea(
    viewModel: EditorViewModel,
    minimalMode: Boolean,
    editorStyle: EditorStyle,
    paragraphSettings: ParagraphFormatSettings,
    bodyStyle: TextStyle,
    inputTransformation: EditorInputTransformation,
    findMatches: FindMatches,
    activeMatchIndex: Int,
    inputSettings: EditorInputSettings,
    quickActions: List<EditorQuickAction>,
    onQuickAction: (EditorQuickAction) -> Unit,
    innerPadding: PaddingValues,
    scrollState: ScrollState,
    /** 整章正文是否已经装完，装完才有完整排版可以拿来定位。 */
    bodyLoaded: Boolean,
    /** 上次退出时记下的滚动位置，进页一次落位，不做等待与重试。 */
    savedScroll: Int,
) {
    val dimColor = MaterialTheme.colorScheme.onSurface.copy(alpha = FocusModeEngine.DIM_ALPHA)
    val matchColor = MaterialTheme.colorScheme.tertiaryContainer
    val activeMatchColor = MaterialTheme.colorScheme.primaryContainer
    val dialogueColor = editorStyle.dialogueHighlightColor.toColor(
        MaterialTheme.colorScheme.primary,
        editorStyle.dialogueCustomColorArgb,
    )
    val bodyColor = editorStyle.textColor.toColor(
        MaterialTheme.colorScheme.onSurface,
        editorStyle.textColorCustomArgb,
    )
    val activeMatch = remember(findMatches, activeMatchIndex) {
        findMatches.matches.getOrNull(activeMatchIndex)
    }
    // 句首强调样式：只有放大一种形态，样式按字号设置建一次缓存。
    // 5.5.33~5.5.35 试过用「只加字重」替代放大，中文字体 Bold 与 Regular 差别太小，
    // 真机上等于强调消失，用户直接判定没生效；字重形态已整体删除，不再留无效开关。
    // 原来每次重组都新建一个 SpanStyle，变换每按键都会重跑，这里按设置项缓存，
    // 样式内容不变，显示结果与之前完全一致。
    val sentenceLeadStyle = remember(
        editorStyle.sentenceLeadEnabled,
        editorStyle.sentenceLeadScale,
        editorStyle.fontSizeSp,
        editorStyle.letterSpacingEm,
    ) {
        when {
            !editorStyle.sentenceLeadEnabled -> null
            editorStyle.sentenceLeadScale > EditorStyle.MIN_SENTENCE_LEAD_SCALE -> SpanStyle(
                fontSize = (editorStyle.fontSizeSp * editorStyle.sentenceLeadScale).sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = editorStyle.letterSpacingEm.em,
                // 放大形态无法在本版 Compose 上锁定行高：SpanStyle 的 lineHeight 重载依赖
                // internal 的 TextForegroundStyle，外部模块无法构造；这里保持与正文同字距、
                // 半粗字重，行高交由正文 textStyle 决定。
            )
            else -> null
        }
    }
    // 段首缩进只由显示层固定插入两个全角空格：正文不写任何空白，
    // 所以缩进物理删不掉，也不进字数统计与保存内容。
    val effectiveIndentChars = EditorStyle.PARAGRAPH_INDENT_CHARS
    // 专注模式段落范围：原来用 produceState 起协程，正文一变就排队跑一遍行索引，
    // 没人看也要算；改成 derivedStateOf 后按读取惰性计算，只在本区块真正重组时付成本。
    val focusRange by remember(editorStyle.focusModeEnabled) {
        derivedStateOf {
            if (!editorStyle.focusModeEnabled) {
                null
            } else {
                FocusModeEngine.computeParagraphRange(
                    source = viewModel.textState.text,
                    caret = viewModel.textState.selection.end,
                    enabled = true,
                )
            }
        }
    }
    val transformation = remember(
        editorStyle,
        effectiveIndentChars,
        paragraphSettings,
        findMatches,
        activeMatch,
        matchColor,
        activeMatchColor,
        dialogueColor,
        focusRange,
        dimColor,
    ) {
        EditorDisplayTransformation(
            firstLineIndentChars = effectiveIndentChars,
            // 自动空一行：段落之间由显示层补一个空行，正文不多写任何字符，关掉立即还原。
            autoBlankLine = editorStyle.autoBlankLineEnabled,
            matches = findMatches.matches,
            activeMatch = activeMatch,
            matchColor = matchColor,
            activeMatchColor = activeMatchColor,
            sentenceLeadStyle = sentenceLeadStyle,
            dialogueHighlight = editorStyle.dialogueHighlightEnabled,
            dialogueColor = if (editorStyle.dialogueHighlightEnabled) dialogueColor else Color.Unspecified,
            focusRange = focusRange,
            dimColor = if (editorStyle.focusModeEnabled) dimColor else Color.Unspecified,
        )
    }
    // 行间线条依赖编辑区真实排版结果，layout 结果只在绘制阶段读取，避免进排版循环。
    val lineLayoutState = remember { mutableStateOf<TextLayoutResult?>(null) }
    val bodyHorizontalPadding = editorStyle.horizontalPaddingDp.dp
    val bodyBottomPadding = editorStyle.bottomPaddingDp.dp
    // 正文是否处于编辑态：光标只在有焦点时自绘，失焦就收起
    var bodyFocused by remember { mutableStateOf(false) }
    // 自绘光标高度：按字号略放宽一点，贴住文字而不是撑满整行
    val caretHeight = with(LocalDensity.current) {
        (editorStyle.fontSizeSp.sp.toPx() * 1.15f).toDp()
    }

    // 进页落位：整章一次性装载，装完把页面直接摆到上次退出的滚动位置。
    // 不遮罩、不预览、不等待、不试探，进页即正文。
    LaunchedEffect(bodyLoaded, savedScroll) {
        if (!bodyLoaded) return@LaunchedEffect
        scrollState.scrollTo(savedScroll.coerceIn(0, scrollState.maxValue.coerceAtLeast(0)))
    }

    Box(modifier = Modifier.fillMaxWidth().weight(1f).imePadding()) {
        val bodyTextPadding = Modifier
            .fillMaxSize()
            .padding(
                start = bodyHorizontalPadding,
                end = bodyHorizontalPadding,
                top = 4.dp,
                bottom = 16.dp + bodyBottomPadding,
            )
        // 系统光标手柄（光标下方那个水滴）不再绘制：把选择手柄颜色置透明。
        // 光标本身仍由下面的 EditorCaret 自绘，这里只去掉多出来的水滴，
        // 原生方条光标不恢复，避免又回到"比字高一截"的老问题。
        CompositionLocalProvider(
            LocalTextSelectionColors provides TextSelectionColors(
                handleColor = Color.Transparent,
                backgroundColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
            ),
        ) {
            BasicTextField(
                state = viewModel.textState,
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    // 底边距压缩正文可视区，末行停在键盘上方而不是紧贴底部。
                    .padding(
                        start = bodyHorizontalPadding,
                        end = bodyHorizontalPadding,
                        top = 4.dp,
                        bottom = 16.dp + bodyBottomPadding,
                    )
                    .onFocusChanged { focus -> bodyFocused = focus.isFocused },
                textStyle = bodyStyle,
                // 原生光标高度直接等于行高，配色透明后改用下面自绘的光标
                cursorBrush = SolidColor(Color.Transparent),
                lineLimits = TextFieldLineLimits.MultiLine(),
                outputTransformation = transformation,
                inputTransformation = inputTransformation,
                // 排版完成后取一次结果：顺带把「变换结束到排版落地」的延迟记进探针，
                // 这个数就是一次按键要等多久才看到字。
                onTextLayout = { getResult ->
                    lineLayoutState.value = getResult()
                },
                scrollState = scrollState,
            )
        }
        if (bodyFocused) {
            EditorCaret(
                layoutState = lineLayoutState,
                // 光标位置与正文改成 lambda，在光标层内部才真正读取：
                // 这一层因此不在父级作用域里订阅正文快照，敲字只重组光标自己。
                caretOffset = { viewModel.textState.selection.end },
                sourceText = { viewModel.textState.text.toString() },
                indentChars = effectiveIndentChars,
                autoBlankLine = editorStyle.autoBlankLineEnabled,
                scrollState = scrollState,
                color = MaterialTheme.colorScheme.primary,
                caretHeight = caretHeight,
                visible = true,
                modifier = Modifier
                    .padding(innerPadding)
                    .then(bodyTextPadding),
            )
        }
        // 行间线条跟着正文排版走
        if (editorStyle.lineRuleEnabled) {
            EditorLineRules(
                layoutState = lineLayoutState,
                scrollState = scrollState,
                color = editorStyle.lineRuleColor.toColor(
                    bodyColor = bodyColor,
                    accentColor = MaterialTheme.colorScheme.primary,
                    mutedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                alpha = editorStyle.lineRuleAlpha,
                style = editorStyle.lineRuleStyle,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .fillMaxSize()
                    // 与正文完全同一套内边距，任何排版调整都不会让线条整体偏移
                    .padding(
                        start = bodyHorizontalPadding,
                        end = bodyHorizontalPadding,
                        top = 4.dp,
                        bottom = 16.dp + bodyBottomPadding,
                    ),
            )
        }
        if (!minimalMode && (inputSettings.symbolBarVisible || quickActions.isNotEmpty())) {
            // 与顶部紧凑固定头同一套样式：贴边、同色、8dp 阴影；
            // 左侧插入符号栏，右侧固定占屏宽三分之一的自定义快捷功能栏
            EditorBottomToolBar(
                symbolBarVisible = inputSettings.symbolBarVisible,
                symbols = EditorSymbols.all,
                onSymbol = { symbol -> viewModel.insertSymbol(symbol) },
                quickActions = quickActions,
                onQuickAction = onQuickAction,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(innerPadding)
                    .fillMaxWidth(),
            )
        }
        EditorScrollBar(
            scrollState = scrollState,
            color = MaterialTheme.colorScheme.primary.copy(alpha = SCROLL_BAR_ALPHA),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(innerPadding)
                .fillMaxHeight()
                .width(SCROLL_BAR_WIDTH_DP.dp),
        )
    }
}

