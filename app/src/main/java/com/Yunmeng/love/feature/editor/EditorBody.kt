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
import androidx.compose.foundation.text.BasicText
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
import com.Yunmeng.love.core.editor.EditorRenderCache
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

    // 只读块的渲染成果缓存：块项离开视野后组合被销毁、remember 随之作废，
    // 滚回来又要整块重扫一遍、重新上色、重新拼一份着色正文。
    // 这份成果只取决于「本块正文 + 显示设置」，这里按块身份留一份，来回翻看就不必重算
    val renderCache = remember { EditorRenderCache() }

    val blockCount by viewModel.blockCount
    // 块版本不在这一层订阅：换块、导入、查找刷新、撤销重做都会推进它，
    // 在这里读等于让整个正文层连同 LazyColumn 一起重组一遍。
    // 真正需要跟着它变的是「每一块重读一次文本」，所以改到列表的每一项内部去读（见下）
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
                // 每块都是同一套排版，给一个统一的内容类型：滚动时复用离开视野的块节点，
                // 不按内容类型分类重建。正文层不再订阅块版本，改由每一项自己读
                // 列表项身份用块的稳定标识，不用下标：活动块写满上限会在光标一侧切一刀，
                // 新块插进列表中部，下标身份等于让插入点之后的每一块都改换门庭——
                // 它们的正文一个字没变，却被当成新项重建：remember 状态作废、派生值重建、
                // 无搜索命中的着色成果按错位下标取空。块数变化仍会重组这一层，key 取的是当下值
                items(
                    count = blockCount,
                    key = { viewModel.blockUidAt(it) },
                    contentType = { "editor-block" },
                ) { index ->
                    val blockUid = viewModel.blockUidAt(index)
                    val isActive = index == activeIndex
                    // 只在块内容真的变了（或从活动态退出）时重读一次文本：
                    // 打字过程中活动块走自己的输入框缓冲，这里不读块模型，避免整列表跟着重组
                    // 每块只订阅自己那一份内容版本：原来读的是整章共用的版本号，
                    // 敲一个字就让屏幕上的只读块全体重组——重取正文、重扫样式、重排版，
                    // 而它们一个字都没变。现在一次按键只牵动真正改过的那一块
                    // 版本号本身改成派生：块模型里不再每块挂一个快照状态（千万字章省下
                    // 十几万个对象），推进集中在一个共用信号上，这里派生一层取回本块的值——
                    // 别的块推进时这一层只重算一次、读数没变就照样不通知，重组范围不变
                    //
                    // 活动块反过来必须断掉这条订阅：它正在打字，正文由自己的输入缓冲自持，
                    // 块模型每键都会跟着变一次，再盯着版本号就等于每敲一个字把整块重跑一遍——
                    // 输入框、光标图层、行间线全部重新组合、重新装配修改器链，而屏幕上的字
                    // 本来就是输入框自己画出来的，这一遍什么都不用改。只有两件事需要立刻跟上：
                    // 换一代缓冲（换块、撤销、跳转、程序化插入，都经 seed 推进），以及查找高亮
                    // 要跟着刚敲进去的字实时挪位。前者靠 seed 重读种子正文，后者让活动块
                    // 在查找面板开着时照旧订阅版本号，两条路各自够用，平时一格都不读
                    val revisionState = remember(index, viewModel) {
                        derivedStateOf { viewModel.blockRevision(index) }
                    }
                    val findLive = findMatches.matches.isNotEmpty() || activeMatch != null
                    val blockRevision = if (isActive && !findLive) 0 else revisionState.value
                    // 种子正文只在这两条路上重读：活动块看 seed（打字本身不进这里），
                    // 别的块看自己的版本号。别的块推进时 seedKey 恒为 0，不会跟着重取正文
                    val seedKey = if (isActive) activeSeed else 0L
                    val blockText = remember(index, isActive, blockRevision, seedKey) {
                        viewModel.textOf(index)
                    }
                    EditorBlock(
                        index = index,
                        blockUid = blockUid,
                        text = blockText,
                        blockRevision = blockRevision,
                        renderCache = renderCache,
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
                            // 同值不写：连着打字时光标一直停在块尾，这个布尔多数帧根本没变，
                            // 以前每键都写一次 State，等于每键白叫醒两条盯着它的滚动通道
                            if (caretAtEnd.value != atEnd) caretAtEnd.value = atEnd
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
    /** 本块的稳定标识：列表项身份与只读块渲染成果的缓存键都挂它，切块后不会换人。 */
    blockUid: Long,
    text: String,
    /** 本块正文自己的版本号：只读块的渲染成果按它判是否还能复用。 */
    blockRevision: Int,
    /** 只读块渲染成果缓存：滚回来、切块回看都不必重算。 */
    renderCache: EditorRenderCache,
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
    // 本块在整章里的起点，只给查找高亮用：起点取决于前面所有块的长度，
    // 只有查找面板真的在画命中时才需要它。这时候顺手读一下整章版本号，让所有块一起失效——
    // 前面插入字后本块起点会动，不失效就会把高亮留在旧位置。不查找的时候这条路一次都不走，
    // 写作时的每一次按键就不必再牵连整屏块的起点重算与高亮切片
    val blockStart = if (matches.matches.isNotEmpty() || activeMatch != null) {
        viewModel.blocksVersion.value
        viewModel.startOfBlock(index)
    } else {
        0
    }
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
                blockUid = blockUid,
                text = text,
                blockRevision = blockRevision,
                renderCache = renderCache,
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
    /** 本块的稳定标识：渲染成果按它留一份，切块插入别的块不会顶掉本块那一份。 */
    blockUid: Long,
    text: String,
    /** 本块正文自己的版本号：缓存按它 + 正文指纹判断成果还能不能复用。 */
    blockRevision: Int,
    /** 只读块渲染成果缓存，滚回来、切块回看都不必重算。 */
    renderCache: EditorRenderCache,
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
    // 本块首行是否接着上一段排：块被硬切在段中间时不能把首行当新段首，
    // 否则一段正文被切成两截，后半截还会多出一个缩进与一行空行。
    // 判据是前一块末位那一个字符，所以依赖的是前一块自己的版本号——前块的收尾字符一变，
    // 本块首行的排法就跟着变（撤销、并段时才可能发生，正常打字只动自己）。
    // 可版本号是「前块每改一个字就变」的：直接在组合阶段读它，等于让本块被邻居的每一次
    // 标脏带着重组一遍（重取正文、重算样式、重走一遍列表项），而邻居打一个字时，
    // 本块这一行的排法一个字都没变。包成派生值后依赖变化只重算这个布尔，
    // 结果没变就一个字都不通知下游，邻居打字不再牵动本块
    val continuesParagraphState = remember(index, viewModel) {
        derivedStateOf {
            // 先把前块版本号读出来，派生值的依赖才挂得住
            viewModel.blockRevision(index - 1)
            viewModel.blockContinuesParagraph(index)
        }
    }
    val continuesParagraph by continuesParagraphState
    val transformation = remember(
        visuals,
        localMatches,
        localActiveMatch,
        matchColor,
        activeMatchColor,
        continuesParagraph,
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
            continuesParagraph = continuesParagraph,
        )
    }
    // 点击换算用：显示坐标到源坐标要反查一次插入点表。
    // 有查找命中时现算（命中区间随查询词与当前命中变，缓存只会不停失效）；
    // 没有命中时走整章共用的渲染成果缓存——块项离开视野后 remember 会作废，
    // 滚回来那一份成果其实和上次逐字相同，不必再把整块重扫一遍、重新上色
    val styled = remember(text, transformation, blockRevision, blockUid) {
        if (localMatches.isEmpty() && localActiveMatch == null) {
            renderCache.styledFor(
                blockUid = blockUid,
                revision = blockRevision,
                text = text,
                transformation = transformation,
            )
        } else {
            transformation.styledDisplay(text)
        }
    }
    // 插入点表随这份成果一起产出，点击反查直接用，不再为同一段正文扫第二遍
    val displayLayout = styled.layout
    // 只读块不再建输入框：一整套输入框（TextFieldState、缓冲区、撤销栈、输入会话、
    // 焦点与选区节点、上下文菜单）只是为了让 OutputTransformation 生效，滚动时每滑进
    // 一块就要新搭一遍。改成「把显示层要插入的空行与缩进、要着的颜色一次算成
    // AnnotatedString，再交给普通文本组件」——插入与着色和活动块读的是同一次扫描、
    // 同一套坐标换算（见 EditorDisplayTransformation.styledDisplay），
    // 所以排版、缩进、空行与颜色和活动块逐字一致，只是不再有输入管线的开销
    // 块的稳定标识：点块落位交给 ViewModel 时用它当锚点。块下标会随分裂合并整体平移，
    // 拿下标当锚点，上一块刚写完被切开就会点到隔壁那一块。
    // 这里每次都实时读：整章重编号会在文本不变的情况下改掉所有块的 pos，缓存住就会点到错块
    val blockPos = viewModel.posOf(index)
    // 行间线条只用行的上下沿：单独攒一份行几何，行数行高都没动的按键不换实例，
    // 画线那一层就不会跟着重绘（原来排版结果每键换一份，一屏的虚线每键重画一遍）
    val lineGeometry = remember { mutableStateOf<com.Yunmeng.love.core.editor.EditorLineGeometry?>(null) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(blockUid, text) {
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
        BasicText(
            text = styled.text,
            modifier = Modifier.fillMaxWidth(),
            // 排版样式与活动块同一份：字号、行高、字距、颜色都从这里来
            style = style,
            // 换行与裁切都按整段排：块高由排版结果决定，行间线再按布局结果画
            overflow = TextOverflow.Clip,
            softWrap = true,
            onTextLayout = { result ->
                layoutState.value = result
                // 只有真的换了行或行高变了才更新几何，行没动就原样留着，
                // 画线那一层看到同一个实例，不重绘
                if (lineRuleEnabled) {
                    lineGeometry.value = com.Yunmeng.love.core.editor.EditorLineGeometry.of(
                        lineGeometry.value,
                        result,
                    )
                }
            },
        )
        if (lineRuleEnabled) {
            EditorLineRules(
                layoutState = layoutState,
                geometry = lineGeometry,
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
    // 先做括号回车跳出的兜底（输入法直接落换行时显示变换来不及改），再提交进块模型。
    //
    // 正文与选区合成一条流。一次按键同时改这两样，拆成两条流的话每键要注册两次快照观察、
    // 发射两次、主线程协程恢复两次，而两边做的本来是同一件事的两半。
    // 合成一条之后，正文视图没换新的那一帧（纯挪光标、方向键、输入法调整组合区）
    // 连 onBufferChanged 都不进——那里面的整块前后缀比对、换行增量、撤销记账
    // 全是为正文变动准备的，光标挪一下并不需要。
    //
    // 键里必须带上 index：切刀之后这块缓冲会原地留下（不再推进 seed 重灌），
    // 而它在列表里的下标往后挪了一位。协程闭包里捕的是组合那一刻的 index，
    // 不跟着重启的话，之后每一键都会拿旧下标去比 activeIndex，提交全被挡掉——正文就丢字了
    LaunchedEffect(state, index, "text") {
        // 快照里只放缓冲区视图，不再为每键复制一份整块正文到快照值里。
        // 视图本身随正文改动换新，等长替换（选中一个字改成另一个字）也照样捕获得到；
        // 真正要比对时直接读这层视图，只有改动那一两个字会被取成字符串
        var lastText: CharSequence? = null
        var lastSelection: TextRange? = null
        var lastAtEnd = false
        snapshotFlow { state.text to state.selection }
            .collect { snapshot ->
                val buffer = snapshot.first
                val selection = snapshot.second
                // 正文视图没换新：这一次只动了光标或组合区，块模型那边一步都不必走
                val textChanged = buffer != lastText
                lastText = buffer
                // 组合串（拼音、假名）还在输入法手里，这一帧的正文不是最终的字，
                // 提交进块模型只是让逐键路径白跑一遍比对与记账，见 onBufferChanged 的说明。
                // 只认「组合区里确实有字」这一种，collapsed 的空组合区（部分输入法收尾时会
                // 留一个零长度组合）不算，那种情况下正文已经是要落下的字，必须照常提交
                if (textChanged) {
                    val commit = viewModel.onBufferChanged(
                        state = state,
                        index = index,
                        trimTail = trimTail,
                        composing = state.composition?.let { !it.collapsed } == true,
                    )
                    // 兜底修复的前提是「光标左边刚落了换行」，所以只有这次改动确实多出换行
                    // 才需要进去看一遍。删字、等长替换永远不成立，之前每键都调一次是白读正文
                    if (commit.newlineAdded) repairBracketExit(state)
                    // 章末滚底只在「真的多了一行」时做一次。若每敲一个字都去推列表最底，
                    // 就会与输入框自己的 bringIntoView 动画反复抢同一段滚动，
                    // 实机表现是文末的字一上一下地抖
                    if (commit.newlineAdded) onTailEdit()
                }
                // 选区真的换了才上报一次光标位置：onCaretMoved 内部本来就做同值短路，
                // 这里先挡一道，连那一次调用与状态读取都省掉
                if (selection != lastSelection) {
                    lastSelection = selection
                    viewModel.onCaretMoved(state, index)
                }
                // 光标是不是停在块尾：只读缓冲区自身，与布局、滚动位置都无关。
                // 这条协程每次改动都会走（块模型的保存就靠它），所以章末回车的信号一定送得到，
                // 不会像坐标上报那样一旦过期就整条链路失灵
                val atEnd = selection.end >= buffer.length
                onCaretAtEnd(atEnd)
                // 光标刚落到块尾也要推一次章末滚底：点一下正文、方向键挪到行末都会走到这里
                if (atEnd != lastAtEnd) {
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
    // 专注模式段落范围：只算这一块，块外的淡化由颜色直接处理。
    // 这里刻意不用 by 解构出值：一旦在组合阶段读它的值，正文每敲一个字都会让这个
    // 活动块的组合作用域作废重来（重建显示变换、重新组合输入框的全部参数、
    // 再带着新对象重测一遍），而这些活本来只有测量阶段才需要。
    // 所以只把取值函数交给显示变换，由它在 transformOutput 里按需读；
    // derivedStateOf 仍负责缓存，段落没变就不会重算
    val focusRangeState = remember(visuals) {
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
    val focusRangeOf = remember(focusRangeState) { ({ focusRangeState.value }) }
    // 显示布局缓存：变换在测量阶段扫出来的插入点表留一份给光标图层，
    // 同一个键的正文不必被扫两遍、两套坐标数组各建一次
    val displayLayoutCache = remember { EditorDisplayLayoutCache() }
    // 这两个参数值固定，但每次组合都新建实例的话引用每次都变，输入框会把它们当成
    // 新参数处理一遍；本层每次重组（换块、撤销、查找命中刷新、样式改动）都会走到，
    // 固定成同一实例可以让重组只做真正必要的事
    val transparentCursor = remember { SolidColor(Color.Transparent) }
    val multiLineLimits = remember { TextFieldLineLimits.MultiLine() }
    // 活动块首行是否接着上一段排：块被硬切在段中间时，首行不补缩进、不算句首。
    // 依赖前一块的版本号，前块收尾字符一变（撤销、并段）本块立刻按新关系重排；
    // 同样包成派生值——本块自己打字时标脏的是本块，可这条订阅挂在「前块版本号」上，
    // 读成派生布尔后，前块每键的版本推进只让派生值重算，结果不变就不重组本块
    val continuesParagraphState = remember(index, viewModel) {
        derivedStateOf {
            viewModel.blockRevision(index - 1)
            viewModel.blockContinuesParagraph(index)
        }
    }
    val continuesParagraph by continuesParagraphState
    // 行几何缓存：行数、行高都没动的按键不让画线那一层重绘
    val lineGeometry = remember { mutableStateOf<com.Yunmeng.love.core.editor.EditorLineGeometry?>(null) }
    val transformation = remember(
        visuals,
        localMatches,
        localActiveMatch,
        matchColor,
        activeMatchColor,
        focusRangeOf,
        continuesParagraph,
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
            focusRangeOf = focusRangeOf,
            dimColor = if (visuals.focusDimmed) visuals.dimColor else Color.Unspecified,
            layoutCache = displayLayoutCache,
            continuesParagraph = continuesParagraph,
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
                cursorBrush = transparentCursor,
                lineLimits = multiLineLimits,
                outputTransformation = transformation,
                inputTransformation = inputTransformation,
                // 排版完成后取一次结果：行间线条与自绘光标都按这份结果定位
                onTextLayout = { getResult ->
                    val result = getResult()
                    layoutState.value = result
                    // 行几何只认「行数或行高变了」：一个字落下而各行位置没动时，
                    // 这份几何保持同一个实例，画线那一层连重绘都不会发生
                    if (lineRuleEnabled && result != null) {
                        lineGeometry.value = com.Yunmeng.love.core.editor.EditorLineGeometry.of(
                            lineGeometry.value,
                            result,
                        )
                    }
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
                // 续接上一段时首行没有插入缩进，光标换算必须走同一套计划，否则会差一个缩进宽度
                startsMidParagraph = continuesParagraph,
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
                geometry = lineGeometry,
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
            // 连打时每敲一个字都去读一次布局信息是纯白费：活动块就在光标底下，必然可见。
            // 这里按「最后一次改动」去抖，打字放慢或停手之后再确认一次，语义仍是
            // 「整块被滚出视口就摆回来」，但按键那一帧上不再有任何布局读取与可见项扫描
            while (true) {
                val seen = caretTick.value
                delay(CARET_REVEAL_DEBOUNCE_MS)
                if (seen == caretTick.value) break
            }
            val index = latestIndex.value.coerceAtLeast(0)
            // 块项下标连续排列，首末可见项就是可见区间：不必对可见的十几个块逐个比对
            val visible = listState.layoutInfo.visibleItemsInfo.let { items ->
                items.isNotEmpty() && index >= items.first().index && index <= items.last().index
            }
            if (!visible) listState.scrollToItem(index, 0)
        }
    }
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
 * 活动块被滚出视口后的「摆回视野」去抖间隔。
 *
 * 连打时每次改动都会推进编辑序号，但活动块就在光标底下、必然可见，
 * 每键都去读布局信息再扫一遍可见项没有意义。等最后一次改动后安静这么久再确认一次，
 * 既不影响「翻看前文时不动列表」的既有语义，也把按键路径上的布局读取彻底去掉。
 */
private const val CARET_REVEAL_DEBOUNCE_MS = 140L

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
