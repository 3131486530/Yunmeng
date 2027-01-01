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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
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
import com.Yunmeng.love.core.editor.EditorDisplayLayoutCache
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
    // 活动块自己的滚动状态：块比一屏高时，块内由它来滚，外层列表只负责把这块摆进视野。
    // 光标与行线的自绘位置都按这个值做偏移，所以光标跟随不再依赖任何坐标换算
    val blockScrollState = remember { ScrollState(0) }
    // 底部工具栏压在正文上层：光标不能被它挡住，跟随滚动时要把这块高度让出来
    val bottomOverlayPx = remember { mutableStateOf(0) }
    // 列表视口高度：活动块的最大高度按它算，块比它高就改为块内滚动
    val listHeightPx = remember { mutableStateOf(0) }
    val caretTick = remember { mutableStateOf(0) }
    // 章末滚底的独立信号：只有新增换行或光标刚落到块尾时才递增，普通打字不动它
    val tailTick = remember { mutableStateOf(0) }
    // 光标是否停在活动块的最末尾：只由「改一个字就立刻提交块模型」那条保存链路顺路上报，
    // 不掺任何布局测量与坐标换算。章末回车换行时，「活动块是最后一块」+「光标在块尾」
    // 两个条件就足以确定唯一落点——列表最底部，因此这一路径能绕开前几版反复失效的坐标推算
    val caretAtEnd = remember { mutableStateOf(false) }
    // 底部工具栏是否压在正文上：光标跟随与列表底部留白都要让出它的高度
    val toolBarVisible = !minimalMode && (inputSettings.symbolBarVisible || quickActions.isNotEmpty())
    val toolbarInset = if (toolBarVisible) {
        with(LocalDensity.current) { bottomOverlayPx.value.toDp() }
    } else {
        0.dp
    }

    // 活动块的最大高度：块比一屏高时，块内改成自己滚动。LazyColumn 表达不了「块内负偏移」，
    // 块高一旦超过视口，它把光标露出来的能力就到头了（块顶对齐是它能给出的极限），
    // 只能把这一步交给块内的滚动容器——那里能滚任意偏移，光标一定看得见
    // 列表还没量到高度的那一帧，用窗口高度兜底。
    // LazyColumn 给每一项的最大高度约束是无穷大，块内那个 Modifier.verticalScroll
    // 只要从上层拿到无穷大最大高度就会直接抛
    // IllegalStateException: Vertically scrollable component was measured with an
    // infinity maximum height constraints（5.13.108 实机崩溃即此）
    val windowHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val listHeightDp = with(LocalDensity.current) { listHeightPx.value.toDp() }
    val activeMaxHeight = if (listHeightPx.value > 0) listHeightDp else windowHeightDp

    // 换块时清掉上一块的光标位置与块内滚动量：新块的落点从块顶开始，
    // 残留的旧滚动量会把新块摆到中间去
    LaunchedEffect(activeIndex) {
        caretAtEnd.value = false
        blockScrollState.scrollTo(0)
    }

    // 换块、跳转命中、撤销之后把活动块滚进视野；已经在视野里就不动，避免打字时页面乱跳。
    // 块内偏移（断点续写）交给 blockScrollState，这里只负责把这整块摆到视野里
    LaunchedEffect(scrollNonce, activeIndex, bodyLoaded) {
        if (!bodyLoaded || scrollNonce == 0) return@LaunchedEffect
        val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == activeIndex }
        val pixels = viewModel.consumeScrollPixels().coerceAtLeast(0)
        if (!visible || pixels > 0) {
            listState.scrollToItem(activeIndex.coerceAtLeast(0), 0)
            if (pixels > 0) blockScrollState.scrollTo(pixels)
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
                    // 底部工具栏的让位必须做成列表自己的高度损失，不能塞进 contentPadding。
                    // 塞进去的话 LazyList 认为视口一直到屏幕最底，它自带的「把光标露出来」
                    // 和我们的判定都会把目标算在工具栏下面，光标明明被压住却判成可见
                    .padding(bottom = toolbarInset)
                    .fillMaxSize()
                    .onGloballyPositioned { coords -> listHeightPx.value = coords.size.height },
                // 与正文完全同一套内边距：首块与列表顶部对齐，末块留出键盘上方的余量
                contentPadding = PaddingValues(
                    start = bodyHorizontalPadding,
                    end = bodyHorizontalPadding,
                    top = 4.dp,
                    bottom = 16.dp + bodyBottomPadding,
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
                        maxActiveHeight = activeMaxHeight,
                        // 文本变化通道：挂在「每改一个字都立刻提交块模型」这条保存链路上，
                        // 只报光标是否在块尾，不读任何测量结果。保存能用，这条信号就一定能到
                        onCaretAtEnd = { atEnd ->
                            caretAtEnd.value = atEnd
                            caretTick.value += 1
                        },
                        onTailEdit = { tailTick.value += 1 },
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
                    .onSizeChanged { bottomOverlayPx.value = it.height },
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
        // 打字把光标顶出可视区时把内容滚上来。块内那段由活动块自己的滚动容器负责
        // （它在任何偏移下都能把光标露出来），这里只处理外层：章末推到底、活动块整块摆进视野
        CaretAutoScroll(
            listState = listState,
            activeIndex = activeIndex,
            // 整章最后一块的下标，以及活动块是不是最后一块：章末光标直接推到列表最底
            lastIndex = (blockCount - 1).coerceAtLeast(0),
            isLastBlock = blockCount > 0 && activeIndex == blockCount - 1,
            caretAtEnd = caretAtEnd,
            caretTick = caretTick,
            // 章末滚底走独立的低频信号，普通打字只递增 caretTick，不会去碰列表滚动
            tailTick = tailTick,
            enabled = bodyLoaded,
            blockScrollState = blockScrollState,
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
    /** 活动块的最大高度：块比一屏高时块内自己滚，光标才不会掉到视口外。 */
    maxActiveHeight: Dp,
    /** 文本变化时上报光标是否停在块尾：章末滚底走这条通道，完全不依赖布局测量。 */
    onCaretAtEnd: (Boolean) -> Unit,
    /** 新增换行或光标刚落到块尾时上报：只有它触发章末滚底。 */
    onTailEdit: () -> Unit,
) {
    // 本块在整章里的起点：前缀和是 O(1)，这里直接读而不是缓存，
    // 前面块的字数一变后面的起点就跟着动，缓存的旧起点会把命中高亮画到别处
    val blockStart = viewModel.startOfBlock(index)
    // 本块范围内的命中与当前命中：显示变换只认块内坐标，跨块命中按块切开各画各的。
    // 命中表按起点升序且互不重叠，这里用二分找出与本块相交的那一段，
    // 不再对整张命中表逐条判一遍：单字查询两万条命中时，
    // 原来每个可见块每次重组都要扫两万次并建两万个临时区间。
    val localMatches = remember(matches, blockStart, text.length) {
        val end = blockStart + text.length
        val all = matches.matches
        val first = firstMatchEndingAfter(all, blockStart)
        if (first >= all.size || all[first].start >= end) {
            emptyList()
        } else {
            val result = ArrayList<FindMatch>(4)
            var cursor = first
            while (cursor < all.size && all[cursor].start < end) {
                val match = all[cursor]
                // 跨块的命中不整条丢掉：切出落在本块里的那一段，各块各画一截
                val from = maxOf(match.start, blockStart)
                val to = minOf(match.end, end)
                if (to > from) result.add(FindMatch(from - blockStart, to - blockStart))
                cursor++
            }
            result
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
                maxHeight = maxActiveHeight,
                onCaretAtEnd = onCaretAtEnd,
                onTailEdit = onTailEdit,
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
    /** 本块最大高度：块比一屏高时块内自己滚，光标不会被挤出可视区。 */
    maxHeight: Dp,
    /** 文本变化时上报光标是否停在块尾。 */
    onCaretAtEnd: (Boolean) -> Unit,
    /** 光标刚落到块尾、或块内换行数变化时上报：只有它触发章末滚底。 */
    onTailEdit: () -> Unit,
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
        var lastAtEnd = false
        var lastNewlines = newlineCount(lastText)
        // 快照里带上整块文本与选区：等长替换（选中一个字改成另一个字）块长不变，
        // 只按块长做信号会漏掉这种改动，块模型就会停在旧文本上。
        // 文本在快照里取一次就够，协程里直接复用，不再进来再拼第二份——
        // 原来每按一键要做两次整块拷贝。
        snapshotFlow { state.text.toString() to state.selection }.collect { (current, selection) ->
            val previousNewlines = lastNewlines
            if (current != lastText) {
                // 换行数跟着改动区间增量修正，不再每键重扫整块
                lastNewlines += newlineDelta(lastText, current)
                lastText = current
                repairBracketExit(state)
            }
            // 块尾换行：块模型只认整块坐标，界面上被吃掉的这一个换行在这里补回来
            val full = if (trimTail && !current.endsWith("\n")) current + "\n" else current
            viewModel.onBufferTextChanged(state, index, full, selection)
            // 光标是不是停在块尾：只读缓冲区自身，与布局、滚动位置都无关。
            // 这条协程每次改动都会走（块模型的保存就靠它），所以章末回车的信号一定送得到，
            // 不会像坐标上报那样一旦过期就整条链路失灵
            val atEnd = selection.end >= current.length
            onCaretAtEnd(atEnd)
            // 章末滚底只在「真的多了一行」或「光标刚刚落到块尾」时做一次。
            // 若每敲一个字都去推列表最底，就会与输入框自己的 bringIntoView 动画
            // 反复抢同一段滚动，实机表现是文末的字一上一下地抖
            if (atEnd != lastAtEnd || lastNewlines != previousNewlines) {
                lastAtEnd = atEnd
                onTailEdit()
            }
        }
    }
    // 块内滚动交给 Compose 自己：BasicTextField 在选区或文本变化时会把自己的光标矩形
    // bringIntoView 一遍，外层 verticalScroll 收到请求就滚到「光标刚好露出」。
    // 这里绝不能再手写一套 scrollTo——两套目标偏移量不同，一边动画一边瞬移，
    // 实机就是光标跟着字一上一下地抖。5.13.107 手写的那段块内跟随因此整体删除，
    // 连带只为它服务的显示坐标插入点表也一起删掉
    // 块内滚动容器的最大高度必须是有限值：上层一旦给无穷大，Compose 的
    // verticalScroll 在测量阶段就会抛异常。这里再兜一层，未指定或无穷大时退回窗口高度
    val boundedMaxHeight = if (maxHeight.value.isFinite() && maxHeight.value > 0f) {
        maxHeight
    } else {
        LocalConfiguration.current.screenHeightDp.dp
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
    // 显示布局缓存：变换在测量阶段扫出来的插入点表留一份给光标图层，
    // 同一个键的正文不必被扫两遍、两套坐标数组各建一次
    val displayLayoutCache = remember { EditorDisplayLayoutCache() }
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
            layoutCache = displayLayoutCache,
        )
    }
    // 块内滚动容器：活动块高度封顶在一屏以内，超出的部分由它自己滚。
    // 「光标一定看得见」这件事在这里解决——块内偏移可以取任意值，光标行总能被挪进可视区。
    // 换成外层 LazyColumn 做不到这一点：它只能表达「块顶相对视口顶 ≥ 0」的偏移，
    // 块比一屏高时就只剩块顶对齐这一个极限位置，块中间的内容怎么都露不出来。
    // 外层框就是这块的可视区（内容不足一屏时等于内容高），内层才是滚动容器，
    // 光标与行线画在外层、按块内滚动量做偏移，不会跟着正文被滚走也不会错位
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = boundedMaxHeight),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(blockScrollState),
        ) {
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
        }
        if (focused) {
            EditorCaret(
                layoutState = layoutState,
                // 光标位置与正文改成 lambda，在光标层内部才真正读取：
                // 这一层因此不在父级作用域里订阅正文快照，敲字只重组光标自己
                caretOffset = { state.selection.end },
                // 传 CharSequence 而不是 toString()：每键一次整块字符串复制没有必要，
                // 缓存比对与坐标换算都能直接在缓冲视图上做
                sourceText = { state.text },
                indentChars = visuals.indentChars,
                autoBlankLine = visuals.autoBlankLine,
                layoutCache = displayLayoutCache,
                // 块内滚动量：这一层固定盖在可视区上，靠它把光标画到滚动后的真实位置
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
 * 章末滚到最底时用的偏移量：比任何一块的高度都大得多，
 * 由 [LazyListState] 自己夹到最大可滚位置，因此不必知道块到底有多高。
 */
private const val LAST_BLOCK_TAIL_OFFSET = 1_000_000

/**
 * 光标跟随：外层只做两件事——章末把列表推到底、活动块被视口遮住时把它摆回来。
 *
 * 块内的光标一定看得见这件事交给活动块自己的滚动容器：那里的偏移可以取任意值，
 * 而 [LazyListState] 只能表达「块顶相对视口顶 ≥ 0」的偏移。块高一旦超过视口，
 * 绝对定位能给到的极限就是块顶对齐视口顶，块中间几十行的地方怎么都露不出来——
 * 这正是前几版按坐标反复硬算始终没修好的根因。
 *
 * 两条触发通道都是低频的：章末滚底只认 [tailTick]（新增换行或光标刚落到块尾），
 * 活动块摆回只认 [caretTick] 且要求它确实不可见。用户自己上下翻看前文绝不去拽列表，
 * 普通打字也不会每敲一个字就抢一次滚动——5.13.107 每键都按坐标推一次，
 * 与输入框自己的 bringIntoView 动画互相覆盖，实机就是光标跟着字抖。
 * 这里也不再订阅任何滚动位置：手指刚滑一下就被判成光标离开视野、立刻拽回光标处，
 * 实机表现就是整章滑不动。
 */
@Composable
private fun CaretAutoScroll(
    listState: LazyListState,
    /** 活动块下标。 */
    activeIndex: Int,
    /** 整章最后一块的下标。 */
    lastIndex: Int,
    /** 活动块是不是整章最后一块。 */
    isLastBlock: Boolean,
    /** 光标是否停在活动块最末尾。 */
    caretAtEnd: MutableState<Boolean>,
    /** 编辑序号：每次改动递增，只用来判断活动块是否被滚出了视野。 */
    caretTick: MutableState<Int>,
    /** 章末序号：只有新增换行或光标刚落到块尾才递增，章末滚底只认它。 */
    tailTick: MutableState<Int>,
    enabled: Boolean,
    /** 活动块自己的滚动状态：章末要把块内也一起滚到底，光标才真的落在屏幕最下。 */
    blockScrollState: ScrollState,
) {
    if (!enabled) return
    // 常驻协程只起一次，块下标要按最新值读，不能把第一次的捕获值用到老
    val latestIndex = rememberUpdatedState(activeIndex)
    val latestLastIndex = rememberUpdatedState(lastIndex)
    val latestIsLast = rememberUpdatedState(isLastBlock)

    // 第一条：章末滚底。只在「真的多了一行」或「光标刚落到块尾」时触发一次，
    // 已经到底就一步都不动。普通打字不产生任何外层滚动动作，
    // 因此不会与输入框自己的 bringIntoView 动画抢同一段滚动——那正是抖动的来源
    LaunchedEffect(listState, "tail") {
        snapshotFlow { tailTick.value }.collect { tick ->
            if (tick <= 0) return@collect
            if (!latestIsLast.value || !caretAtEnd.value) return@collect
            if (!listState.canScrollForward) return@collect
            val last = latestLastIndex.value.coerceAtLeast(0)
            listState.scrollToItem(last, LAST_BLOCK_TAIL_OFFSET)
            // 新行的高度与可滚范围要下一帧才重算，再确认一次；
            // 块内也一起滚到底：最后一行落在块底，块不滚到底光标就在块内看不见的地方
            withFrameNanos { }
            if (blockScrollState.value != blockScrollState.maxValue) {
                blockScrollState.scrollTo(blockScrollState.maxValue)
            }
            if (listState.canScrollForward) {
                listState.scrollToItem(last, LAST_BLOCK_TAIL_OFFSET)
            }
        }
    }

    // 第二条：活动块整块被滚出视野时把它摆回来。只在编辑发生且确实看不见时动一次；
    // 块已经可见就一律不插手，块内的光标由输入框自己的 bringIntoView 负责露出来
    LaunchedEffect(listState, "reveal") {
        snapshotFlow { caretTick.value }.collect { tick ->
            if (tick <= 0) return@collect
            val index = latestIndex.value.coerceAtLeast(0)
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == index }
            if (!visible) listState.scrollToItem(index, 0)
        }
    }
}

/** 统计换行数量：给章末滚底判断「是不是真的多了一行」用。 */
private fun newlineCount(text: CharSequence): Int {
    var count = 0
    for (index in 0 until text.length) {
        if (text[index] == '\n') count += 1
    }
    return count
}

/**
 * 两版文本之间的换行数差值：只数改动的那一小段。
 *
 * 打字时新旧文本只有一两个字符不同，先剥掉公共前缀与公共后缀，剩下的区间才是真正的改动，
 * 于是换行数可以增量维护，不必每按一键把整块正文重扫一遍。
 * 结果与直接对 [after] 调用 [newlineCount] 再相减完全一致。
 */
private fun newlineDelta(before: String, after: String): Int {
    val max = minOf(before.length, after.length)
    var prefix = 0
    while (prefix < max && before[prefix] == after[prefix]) prefix += 1
    var suffix = 0
    while (suffix < max - prefix &&
        before[before.length - 1 - suffix] == after[after.length - 1 - suffix]
    ) {
        suffix += 1
    }
    var delta = 0
    for (index in prefix until before.length - suffix) {
        if (before[index] == '\n') delta -= 1
    }
    for (index in prefix until after.length - suffix) {
        if (after[index] == '\n') delta += 1
    }
    return delta
}

/**
 * 二分找出第一条「结束位置越过 [offset]」的命中。
 *
 * 命中表由 [FindReplaceEngine.findAll] 升序产出且互不重叠，因此 `end > offset` 单调，
 * 可以二分定位本块要画的第一个命中，之后的块从这一条起扫即可。
 */
private fun firstMatchEndingAfter(matches: List<FindMatch>, offset: Int): Int {
    var low = 0
    var high = matches.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (matches[mid].end <= offset) low = mid + 1 else high = mid
    }
    return low
}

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
