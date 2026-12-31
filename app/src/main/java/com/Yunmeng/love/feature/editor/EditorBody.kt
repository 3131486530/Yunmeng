package com.Yunmeng.love.feature.editor

/**
 * 章节编辑器的正文区：块列表、单活输入框、自绘光标、行间线条、底部工具栏与常驻滚动条。
 *
 * 从 EditorScreen.kt 整段搬出，只改可见性不改实现，确保顶层的状态机不再和正文渲染
 * 挤在同一文件里，也让「正文相关状态不外溢」这条边界在文件层面固定下来。
 *
 * 5.13.95 起正文不再由一个 [androidx.compose.foundation.text.BasicTextField] 承载整章：
 * 整章按块切成 [LazyColumn] 的一项一项，只有光标所在的那一块有真正可编辑的
 * [TextFieldState]，其余块是纯展示的只读文本。一次按键要排版的只有这一块（约 4 千字），
 * 与章节总字数无关；列表只组合屏幕内的十几块，滚动与跳转都是 O(可见块)。
 */

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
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
import com.Yunmeng.love.core.editor.EditorBracketRule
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
import com.Yunmeng.love.core.editor.FindMatch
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

/** 正文里一块的显示与编辑参数，整屏共享一份，只有块自己的东西逐块传入。 */
private class BlockVisuals(
    val bodyStyle: TextStyle,
    val indentChars: Int,
    val autoBlankLine: Boolean,
    val sentenceLeadStyle: SpanStyle?,
    val dialogueHighlight: Boolean,
    val dialogueColor: Color,
    val dimColor: Color,
    val focusDimmed: Boolean,
)

/**
 * 正文编辑区。
 *
 * 原来正文、自绘光标、行间线条、底栏和滚动条都直接铺在 [EditorScreen] 里，而 [EditorScreen]
 * 顶层要读正文与光标（自绘光标得算显示偏移），于是每敲一个字整个屏幕的顶栏、面板一起重建，
 * 长章节里一个按键的重组成本被放大成整屏。
 *
 * 现在正文相关的东西全收在这里，并按块摊到 [LazyColumn] 上：
 * - 光标所在块之外的块是 [BasicTextField] 的只读形态（`enabled = false`），只排版不接收输入；
 * - 光标所在块持有一个 [TextFieldState]，缓冲里只有这一块（目标 4 千字）的文本，
 *   敲字时重排的只有这一块，章节再长也不增加成本；
 * - 块模型（[BlockDocument]）才是正文的真相，输入框每次改动都立刻提交进块模型，
 *   所以滚动把输入框移出组合、切后台、进程被杀都不会丢字。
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
    /** 块列表的滚动状态，滚动条与底栏都跟着它走。 */
    listState: LazyListState,
    /** 整章正文是否已经装完，装完才有完整内容可以定位。 */
    bodyLoaded: Boolean,
    /** 正文区的轻提示：选区过大、剪切失败这类话说给用户听，不弹对话框。 */
    onNotice: (String) -> Unit,
) {
    val dimColor = MaterialTheme.colorScheme.onSurface.copy(alpha = FocusModeEngine.DIM_ALPHA)
    // 滚动条按字数画与定位：块数换不成位置，字数可以
    val totalChars by viewModel.totalChars
    val scrollScope = rememberCoroutineScope()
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
    val bodyHorizontalPadding = editorStyle.horizontalPaddingDp.dp
    val bodyBottomPadding = editorStyle.bottomPaddingDp.dp
    // 自绘光标高度：按字号略放宽一点，贴住文字而不是撑满整行
    val caretHeight = with(LocalDensity.current) {
        (editorStyle.fontSizeSp.sp.toPx() * 1.15f).toDp()
    }
    val lineRuleColor = editorStyle.lineRuleColor.toColor(
        bodyColor = bodyColor,
        accentColor = MaterialTheme.colorScheme.primary,
        mutedColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val visuals = remember(
        bodyStyle,
        effectiveIndentChars,
        editorStyle.autoBlankLineEnabled,
        sentenceLeadStyle,
        editorStyle.dialogueHighlightEnabled,
        dialogueColor,
        dimColor,
        editorStyle.focusModeEnabled,
    ) {
        BlockVisuals(
            bodyStyle = bodyStyle,
            indentChars = effectiveIndentChars,
            autoBlankLine = editorStyle.autoBlankLineEnabled,
            sentenceLeadStyle = sentenceLeadStyle,
            dialogueHighlight = editorStyle.dialogueHighlightEnabled,
            dialogueColor = if (editorStyle.dialogueHighlightEnabled) dialogueColor else Color.Unspecified,
            dimColor = dimColor,
            focusDimmed = editorStyle.focusModeEnabled,
        )
    }

    val blockCount by viewModel.blockCount
    val blocksVersion by viewModel.blocksVersion
    val activeIndex by viewModel.activeIndex
    val activeSeed by viewModel.activeSeed
    val pendingCaret by viewModel.pendingCaret
    val scrollNonce by viewModel.scrollNonce
    // 跨块选区与粘贴导入进度：两个都是低频状态，只在建立选区、导入时才触发重组
    val selection by viewModel.selection
    val importProgress by viewModel.importProgress
    val selectedBlockCount = remember(selection) { viewModel.selectedBlockCount() }
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    // 块内不需要滚动：每块自己排版、自己画线，滚动全部交给外层列表
    val blockScrollState = remember { ScrollState(0) }
    // 底部工具栏压在正文上层：光标不能被它挡住，跟随滚动时要把这块高度让出来
    var bottomOverlayPx by remember { mutableStateOf(0) }
    // 列表自身高度：光标坐标是相对列表顶算的，下端也得按列表高度量，才不用去猜视图偏移
    var listHeightPx by remember { mutableStateOf(0) }
    // 活动块上报的光标行块内坐标，配合序号只在「光标动过」时才跟随滚动，
    // 用户自己往上翻看前文时不会被拽回光标处
    val caretBottom = remember { mutableStateOf(-1f) }
    val caretTick = remember { mutableStateOf(0) }
    // 底部工具栏是否压在正文上：光标跟随与列表底部留白都要让出它的高度
    val toolBarVisible = !minimalMode && (inputSettings.symbolBarVisible || quickActions.isNotEmpty())
    val toolbarInset = if (toolBarVisible) {
        with(LocalDensity.current) { bottomOverlayPx.toDp() }
    } else {
        0.dp
    }

    // 换块时清掉上一块的光标位置：新块还没上报前，不能拿旧坐标去算滚动
    LaunchedEffect(activeIndex) { caretBottom.value = -1f }

    // 换块、跳转命中、撤销之后把活动块滚进视野；已经在视野里就不动，避免打字时页面乱跳
    LaunchedEffect(scrollNonce, activeIndex, bodyLoaded) {
        if (!bodyLoaded || scrollNonce == 0) return@LaunchedEffect
        val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == activeIndex }
        // 断点续写：块内偏移按像素补上，落点和上次退出时一致。
        // 用 scrollToItem 的第二个参数一次到位，不再单独调 scrollBy：
        // 目标块已经可见但需要块内偏移时，这一句同时把块顶摆到 -pixels
        val pixels = viewModel.consumeScrollPixels().coerceAtLeast(0)
        if (!visible || pixels > 0) {
            listState.scrollToItem(activeIndex.coerceAtLeast(0), pixels)
        }
    }

    Box(modifier = Modifier.fillMaxWidth().weight(1f).imePadding()) {
        // 系统光标手柄（光标下方那个水滴）不再绘制：把选择手柄颜色置透明。
        // 光标本身仍由下面的 EditorCaret 自绘，这里只去掉多出来的水滴，
        // 原生方条光标不恢复，避免又回到"比字高一截"的老问题。
        CompositionLocalProvider(
            LocalTextSelectionColors provides TextSelectionColors(
                handleColor = Color.Transparent,
                backgroundColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
            ),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .onSizeChanged { listHeightPx = it.height },
                // 与正文完全同一套内边距：首块与列表顶部对齐，末块留出键盘上方的余量
                contentPadding = PaddingValues(
                    start = bodyHorizontalPadding,
                    end = bodyHorizontalPadding,
                    top = 4.dp,
                    // 末块下面多让出底部工具栏的高度：滚到章末时最后一行停在栏上沿，不再被压住
                    bottom = 16.dp + bodyBottomPadding + toolbarInset,
                ),
            ) {
                items(count = blockCount, key = { it }) { index ->
                    val isActive = index == activeIndex
                    // 只在块内容真的变了（或从活动态退出）时重读一次文本：
                    // 打字过程中活动块走自己的输入框缓冲，这里不读块模型，避免整列表跟着重组
                    val blockText = remember(index, blocksVersion, isActive) { viewModel.textOf(index) }
                    EditorBlock(
                        index = index,
                        text = blockText,
                        isActive = isActive,
                        // 跨块选区按块加底色：只有可见的十几块会跟着选区变化重组一次
                        selected = viewModel.isBlockSelected(index),
                        activeSeed = activeSeed,
                        pendingCaret = pendingCaret,
                        trimTail = isActive && !visuals.autoBlankLine &&
                            viewModel.trimsTailNewline(index),
                        visuals = visuals,
                        viewModel = viewModel,
                        bodyStyle = bodyStyle,
                        inputTransformation = inputTransformation,
                        matches = findMatches,
                        activeMatch = activeMatch,
                        matchColor = matchColor,
                        activeMatchColor = activeMatchColor,
                        lineRuleEnabled = editorStyle.lineRuleEnabled,
                        lineRuleColor = lineRuleColor,
                        lineRuleAlpha = editorStyle.lineRuleAlpha,
                        lineRuleStyle = editorStyle.lineRuleStyle,
                        caretHeight = caretHeight,
                        blockScrollState = blockScrollState,
                        onCaretLine = { y ->
                            caretBottom.value = y
                            caretTick.value += 1
                        },
                    )
                }
            }
        }
        if (toolBarVisible) {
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
                    .fillMaxWidth()
                    // 量一次真实高度：光标跟随滚动要用它算下沿，写死数字会和实际栏高对不上
                    .onSizeChanged { bottomOverlayPx = it.height },
            )
        }
        // 粘贴导入横幅：上百万字要分帧灌进块模型，进度顶在正文上沿，用户能看见还在写
        val importing = importProgress
        if (importing != null) {
            EditorImportBanner(
                percent = importing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(innerPadding)
                    .padding(top = BODY_OVERLAY_PADDING_DP.dp),
            )
        }
        // 跨块选区操作条：选区只对齐块边界，复制、剪切、删除都只碰这一条区间
        val blockSelection = selection
        if (blockSelection != null && importing == null) {
            val noticeCopied = stringResource(R.string.editor_selection_copied)
            val noticeCut = stringResource(R.string.editor_selection_cut_done)
            val noticeDeleted = stringResource(R.string.editor_selection_deleted)
            val noticeTooLong = stringResource(R.string.editor_selection_too_long)
            EditorSelectionBar(
                summary = stringResource(
                    R.string.editor_selection_summary,
                    selectedBlockCount,
                    blockSelection.length.toString(),
                ),
                onCopy = {
                    // 复制前才把区间拼成整串，日常不持有整章副本；超上限就提示缩小范围
                    val text = viewModel.selectionText()
                    if (text == null) {
                        onNotice(noticeTooLong)
                    } else {
                        clipboard.setPrimaryClip(ClipData.newPlainText("Yunmeng", text))
                        onNotice(noticeCopied)
                    }
                },
                onCut = {
                    val text = viewModel.selectionText()
                    if (text == null) {
                        onNotice(noticeTooLong)
                    } else {
                        clipboard.setPrimaryClip(ClipData.newPlainText("Yunmeng", text))
                        viewModel.deleteSelection()
                        onNotice(noticeCut)
                    }
                },
                onDelete = {
                    viewModel.deleteSelection()
                    onNotice(noticeDeleted)
                },
                onSelectAll = { viewModel.selectWholeChapter() },
                onClear = { viewModel.clearSelection() },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(innerPadding)
                    .padding(top = BODY_OVERLAY_PADDING_DP.dp),
            )
        }
        // 打字把光标顶出可视区下沿时把内容滚上来：回车换行、末行续写都不会再写到看不见的地方
        CaretAutoScroll(
            listState = listState,
            activeIndex = activeIndex,
            caretBottom = caretBottom,
            caretTick = caretTick,
            enabled = bodyLoaded,
            viewportHeightPx = listHeightPx,
            bottomInsetPx = if (toolBarVisible) bottomOverlayPx else 0,
        )
        EditorScrollHandle(
            listState = listState,
            accentColor = MaterialTheme.colorScheme.primary,
            totalChars = totalChars,
            charStartOf = { index -> viewModel.charStartOf(index) },
            onSeek = { fraction ->
                // 拖动过程中每帧都会回调，直接 scrollToItem 定位到对应块，不再逐块推算
                scrollScope.launch { listState.scrollToItem(viewModel.blockIndexAtFraction(fraction)) }
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(innerPadding)
                // 上下留出呼吸位，底部再让出工具栏高度：手柄不会被底部工具栏压住
                .padding(top = 10.dp, bottom = 10.dp + toolbarInset, end = SCROLL_HANDLE_END_GAP_DP.dp)
                .fillMaxHeight()
                .width(SCROLL_HANDLE_TOUCH_WIDTH_DP.dp),
        )
    }
}

/**
 * 一块正文。
 *
 * 活动块拿一个 [TextFieldState]，其余块是只读文本；点击非活动块时按点击位置算出块内偏移，
 * 把单活输入框挪过来，光标落在点到的那一个字上。
 */
@Composable
private fun EditorBlock(
    index: Int,
    text: String,
    isActive: Boolean,
    selected: Boolean,
    activeSeed: Long,
    pendingCaret: Int,
    trimTail: Boolean,
    visuals: BlockVisuals,
    viewModel: EditorViewModel,
    bodyStyle: TextStyle,
    inputTransformation: EditorInputTransformation,
    matches: FindMatches,
    activeMatch: FindMatch?,
    matchColor: Color,
    activeMatchColor: Color,
    lineRuleEnabled: Boolean,
    lineRuleColor: Color,
    lineRuleAlpha: Float,
    lineRuleStyle: com.Yunmeng.love.core.editor.EditorLineRuleStyle,
    caretHeight: Dp,
    blockScrollState: ScrollState,
    /** 光标行的块内底部坐标上报，外层据此做光标跟随滚动。 */
    onCaretLine: (Float) -> Unit,
) {
    // 本块在整章里的起点：前缀和是 O(1)，这里直接读而不是缓存，
    // 前面块的字数一变后面的起点就跟着动，缓存的旧起点会把命中高亮画到别处
    val blockStart = viewModel.startOfBlock(index)
    // 本块范围内的命中与当前命中：显示变换只认块内坐标，跨块命中按块切开各画各的
    val localMatches = remember(matches, blockStart, text.length) {
        val end = blockStart + text.length
        matches.matches.mapNotNull { match ->
            // 跨块的命中不整条丢掉：切出落在本块里的那一段，各块各画一截
            val from = maxOf(match.start, blockStart)
            val to = minOf(match.end, end)
            if (to > from) FindMatch(from - blockStart, to - blockStart) else null
        }
    }
    val localActiveMatch = remember(activeMatch, blockStart, text.length) {
        val match = activeMatch
        val end = blockStart + text.length
        if (match == null) {
            null
        } else {
            val from = maxOf(match.start, blockStart)
            val to = minOf(match.end, end)
            if (to > from) FindMatch(from - blockStart, to - blockStart) else null
        }
    }
    // 行间线条依赖本块真实排版结果，layout 结果只在绘制阶段读取，避免进排版循环
    val blockLayoutState = remember { mutableStateOf<TextLayoutResult?>(null) }
    // 专注模式：非当前块整体淡化，颜色直接压到正文样式上，
    // 比按范围加样式更省——整块都在焦点之外，没有「范围内」的部分要保留原色
    val itemStyle = remember(bodyStyle, visuals, isActive) {
        if (visuals.focusDimmed && !isActive) bodyStyle.copy(color = visuals.dimColor) else bodyStyle
    }

    // 选区底色按块铺：跨块选区只对齐块边界，一块要么整块在选区内、要么完全在外
    val selectionFill = MaterialTheme.colorScheme.primary.copy(alpha = SELECTION_FILL_ALPHA)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) selectionFill else Color.Transparent),
    ) {
        if (isActive) {
            ActiveBlock(
                index = index,
                seed = activeSeed,
                seedText = text,
                pendingCaret = pendingCaret,
                trimTail = trimTail,
                visuals = visuals,
                viewModel = viewModel,
                style = itemStyle,
                inputTransformation = inputTransformation,
                localMatches = localMatches,
                localActiveMatch = localActiveMatch,
                matchColor = matchColor,
                activeMatchColor = activeMatchColor,
                lineRuleEnabled = lineRuleEnabled,
                lineRuleColor = lineRuleColor,
                lineRuleAlpha = lineRuleAlpha,
                lineRuleStyle = lineRuleStyle,
                caretHeight = caretHeight,
                blockScrollState = blockScrollState,
                layoutState = blockLayoutState,
                onCaretLine = onCaretLine,
            )
        } else {
            InactiveBlock(
                index = index,
                text = text,
                visuals = visuals,
                viewModel = viewModel,
                style = itemStyle,
                localMatches = localMatches,
                localActiveMatch = localActiveMatch,
                matchColor = matchColor,
                activeMatchColor = activeMatchColor,
                lineRuleEnabled = lineRuleEnabled,
                lineRuleColor = lineRuleColor,
                lineRuleAlpha = lineRuleAlpha,
                lineRuleStyle = lineRuleStyle,
                layoutState = blockLayoutState,
            )
        }
    }
}

/**
 * 只读块：纯展示，不接输入。
 *
 * 用 `enabled = false` 的 [BasicTextField] 而不是只读文本：句首强调、对话高亮、命中高亮
 * 全都由显示变换插入的 Span 完成，必须走同一套 [androidx.compose.ui.text.input.OutputTransformation]
 * 才能和活动块排得一模一样；关掉交互后它只负责排版，点击由外层按位置接管。
 */
@Composable
private fun InactiveBlock(
    index: Int,
    text: String,
    visuals: BlockVisuals,
    viewModel: EditorViewModel,
    style: TextStyle,
    localMatches: List<FindMatch>,
    localActiveMatch: FindMatch?,
    matchColor: Color,
    activeMatchColor: Color,
    lineRuleEnabled: Boolean,
    lineRuleColor: Color,
    lineRuleAlpha: Float,
    lineRuleStyle: com.Yunmeng.love.core.editor.EditorLineRuleStyle,
    layoutState: MutableState<TextLayoutResult?>,
) {
    val transformation = remember(
        visuals,
        localMatches,
        localActiveMatch,
        matchColor,
        activeMatchColor,
    ) {
        EditorDisplayTransformation(
            firstLineIndentChars = visuals.indentChars,
            autoBlankLine = visuals.autoBlankLine,
            matches = localMatches,
            activeMatch = localActiveMatch,
            matchColor = matchColor,
            activeMatchColor = activeMatchColor,
            sentenceLeadStyle = visuals.sentenceLeadStyle,
            // 非当前块整块在专注范围之外：淡化交给正文颜色，句首与对话样式照常放大着色
            dialogueHighlight = visuals.dialogueHighlight && !visuals.focusDimmed,
            dialogueColor = visuals.dialogueColor,
        )
    }
    // 点击换算用：显示坐标到源坐标要反查一次插入点表，边打字边建太浪费，按块文本缓存
    val displayLayout = remember(text, visuals.indentChars, visuals.autoBlankLine) {
        EditorDisplayTransformation.displayLayoutOf(
            source = text,
            indentChars = visuals.indentChars,
            autoBlankLine = visuals.autoBlankLine,
        )
    }
    // 只读块也要有 TextFieldState：段首缩进、自动空一行、句首强调、对话高亮与命中高亮
    // 全都挂在 OutputTransformation 上，只有 state 形态的 BasicTextField 才吃这套变换，
    // 换成一串渲染好的纯文本就会和活动块排得不一样（字号放大、颜色全丢）
    val inertState = remember(text) { TextFieldState(initialText = text) }
    // 块的稳定标识：点块落位交给 ViewModel 时用它当锚点。块下标会随分裂合并整体平移，
    // 拿下标当锚点，上一块刚写完被切开就会点到隔壁那一块。
    // 这里每次都实时读：整章重编号会在文本不变的情况下改掉所有块的 pos，缓存住就会点到错块
    val blockPos = viewModel.posOf(index)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(index, text) {
                detectTapGestures(
                    // 长按选块：跨块选区以块为单位，连续长按几块就是选中一大段
                    onLongPress = { viewModel.selectBlock(blockPos) },
                    onTap = { position ->
                        val layout = layoutState.value
                        val displayOffset = layout?.getOffsetForPosition(position) ?: 0
                        // 显示坐标反查源坐标：插入点表把源坐标映射成显示坐标，
                        // 反过来二分查找满足 caretMap(s) <= 显示坐标 的最大 s
                        var low = 0
                        var high = text.length
                        while (low < high) {
                            val middle = (low + high + 1) ushr 1
                            if (displayLayout.caretMap(middle) <= displayOffset) {
                                low = middle
                            } else {
                                high = middle - 1
                            }
                        }
                        viewModel.activateAt(blockPos, low)
                    },
                )
            },
    ) {
        BasicTextField(
            state = inertState,
            modifier = Modifier.fillMaxWidth(),
            // 关掉交互：不接输入、不抢焦点、不抢点击，只负责排版
            enabled = false,
            textStyle = style,
            cursorBrush = SolidColor(Color.Transparent),
            lineLimits = TextFieldLineLimits.MultiLine(),
            outputTransformation = transformation,
            onTextLayout = { getResult -> layoutState.value = getResult() },
        )
        if (lineRuleEnabled) {
            EditorLineRules(
                layoutState = layoutState,
                scrollState = remember { ScrollState(0) },
                color = lineRuleColor,
                alpha = lineRuleAlpha,
                style = lineRuleStyle,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * 活动块：整章唯一一个真正可编辑的输入框。
 *
 * 缓冲里只有这一块的文本。每次改动先做成对符号回车的兜底修复，再整块提交进块模型，
 * 提交按最长公共前后缀算出真实改动区间，块模型那边也只脏这一块。
 */
@Composable
private fun ActiveBlock(
    index: Int,
    seed: Long,
    seedText: String,
    pendingCaret: Int,
    trimTail: Boolean,
    visuals: BlockVisuals,
    viewModel: EditorViewModel,
    style: TextStyle,
    inputTransformation: EditorInputTransformation,
    localMatches: List<FindMatch>,
    localActiveMatch: FindMatch?,
    matchColor: Color,
    activeMatchColor: Color,
    lineRuleEnabled: Boolean,
    lineRuleColor: Color,
    lineRuleAlpha: Float,
    lineRuleStyle: com.Yunmeng.love.core.editor.EditorLineRuleStyle,
    caretHeight: Dp,
    blockScrollState: ScrollState,
    layoutState: MutableState<TextLayoutResult?>,
    /** 光标行的块内底部坐标上报，外层据此做光标跟随滚动。 */
    onCaretLine: (Float) -> Unit,
) {
    // 缓冲跟着 seed 重建：换块、撤销、跳转命中都靠它把新的块文本灌进来
    val state = remember(seed) {
        val initial = if (trimTail && seedText.endsWith("\n")) seedText.dropLast(1) else seedText
        TextFieldState(initialText = initial)
    }
    // 登记给 ViewModel：符号栏与人名面板的程序化插入直接改这块缓冲，只有一条写入路径
    DisposableEffect(state, index) {
        viewModel.attachBuffer(index, state)
        onDispose { viewModel.detachBuffer(state) }
    }
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(seed) {
        val target = pendingCaret.coerceIn(0, state.text.length)
        if (state.selection.start != target || state.selection.end != target) {
            state.edit { selection = TextRange(target) }
        }
        if (viewModel.consumeFocus()) {
            runCatching { focusRequester.requestFocus() }
        }
    }
    // 每次改动都立刻提交：滚动把输入框移出组合、切后台、进程被杀都不会丢字。
    // 先做括号回车跳出的兜底（输入法直接落换行时显示变换来不及改），再整块提交。
    LaunchedEffect(state) {
        var lastText = state.text.toString()
        snapshotFlow { state.text.toString() to state.selection }.collect { (text, _) ->
            if (text != lastText) {
                lastText = text
                repairBracketExit(state)
            }
            val current = state.text.toString()
            // 块尾换行：块模型只认整块坐标，界面上被吃掉的这一个换行在这里补回来
            val full = if (trimTail && !current.endsWith("\n")) current + "\n" else current
            viewModel.onBufferTextChanged(state, index, full, state.selection)
        }
    }
    // 段首缩进和段间空行是显示层插进去的，源坐标换算成显示坐标才对得上排版；
    // 这张插入点表按块文本缓存，光标每次移动只查表，不重建
    val caretDisplayLayout by remember {
        derivedStateOf {
            EditorDisplayTransformation.displayLayoutOf(
                source = state.text.toString(),
                indentChars = visuals.indentChars,
                autoBlankLine = visuals.autoBlankLine,
            )
        }
    }
    // 光标行的块内底部坐标：回车换行、末行续写都会让这一行往下走，
    // 外层拿它判断光标有没有被挤出视口，再决定要不要把内容滚上来。
    // 排版结果也一起订阅：键盘弹起、块高变化后要重新报一次真实位置。
    LaunchedEffect(state, layoutState) {
        snapshotFlow {
            val layout = layoutState.value
            val bottom = if (layout == null) {
                -1f
            } else {
                val caret = state.selection.end.coerceIn(0, state.text.length)
                val displayOffset = caretDisplayLayout.caretMap(caret)
                layout.getCursorRect(
                    displayOffset.coerceIn(0, layout.layoutInput.text.length),
                ).bottom
            }
            // 文本长度也一起订阅：回车换行、块尾续写改的是行数，光标偏移可能原地不动，
            // 只看偏移会漏掉这一整类上报，外层就一直以为光标还在视野里
            bottom to state.text.length
        }.collect { (bottom, _) ->
            if (bottom >= 0f) onCaretLine(bottom)
        }
    }
    // 专注模式段落范围：只算这一块，块外的淡化由颜色直接处理
    val focusRange by remember(visuals) {
        derivedStateOf {
            if (!visuals.focusDimmed) {
                null
            } else {
                FocusModeEngine.computeParagraphRange(
                    source = state.text,
                    caret = state.selection.end,
                    enabled = true,
                )
            }
        }
    }
    val transformation = remember(
        visuals,
        localMatches,
        localActiveMatch,
        matchColor,
        activeMatchColor,
        focusRange,
    ) {
        EditorDisplayTransformation(
            firstLineIndentChars = visuals.indentChars,
            // 自动空一行：段落之间由显示层补一个空行，正文不多写任何字符，关掉立即还原
            autoBlankLine = visuals.autoBlankLine,
            matches = localMatches,
            activeMatch = localActiveMatch,
            matchColor = matchColor,
            activeMatchColor = activeMatchColor,
            sentenceLeadStyle = visuals.sentenceLeadStyle,
            dialogueHighlight = visuals.dialogueHighlight,
            dialogueColor = visuals.dialogueColor,
            focusRange = focusRange,
            dimColor = if (visuals.focusDimmed) visuals.dimColor else Color.Unspecified,
        )
    }
    Box(modifier = Modifier.fillMaxWidth()) {
        BasicTextField(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { focus ->
                    focused = focus.isFocused
                    if (focus.isFocused) viewModel.onBlockFocused(index)
                },
            textStyle = style,
            // 原生光标高度直接等于行高，配色透明后改用下面自绘的光标
            cursorBrush = SolidColor(Color.Transparent),
            lineLimits = TextFieldLineLimits.MultiLine(),
            outputTransformation = transformation,
            inputTransformation = inputTransformation,
            // 排版完成后取一次结果：行间线条与自绘光标都按这份结果定位
            onTextLayout = { getResult ->
                layoutState.value = getResult()
            },
        )
        if (focused) {
            EditorCaret(
                layoutState = layoutState,
                // 光标位置与正文改成 lambda，在光标层内部才真正读取：
                // 这一层因此不在父级作用域里订阅正文快照，敲字只重组光标自己
                caretOffset = { state.selection.end },
                sourceText = { state.text.toString() },
                indentChars = visuals.indentChars,
                autoBlankLine = visuals.autoBlankLine,
                scrollState = blockScrollState,
                color = MaterialTheme.colorScheme.primary,
                caretHeight = caretHeight,
                visible = true,
                modifier = Modifier.matchParentSize(),
            )
        }
        if (lineRuleEnabled) {
            EditorLineRules(
                layoutState = layoutState,
                scrollState = blockScrollState,
                color = lineRuleColor,
                alpha = lineRuleAlpha,
                style = lineRuleStyle,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * 成对符号回车跳出的兜底修复。
 *
 * 光标左边是刚落的换行、右侧同一行内有闭符号、左侧有对应开符号时，说明用户想在括号里换行
 * 却只想跳到闭符号右侧：删掉换行、光标落到闭符号右边。只认「前一个字符不是换行」的换行，
 * 避免把用户本来就想空出来的那一行吞掉。
 */
private fun repairBracketExit(state: TextFieldState) {
    val text = state.text
    val caret = maxOf(state.selection.start, state.selection.end)
    if (caret <= 0 || caret > text.length) return
    val newlineIndex = caret - 1
    if (text[newlineIndex] != '\n') return
    if (newlineIndex > 0 && text[newlineIndex - 1] == '\n') return
    val closeIndex = EditorBracketRule.exitCloseIndex(text, newlineIndex)
    if (closeIndex < caret) return
    state.edit {
        replace(newlineIndex, caret, "")
        selection = TextRange(closeIndex.coerceIn(0, length))
    }
}

/**
 * 块列表的滚动图标。
 *
 * 以前是贴边一根细条：浅色轨道槽配渐变滑块，用户反馈「还是会显示原来的」——
 * 细条再怎么加宽还是细条。这一版换掉形状：不画轨道，改成一颗浮在正文右侧的手柄，
 * 材质与底部工具栏同一套（surface 底色、圆角胶囊、投影），里面三条短杠当抓手，
 * 一眼能认出这是可以拖的滚动件，也不再和正文的字缝混在一起。
 *
 * 位置与长度仍按字数算：手柄长度取可见字数占整章字数的比例，落点按首块起点偏移换算，
 * 块长不均时手感与整篇滚动一致。手指热区比视觉宽一圈，按住放大提亮、投影加深；
 * 点一下或拖到哪儿就按整章进度定位到哪儿。
 */
@Composable
internal fun EditorScrollHandle(
    listState: LazyListState,
    /** 抓手颜色：主题色，按住时提亮到不透明。 */
    accentColor: Color,
    /** 整章字符数：手柄长度按字数算，块长不均匀也准。 */
    totalChars: Int,
    /** 第 index 块在整章里的起始偏移。 */
    charStartOf: (Int) -> Int,
    /** 点按或拖动时的定位回调，参数是 0..1 的整章进度。 */
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val info = listState.layoutInfo
    val visibleItems = info.visibleItemsInfo
    if (visibleItems.isEmpty() || totalChars <= 0) return
    val firstItem = visibleItems.first()
    val lastItem = visibleItems.last()
    val firstChar = charStartOf(firstItem.index)
    val endChar = if (lastItem.index >= info.totalItemsCount - 1) {
        totalChars
    } else {
        charStartOf(lastItem.index + 1)
    }
    val visibleChars = (endChar - firstChar).coerceAtLeast(1)
    // 长度比例按字数：一个超长块不会再让手柄看着很短、一拖就飞过去
    val ratio = (visibleChars.toFloat() / totalChars.toFloat()).coerceIn(0.02f, 1f)
    val scrollable = (totalChars - visibleChars).coerceAtLeast(1)
    val progress = if (totalChars <= visibleChars) {
        0f
    } else {
        (firstChar.toFloat() / scrollable.toFloat()).coerceIn(0f, 1f)
    }
    var pressed by remember { mutableStateOf(false) }
    // 按住时手柄变宽、抓手提亮、投影加深：手指一压就知道抓住了
    val emphasis by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "scrollHandleEmphasis",
    )
    val seekTo = { positionY: Float, height: Int ->
        if (height > 0) onSeek((positionY / height).coerceIn(0f, 1f))
    }
    BoxWithConstraints(
        modifier = modifier
            .pointerInput(totalChars) {
                detectTapGestures { offset -> seekTo(offset.y, size.height) }
            }
            .pointerInput(totalChars) {
                detectDragGestures(
                    onDragStart = { offset ->
                        pressed = true
                        seekTo(offset.y, size.height)
                    },
                    onDragEnd = { pressed = false },
                    onDragCancel = { pressed = false },
                    onDrag = { change, _ ->
                        change.consume()
                        seekTo(change.position.y, size.height)
                    },
                )
            },
    ) {
        val handleWidth = SCROLL_HANDLE_WIDTH_DP.dp +
            (SCROLL_HANDLE_DRAG_WIDTH_DP - SCROLL_HANDLE_WIDTH_DP).dp * emphasis
        val handleHeight = (maxHeight * ratio).coerceIn(SCROLL_HANDLE_MIN_HEIGHT_DP.dp, maxHeight)
        val handleTop = (maxHeight - handleHeight) * progress
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(y = handleTop)
                .size(handleWidth, handleHeight),
            shape = RoundedCornerShape(handleWidth / 2),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 2.dp,
            shadowElevation = 6.dp + 4.dp * emphasis,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // 三条短杠：拖动抓手的通用语言，比一根发光细线更容易认出来
                val barWidth = size.width * 0.44f
                val barHeight = 2.dp.toPx()
                val barGap = 3.5.dp.toPx()
                val stackHeight = barHeight * 3 + barGap * 2
                var barTop = (size.height - stackHeight) / 2f
                repeat(3) {
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.72f + 0.28f * emphasis),
                        topLeft = Offset((size.width - barWidth) / 2f, barTop),
                        size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barHeight / 2f),
                    )
                    barTop += barHeight + barGap
                }
            }
        }
    }
}

/** 滚动图标的视觉宽度，与按住时的宽度。 */
private const val SCROLL_HANDLE_WIDTH_DP = 20

private const val SCROLL_HANDLE_DRAG_WIDTH_DP = 24

/** 手指热区宽度：比视觉宽出一圈，窄手柄也抓得住。 */
private const val SCROLL_HANDLE_TOUCH_WIDTH_DP = 32

/** 手柄最短高度：再短就抓不住了。 */
private const val SCROLL_HANDLE_MIN_HEIGHT_DP = 56

/** 手柄离正文右边缘的距离。 */
private const val SCROLL_HANDLE_END_GAP_DP = 2

/**
 * 光标跟随：打字把光标行顶出可视区下沿时，把列表往上滚到刚好露出光标行。
 *
 * 只在光标上报过（[caretTick] 递增）时判定，用户自己往上翻看前文不会被拽回光标处；
 * 一块就有几千字、比视口高得多，按「块底」判定会一直误滚，所以位置一律按光标行真实坐标算。
 */
@Composable
private fun CaretAutoScroll(
    listState: LazyListState,
    activeIndex: Int,
    caretBottom: MutableState<Float>,
    caretTick: MutableState<Int>,
    enabled: Boolean,
    /** 列表自身高度，与 item offset 同一个坐标系。 */
    viewportHeightPx: Int,
    /** 底部被浮层（工具栏）占掉的高度。 */
    bottomInsetPx: Int,
) {
    // 常驻协程只按 listState 起一次，换块、键盘弹起都不能让闭包抓着旧参数走，
    // 所以这三个值统一走 rememberUpdatedState 取最新的
    val latestIndex = rememberUpdatedState(activeIndex)
    val latestViewport = rememberUpdatedState(viewportHeightPx)
    val latestInset = rememberUpdatedState(bottomInsetPx)
    if (!enabled || viewportHeightPx <= 0) return
    val gapPx = with(LocalDensity.current) { CARET_FOLLOW_GAP_DP.dp.toPx() }
    // 收集放在常驻协程里：连着敲字时上一次滚动还在跑，不能被下一次上报直接取消掉。
    // 视口高度与工具栏高度也进信号：软键盘弹起、工具栏换行都会改可视下沿，
    // 光标没动却已经被挡住了，这一版必须再校验一次，不能干等下一个字。
    LaunchedEffect(listState) {
        snapshotFlow {
            CaretFollowSignal(
                tick = caretTick.value,
                caretInBlock = caretBottom.value,
                viewport = latestViewport.value,
                inset = latestInset.value,
            )
        }.collect { signal ->
            if (signal.tick <= 0 || signal.caretInBlock < 0f) return@collect
            val item = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == latestIndex.value }
                ?: return@collect
            val caretY = item.offset + signal.caretInBlock
            val bottomLimit = signal.viewport - signal.inset - gapPx
            // 直接摆位而不是补差额：位置由「光标行应停在下沿」一步算出，
            // 连续回车时不会被上一次还没跑完的滚动吃掉半截；
            // 已经滚到内容底部时这一句是幂等的，不会来回抖
            if (caretY > bottomLimit + 0.5f) {
                listState.scrollToItem(
                    index = latestIndex.value,
                    scrollOffset = (bottomLimit - signal.caretInBlock).roundToInt(),
                )
            } else if (caretY < 0f) {
                listState.scrollToItem(
                    index = latestIndex.value,
                    scrollOffset = (gapPx - signal.caretInBlock).roundToInt(),
                )
            }
        }
    }
}

/** 光标跟随的输入信号：光标位置、视口高度、底部浮层高度，任何一项变化都要重算一次。 */
private data class CaretFollowSignal(
    val tick: Int,
    val caretInBlock: Float,
    val viewport: Int,
    val inset: Int,
)

/** 光标跟随滚动时，光标行与可视区下沿留的余量。 */
private const val CARET_FOLLOW_GAP_DP = 8

/** 正文区顶部浮条（选区操作条、导入横幅）离正文上沿的距离。 */
private const val BODY_OVERLAY_PADDING_DP = 6

/**
 * 跨块选区操作条。
 *
 * 千万字正文里拖选整章不现实，选区按块边界成立：长按选中一块，继续长按相邻块就是并集。
 * 操作条只说清选了多少，按钮都作用在这一条区间上，不复制正文本身。
 */
@Composable
private fun EditorSelectionBar(
    summary: String,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = summary,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCopy) { Text(stringResource(R.string.editor_selection_copy)) }
                TextButton(onClick = onCut) { Text(stringResource(R.string.editor_selection_cut)) }
                TextButton(onClick = onDelete) { Text(stringResource(R.string.editor_selection_delete)) }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onSelectAll) { Text(stringResource(R.string.editor_selection_all)) }
                TextButton(onClick = onClear) { Text(stringResource(R.string.editor_selection_clear)) }
            }
        }
    }
}

/** 粘贴导入进度：百分比按已挂载字数算，导入期间正文下方照常可以滚。 */
@Composable
private fun EditorImportBanner(
    percent: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
    ) {
        Text(
            text = stringResource(R.string.editor_import_progress, percent),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
