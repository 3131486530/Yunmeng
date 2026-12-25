package com.Yunmeng.love.feature.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import com.Yunmeng.love.core.editor.EditorFrameStats
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.editor.EditorInputSettings
import com.Yunmeng.love.core.editor.EditorInputTransformation
import com.Yunmeng.love.core.editor.EditorLineRuleColor
import com.Yunmeng.love.core.editor.EditorPerfMonitor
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
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.FlowPreview::class)
@Composable
fun EditorScreen(
    novelId: Long,
    chapterId: Long,
    onBack: () -> Unit,
    onReadChapter: () -> Unit,
    onOpenOutline: () -> Unit = {},
    onOpenGraph: () -> Unit = {},
    onOpenChapter: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val container = application.container
    val viewModel: EditorViewModel = viewModel(
        key = "editor-$novelId-$chapterId",
        factory = viewModelFactory {
            initializer {
                EditorViewModel(
                    novelDao = container.novelDao,
                    chapterDao = container.chapterDao,
                    writingStatDao = container.writingStatDao,
                    novelId = novelId,
                    chapterId = chapterId,
                )
            }
        },
    )
    val chapter by viewModel.chapter.collectAsStateWithLifecycle()
    val liveWordCount by viewModel.wordCount.collectAsStateWithLifecycle()
    val saveState by viewModel.saveState.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val findMatches by viewModel.matches.collectAsStateWithLifecycle()
    val activeMatchIndex by viewModel.activeMatchIndex.collectAsStateWithLifecycle()
    val caseSensitive by viewModel.caseSensitive.collectAsStateWithLifecycle()

    val editorPreferences = remember(application) { EditorPreferences(application) }
    val paragraphPreferences = remember(application) { ParagraphFormatPreferences(application) }
    val cursorStore = remember(application) { EditorCursorStore(application) }
    val editorStyle by editorPreferences.style.collectAsStateWithLifecycle(initialValue = EditorStyle())
    val paragraphSettings by paragraphPreferences.settings
        .collectAsStateWithLifecycle(initialValue = ParagraphFormatSettings())
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()

    val appliedFormatMessage = stringResource(R.string.editor_format_applied)
    val emptyFormatMessage = stringResource(R.string.editor_format_empty)
    val unchangedFormatMessage = stringResource(R.string.editor_format_unchanged)
    val replacedOneMessage = stringResource(R.string.editor_replace_one_done)
    val noMatchMessage = stringResource(R.string.editor_find_none)
    val replaceDoneTemplate = stringResource(R.string.editor_replace_done)
    val emptyLineMessage = stringResource(R.string.editor_line_empty)
    val lineMoveEdgeMessage = stringResource(R.string.editor_line_move_edge)

    var showMoreMenu by remember { mutableStateOf(false) }
    var showStyle by remember { mutableStateOf(false) }
    var showNameGen by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    var showQuickConfig by remember { mutableStateOf(false) }

    val statusText = when (saveState) {
        SaveState.Idle -> ""
        SaveState.Pending -> stringResource(R.string.editor_status_pending)
        SaveState.Saving -> stringResource(R.string.editor_status_saving)
        SaveState.Saved -> stringResource(R.string.editor_status_saved)
    }
    val editorTitleLabel = stringResource(R.string.editor_title)
    val chapterTitleLabel = chapter?.title?.takeIf { it.isNotBlank() } ?: editorTitleLabel

    // 进页定位是否已经落地：定位完成之前正文层整体透明，由同位置的静态预览顶着。
    // 5.5.34/5.5.35 是「盖遮罩 + 等滚动范围出现再定位」，用户反馈等待太长、像卡了一下；
    // 这里不再遮、也不再等：进页先按上次的光标位置摆一段静态文字，正文在下面自己装载，
    // 装完直接把页面放到同一段文字的行首，然后换回真的正文。全程没有空屏，也没有可见滚动。
    var bodySettled by remember(chapterId) { mutableStateOf(false) }
    val leaveEditor = {
        viewModel.saveNow()
        val cursor = viewModel.textState.selection.end
        // 定位过程中的滚动值是中间值，此时退出不能拿它覆盖上次的位置
        if (bodySettled) {
            val scroll = scrollState.value
            scope.launch { cursorStore.save(chapterId, cursor, scroll) }
        }
        onBack()
    }
    BackHandler(onBack = leaveEditor)

    val bodyLoaded by viewModel.contentLoaded.collectAsStateWithLifecycle()
    // 顶栏字数：正文还在分批装载时直接显示整章字数，避免进页瞬间字数一路往上跳。
    // 装载完成后再切回实时统计，两者口径都是 TextMetrics.countWords。
    val settledWordCount = remember(chapter?.id, chapter?.content) {
        chapter?.content?.let { TextMetrics.countWords(it) }
    }
    val wordCount = if (bodyLoaded) liveWordCount else settledWordCount ?: liveWordCount

    // 上次退出的光标位置决定预览从正文哪一段开始，读一次就够。
    // 用路由里的 chapterId 直接读，不等章节实体落地，预览能更早铺上来。
    val savedPosition by produceState<EditorReadingPosition?>(null, chapterId) {
        value = cursorStore.positionOf(chapterId).first()
    }
    // 预览锚点：从光标往回退一小段再对齐到行首，保证预览首行是完整的一段
    val previewAnchor = remember(chapter?.content, savedPosition) {
        val content = chapter?.content
        if (content.isNullOrEmpty()) {
            0
        } else {
            val cursor = (savedPosition?.cursor ?: 0).coerceIn(0, content.length)
            var start = (cursor - PREVIEW_BACKTRACK_CHARS).coerceAtLeast(0)
            if (start > 0) {
                val lineStart = content.lastIndexOf('\n', start - 1)
                if (lineStart in 0 until cursor) start = lineStart + 1
            }
            start
        }
    }
    // 预览文本只取锚点之后的一小段，排版成本相当于几屏字，不碰整章。
    // 段首缩进在正文里是显示层插入的两个全角空格，预览也照同样规则补上，
    // 这样切回正文时段落起始位置完全一致，不会整体右移两字。
    val previewText = remember(chapter?.content, previewAnchor, savedPosition) {
        val content = chapter?.content
        when {
            content == null -> null
            // 位置还没读到时先不铺预览，避免先按开头铺一段再换成真正位置
            savedPosition == null -> null
            else -> {
                val end = (previewAnchor + PREVIEW_CHARS).coerceAtMost(content.length)
                if (previewAnchor >= end) {
                    null
                } else {
                    val indent = "\u3000".repeat(EditorStyle.PARAGRAPH_INDENT_CHARS)
                    val builder = StringBuilder(end - previewAnchor + 8)
                    content.substring(previewAnchor, end).split('\n').forEachIndexed { index, line ->
                        if (index > 0) builder.append('\n')
                        val atParagraphStart = if (index == 0) {
                            previewAnchor == 0 || content[previewAnchor - 1] == '\n'
                        } else {
                            true
                        }
                        if (atParagraphStart && line.isNotEmpty()) builder.append(indent)
                        builder.append(line)
                    }
                    builder.toString()
                }
            }
        }
    }

    // 整章装完后恢复光标；滚动定位交给正文区按预览锚点一次对齐，这里不再反复试位
    LaunchedEffect(chapter?.id, bodyLoaded, savedPosition) {
        if (!bodyLoaded) return@LaunchedEffect
        val cursor = savedPosition?.cursor ?: return@LaunchedEffect
        if (cursor > 0) viewModel.restoreCursor(cursor)
    }

    // 光标与滚动位置随手写随手记，避免退出时协程被取消导致丢失
    LaunchedEffect(chapterId) {
        snapshotFlow { viewModel.textState.selection.end to scrollState.value }
            .debounce(400L)
            .collect { (cursor, scroll) ->
                // 正文还在分批装载时正文长度一直在变，此时记下的位置没有意义，
                // 更不能把上一章节记下的位置覆盖成 0
                if (!viewModel.contentLoaded.value) return@collect
                // 定位过程中的滚动位置是中间值，记下来会把正确的目标位置冲掉
                if (!bodySettled) return@collect
                cursorStore.save(chapterId, cursor, scroll)
            }
    }

    // 专注模式段落范围、句首放大、查找与对话高亮这些只服务正文显示变换的状态，
    // 全部收进下面的 EditorBodyArea 内部：编辑器这一层不再读正文与光标，
    // 敲字时不会把顶栏、底栏、各面板一起拖着重组。
    val bodyColor = editorStyle.textColor.toColor(
        MaterialTheme.colorScheme.onSurface,
        editorStyle.textColorCustomArgb,
    )
    // 输入与快捷栏设置先订阅，段落缩进的字数额要跟着它走
    val inputSettings by editorPreferences.inputSettings
        .collectAsStateWithLifecycle(initialValue = EditorInputSettings())
    val quickActions by editorPreferences.quickActions
        .collectAsStateWithLifecycle(initialValue = EditorQuickAction.DEFAULT_ORDER)
    val appContext = LocalContext.current
    var fontLibraryVersion by remember { mutableStateOf(0) }
    val importedFonts = remember(appContext, fontLibraryVersion) {
        EditorFontCatalog.importedFonts(appContext)
    }

    val chapterHeaderFontFamily = remember(
        appContext,
        editorStyle.chapterHeaderFontId,
        fontLibraryVersion,
    ) {
        EditorFontCatalog.familyOf(appContext, editorStyle.chapterHeaderFontId)
    }
    val editorFontFamily = remember(appContext, editorStyle.fontId, fontLibraryVersion) {
        EditorFontCatalog.familyOf(appContext, editorStyle.fontId)
    }
    // 光标高度跟随文字实际绘制高度：去掉字体自带的上下留白，行高按字号与行高倍数居中，
    // 光标因此不会比文字高出一大截，正文顶部与底部的内边距也由布局决定而不是字体框。
    val cursorLineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    )
    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(
        color = bodyColor,
        fontFamily = editorFontFamily,
        fontSize = editorStyle.fontSizeSp.sp,
        // 行高为 0 表示交给字体自身行高，不作为倍率参与计算
        lineHeight = if (editorStyle.lineHeightMultiplier > 0f) {
            (editorStyle.fontSizeSp * editorStyle.lineHeightMultiplier).sp
        } else {
            TextUnit.Unspecified
        },
        letterSpacing = editorStyle.letterSpacingEm.em,
        textAlign = editorStyle.textAlign.toTextAlign(),
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = cursorLineHeightStyle,
    )
    // 标题与正文共用同一套光标度量，改字号时光标高度一起跟着变
    val titleTextStyle = MaterialTheme.typography.titleMedium.copy(
        fontFamily = chapterHeaderFontFamily,
        fontSize = editorStyle.chapterHeaderFontSizeSp.sp,
        fontWeight = FontWeight.SemiBold,
        color = editorStyle.chapterHeaderColor.toColor(
            MaterialTheme.colorScheme.primary,
            editorStyle.chapterHeaderCustomColorArgb,
        ),
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = cursorLineHeightStyle,
    )
    // 标题与正文共用同一套左右内边距，标题留在本层，正文编辑区自带内边距
    val bodyHorizontalPadding = editorStyle.horizontalPaddingDp.dp
    val importFontLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    EditorFontCatalog.importFont(appContext, uri)
                }
                if (imported != null) {
                    fontLibraryVersion++
                    editorPreferences.setFontId(EditorFontCatalog.idOf(imported))
                }
            }
        }
    }
    val inputTransformation = remember(inputSettings) { EditorInputTransformation(inputSettings) }
    val copyDoneMessage = stringResource(R.string.editor_copy_all_done)
    val copyEmptyMessage = stringResource(R.string.editor_copy_all_empty)
    // 快捷功能栏每一项都直接复用编辑器与作品层级已有的能力，不新开页面、不复制逻辑
    val handleQuickAction: (EditorQuickAction) -> Unit = { action ->
        when (action) {
            EditorQuickAction.NameGen -> showNameGen = true
            EditorQuickAction.Reader -> onReadChapter()
            EditorQuickAction.Outline -> onOpenOutline()
            EditorQuickAction.Graph -> onOpenGraph()
            EditorQuickAction.NewChapter -> viewModel.createChapter(onCreated = onOpenChapter)
            EditorQuickAction.CopyAll -> {
                val fullText = viewModel.textState.text.toString()
                if (fullText.isBlank()) {
                    scope.launch { snackbarHostState.showSnackbar(copyEmptyMessage) }
                } else {
                    appContext.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText(chapterTitleLabel, fullText))
                    scope.launch { snackbarHostState.showSnackbar(copyDoneMessage) }
                }
            }
            EditorQuickAction.Find -> showFind = true
            EditorQuickAction.Style -> showStyle = true
            EditorQuickAction.SymbolBar -> scope.launch {
                editorPreferences.setSymbolBarVisible(!inputSettings.symbolBarVisible)
            }
            EditorQuickAction.Undo -> viewModel.undo()
            EditorQuickAction.Redo -> viewModel.redo()
            EditorQuickAction.LineSelect -> if (!viewModel.selectCurrentLine()) {
                scope.launch { snackbarHostState.showSnackbar(emptyLineMessage) }
            }
            EditorQuickAction.LineDelete -> if (!viewModel.deleteCurrentLine()) {
                scope.launch { snackbarHostState.showSnackbar(emptyLineMessage) }
            }
            EditorQuickAction.LineMoveUp -> if (!viewModel.moveCurrentLine(up = true)) {
                scope.launch { snackbarHostState.showSnackbar(lineMoveEdgeMessage) }
            }
            EditorQuickAction.LineMoveDown -> if (!viewModel.moveCurrentLine(up = false)) {
                scope.launch { snackbarHostState.showSnackbar(lineMoveEdgeMessage) }
            }
            EditorQuickAction.FormatParagraph -> {
                val message = when (viewModel.formatParagraphs(paragraphSettings)) {
                    ParagraphFormatOutcome.Applied -> appliedFormatMessage
                    ParagraphFormatOutcome.Empty -> emptyFormatMessage
                    ParagraphFormatOutcome.Unchanged -> unchangedFormatMessage
                }
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
        }
    }
    val titleCanUndo by viewModel.titleCanUndo.collectAsStateWithLifecycle()
    val titleCanRedo by viewModel.titleCanRedo.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier,
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.editor_word_count, wordCount),
                subtitle = null,
                onBack = leaveEditor,
                actions = {
                    EditorIconButton(
                        icon = Icons.AutoMirrored.Filled.Undo,
                        label = stringResource(R.string.editor_undo),
                        enabled = canUndo,
                        onClick = viewModel::undo,
                    )
                    EditorIconButton(
                        icon = Icons.AutoMirrored.Filled.Redo,
                        label = stringResource(R.string.editor_redo),
                        enabled = canRedo,
                        onClick = viewModel::redo,
                    )
                    EditorIconButton(
                        icon = Icons.Filled.MenuBook,
                        label = stringResource(R.string.editor_read_chapter),
                        onClick = onReadChapter,
                    )
                    Box {
                        EditorIconButton(
                            icon = Icons.Filled.MoreVert,
                            label = stringResource(R.string.editor_more),
                            onClick = { showMoreMenu = true },
                        )
                        // Expressive 菜单：外观与功能入口 / 输入与视图开关 / 行操作 / 创作辅助 / 复制全文与新建章节各成一块，
                        // 排版、整理段落与快捷功能栏自定义都收进这里，顶栏只留高频入口。
                        val menuGroupCount = 6
                        ExpressiveMenuSheet(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, menuGroupCount)) {
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        showFind = true
                                    },
                                    text = { Text(stringResource(R.string.editor_find_replace)) },
                                    shape = ExpressiveMenuItemShape(0, 1),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                            }
                            ExpressiveMenuGroupGap()
                            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(1, menuGroupCount)) {
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        showStyle = true
                                    },
                                    text = { Text(stringResource(R.string.editor_style_title)) },
                                    shape = ExpressiveMenuItemShape(0, 3),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Tune,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        val outcome = viewModel.formatParagraphs(paragraphSettings)
                                        scope.launch {
                                            val message = when (outcome) {
                                                ParagraphFormatOutcome.Applied -> appliedFormatMessage
                                                ParagraphFormatOutcome.Empty -> emptyFormatMessage
                                                ParagraphFormatOutcome.Unchanged -> unchangedFormatMessage
                                            }
                                            snackbarHostState.showSnackbar(message)
                                        }
                                    },
                                    text = { Text(stringResource(R.string.editor_format_paragraph)) },
                                    shape = ExpressiveMenuItemShape(1, 3),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.FormatAlignLeft,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        showQuickConfig = true
                                    },
                                    text = { Text(stringResource(R.string.editor_quick_configure)) },
                                    shape = ExpressiveMenuItemShape(2, 3),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Apps,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                            }
                            ExpressiveMenuGroupGap()
                            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(2, menuGroupCount)) {
                                ExpressiveMenuSwitchItem(
                                    checked = editorStyle.focusModeEnabled,
                                    onCheckedChange = { enabled ->
                                        scope.launch { editorPreferences.setFocusMode(enabled) }
                                    },
                                    text = { Text(stringResource(R.string.editor_focus_mode)) },
                                    shape = ExpressiveMenuItemShape(0, 3),
                                )
                                ExpressiveMenuSwitchItem(
                                    checked = inputSettings.symbolBarVisible,
                                    onCheckedChange = { visible ->
                                        scope.launch { editorPreferences.setSymbolBarVisible(visible) }
                                    },
                                    text = { Text(stringResource(R.string.editor_symbol_bar)) },
                                    shape = ExpressiveMenuItemShape(1, 3),
                                )
                                ExpressiveMenuSwitchItem(
                                    checked = inputSettings.bracketEnterExitEnabled,
                                    onCheckedChange = { enabled ->
                                        scope.launch { editorPreferences.setBracketEnterExit(enabled) }
                                    },
                                    text = { Text(stringResource(R.string.editor_bracket_exit)) },
                                    shape = ExpressiveMenuItemShape(2, 3),
                                )
                            }
                            ExpressiveMenuGroupGap()
                            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(3, menuGroupCount)) {
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        if (!viewModel.selectCurrentLine()) {
                                            scope.launch { snackbarHostState.showSnackbar(emptyLineMessage) }
                                        }
                                    },
                                    text = { Text(stringResource(R.string.editor_line_select)) },
                                    shape = ExpressiveMenuItemShape(0, 4),
                                )
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        if (!viewModel.deleteCurrentLine()) {
                                            scope.launch { snackbarHostState.showSnackbar(emptyLineMessage) }
                                        }
                                    },
                                    text = { Text(stringResource(R.string.editor_line_delete)) },
                                    shape = ExpressiveMenuItemShape(1, 4),
                                )
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        if (!viewModel.moveCurrentLine(up = true)) {
                                            scope.launch { snackbarHostState.showSnackbar(lineMoveEdgeMessage) }
                                        }
                                    },
                                    text = { Text(stringResource(R.string.editor_line_move_up)) },
                                    shape = ExpressiveMenuItemShape(2, 4),
                                )
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        if (!viewModel.moveCurrentLine(up = false)) {
                                            scope.launch { snackbarHostState.showSnackbar(lineMoveEdgeMessage) }
                                        }
                                    },
                                    text = { Text(stringResource(R.string.editor_line_move_down)) },
                                    shape = ExpressiveMenuItemShape(3, 4),
                                )
                            }
                            ExpressiveMenuGroupGap()
                            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(4, menuGroupCount)) {
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        showNameGen = true
                                    },
                                    text = { Text(stringResource(R.string.editor_more_name_gen)) },
                                    shape = ExpressiveMenuItemShape(0, 1),
                                )
                            }
                            ExpressiveMenuGroupGap()
                            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(5, menuGroupCount)) {
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        handleQuickAction(EditorQuickAction.NewChapter)
                                    },
                                    text = { Text(stringResource(R.string.editor_quick_new_chapter)) },
                                    shape = ExpressiveMenuItemShape(0, 2),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        handleQuickAction(EditorQuickAction.CopyAll)
                                    },
                                    text = { Text(stringResource(R.string.editor_quick_copy_all)) },
                                    shape = ExpressiveMenuItemShape(1, 2),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                            }
                        }
                    }
                },
            )
        // 查找面板是否展开要同步给 ViewModel：面板没开时正文输入不再跑全文检索，
        // 打开时立刻刷一次匹配，关闭时清空命中，省掉长章节每键一次的全篇扫描。
        LaunchedEffect(showFind) {
            viewModel.setFindPanelVisible(showFind)
        }
        FindReplaceSheet(
            show = showFind,
            matches = findMatches,
            activeIndex = activeMatchIndex,
            caseSensitive = caseSensitive,
            onQueryChange = { viewModel.setFindQuery(it) },
            onCaseSensitiveChange = { viewModel.setCaseSensitive(it) },
            onPrevious = { viewModel.moveToPreviousMatch() },
            onNext = { viewModel.moveToNextMatch() },
            onReplaceCurrent = { viewModel.replaceCurrent(it) },
            onReplaceAll = { viewModel.replaceAll(it) },
            onClose = { showFind = false },
        )

        if (showStyle) {
            EditorStyleSheet(
                style = editorStyle,
                paragraphSettings = paragraphSettings,
                importedFonts = importedFonts,
                preferences = editorPreferences,
                paragraphPreferences = paragraphPreferences,
                scope = scope,
                onImportFonts = {
                    importFontLauncher.launch(
                        arrayOf("font/ttf", "font/otf", "font/ttc", "application/octet-stream"),
                    )
                },
                onDeleteFont = { file ->
                    scope.launch {
                        val id = EditorFontCatalog.idOf(file)
                        withContext(Dispatchers.IO) { EditorFontCatalog.deleteFont(appContext, id) }
                        if (editorStyle.fontId == id) {
                            editorPreferences.setFontId(EditorFontCatalog.SYSTEM_FONT_ID)
                        }
                        if (editorStyle.chapterHeaderFontId == id) {
                            editorPreferences.setChapterHeaderFontId(EditorFontCatalog.SYSTEM_FONT_ID)
                        }
                        fontLibraryVersion++
                    }
                },
                onDismiss = { showStyle = false },
            )
        }

            if (editorStyle.chapterHeaderVisible) {
                // 标题常驻可编辑：点进去就能改，输入停顿后由 ViewModel 防抖自动保存，
                // 失焦再补一次提交，不再需要先点一下才能进入编辑态。
                BasicTextField(
                    state = viewModel.titleState,
                    modifier = Modifier
                        .padding(innerPadding)
                        .fillMaxWidth()
                        .padding(
                            start = bodyHorizontalPadding,
                            end = bodyHorizontalPadding,
                            top = 8.dp,
                            bottom = 2.dp,
                        )
                        .onFocusChanged { focus -> if (!focus.isFocused) viewModel.commitTitle() },
                    textStyle = titleTextStyle,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
            }
            // 正文编辑区整块下沉成独立组件：正文输入法、自绘光标、行间线条、底栏与滚动条
            // 都收在里面，只在正文结构变化时重组；顶栏、查找面板、样式面板不再被敲字拖着刷新。
            EditorBodyArea(
                viewModel = viewModel,
                editorStyle = editorStyle,
                paragraphSettings = paragraphSettings,
                bodyStyle = bodyStyle,
                inputTransformation = inputTransformation,
                findMatches = findMatches,
                activeMatchIndex = activeMatchIndex,
                inputSettings = inputSettings,
                quickActions = quickActions,
                onQuickAction = handleQuickAction,
                innerPadding = innerPadding,
                scrollState = scrollState,
                bodyLoaded = bodyLoaded,
                bodySettled = bodySettled,
                previewAnchor = previewAnchor,
                previewText = previewText,
                onBodySettled = { bodySettled = true },
            )
        }
    }

    if (showNameGen) {
        NameGenDialog(onDismiss = { showNameGen = false })
    }

    EditorQuickActionsSheet(
        expanded = showQuickConfig,
        selected = quickActions,
        onToggle = { action, enabled ->
            scope.launch { editorPreferences.setQuickActionEnabled(action, enabled) }
        },
        onMove = { action, delta ->
            scope.launch { editorPreferences.moveQuickAction(action, delta) }
        },
        onDismiss = { showQuickConfig = false },
    )

}

/** 底部工具栏行高，与顶部紧凑固定头保持一致。 */
private val BOTTOM_TOOL_BAR_HEIGHT = 38.dp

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

/** 带长按提示的图标按钮：全站图标统一走这里，短按执行、长按显示图标名。 */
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
    EditorTooltip(label) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = if (buttonSize != null) Modifier.size(buttonSize) else Modifier,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(iconSize),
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
    EditorQuickAction.Outline -> Icons.AutoMirrored.Filled.List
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
    EditorQuickAction.Outline -> R.string.editor_quick_outline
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

/** 常驻滚动条宽度，细到不抢正文又不至于看不见。 */
private const val SCROLL_BAR_WIDTH_DP = 3

/** 常驻滚动条不透明度，滚动到哪一眼能看到，静止时也不刺眼。 */
private const val SCROLL_BAR_ALPHA = 0.45f

/** 滑块最短高度，短章节也要能被看到、被摸到。 */
private const val MIN_SCROLL_BAR_THUMB_DP = 28

/** 行间线条粗细，保持单像素观感的细线。 */
private const val LINE_RULE_STROKE_DP = 1f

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
private fun ColumnScope.EditorBodyArea(
    viewModel: EditorViewModel,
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
    /** 进页定位是否已落地：false 时正文层透明，由 [previewText] 顶着。 */
    bodySettled: Boolean,
    /** 预览首字在正文里的源位置，定位以它为锚点。 */
    previewAnchor: Int,
    /** 进页静态预览文本，null 表示没有可预览的内容。 */
    previewText: String?,
    onBodySettled: () -> Unit,
) {
    // 探针角标只统计本区块重组次数：拆组件后按键若还整屏重组，这个数字会暴露出来。
    EditorPerfMonitor.recordRecompose()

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
    // 句首强调样式：只有放大一种形态。
    // 5.5.33~5.5.35 试过用「只加字重」替代放大，中文字体 Bold 与 Regular 差别太小，
    // 真机上等于强调消失，用户直接判定没生效；字重形态已整体删除，不再留无效开关。
    val sentenceLeadStyle = when {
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
            paragraphGapEnabled = false,
            paragraphGap = TextUnit.Unspecified,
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

    // 进页定位：整章装完、第一次完整排版结果一到手，就把页面直接摆到预览锚点那一行。
    // 不等滚动范围慢慢变大，也不再多落几帧去试探；此时用户眼前顶着的正是同一段文字，
    // 所以这一次对齐本身是看不见的，定位一落地就换回真正文。
    LaunchedEffect(bodyLoaded, previewAnchor, bodySettled) {
        if (bodySettled) return@LaunchedEffect
        if (!bodyLoaded) return@LaunchedEffect
        // 排版结果正常在一两帧内就有；拿不到（空章节、排版异常）就不再等，直接放开
        val source = viewModel.textState.text
        val layout = withTimeoutOrNull(POSITION_WAIT_MS) {
            snapshotFlow { lineLayoutState.value }
                .filterNotNull()
                // 只认已经排到全文的那一次：显示层会插入缩进，长度只会比源文本长
                .first { it.layoutInput.text.length >= source.length }
        }
        if (layout != null) {
            val displayOffset = EditorDisplayTransformation.displayOffset(
                source = source,
                position = previewAnchor.coerceIn(0, source.length),
                paragraphGapEnabled = false,
                indentChars = effectiveIndentChars,
            )
            val line = layout.getLineForOffset(displayOffset.coerceIn(0, layout.layoutInput.text.length))
            val target = layout.getLineTop(line).toInt()
            // 滚动范围可能比这一帧的排版晚一两帧才对齐，最多补两帧再落同一个点：
            // 仍是同一次对齐，不是反复试探目标位置，总耗时不超过三帧
            for (attempt in 0 until 3) {
                val clamped = target.coerceAtMost(scrollState.maxValue)
                scrollState.scrollTo(clamped)
                if (clamped == target && scrollState.value == clamped) break
                if (attempt < 2) withFrameNanos { }
            }
        }
        onBodySettled()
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
                // 定位落地之前正文整体透明：装载中间态与对齐动作都不给用户看，
                // 由下面同位置的静态预览顶着；不遮黑、不等待，页面进手就能读
                .alpha(if (bodySettled) 1f else 0f)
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
                EditorPerfMonitor.recordLayoutSinceLastTransform()
            },
            scrollState = scrollState,
        )
        if (bodyFocused && bodySettled) {
            EditorCaret(
                layoutState = lineLayoutState,
                // 光标位置与正文改成 lambda，在光标层内部才真正读取：
                // 这一层因此不在父级作用域里订阅正文快照，敲字只重组光标自己。
                caretOffset = { viewModel.textState.selection.end },
                sourceText = { viewModel.textState.text.toString() },
                paragraphGapEnabled = false,
                indentChars = effectiveIndentChars,
                scrollState = scrollState,
                color = MaterialTheme.colorScheme.primary,
                caretHeight = caretHeight,
                visible = true,
                modifier = Modifier
                    .padding(innerPadding)
                    .then(bodyTextPadding),
            )
        }
        // 行间线条跟着正文排版走，正文还没定位落地时先不画，免得线条停在装载中间态的位置
        if (editorStyle.lineRuleEnabled && bodySettled) {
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
        // 进页静态预览：正文装载与定位期间，用同字号、同内边距把上次停下的那一段先摆出来。
        // 用户进页立刻读到字，既没有遮罩空窗，也没有「先顶部、再滚过去」的过程；
        // 定位落地后正文出现在同一段文字的行首，切换只在同一位置发生。
        if (!bodySettled && previewText != null) {
            Text(
                text = previewText,
                style = bodyStyle,
                modifier = Modifier
                    .matchParentSize()
                    // 预览只铺一屏多一点的量，超出的部分裁掉，别溢出到内边距外盖住底栏
                    .clipToBounds()
                    .padding(innerPadding)
                    .padding(
                        start = bodyHorizontalPadding,
                        end = bodyHorizontalPadding,
                        top = 4.dp,
                        bottom = 16.dp + bodyBottomPadding,
                    )
                    // 吃掉这一小段时间里的点击与长按：否则会点进正文、拉起键盘，
                    // 视口高度一变，预览和真正的位置就对不上了
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            )
        }
        if (inputSettings.symbolBarVisible || quickActions.isNotEmpty()) {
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
        // 帧耗时与角标共用开关：角标能看见，帧就一定在采，避免出现「角标在、帧全是 0」的假读数。
        EditorFrameStats(enabled = EditorPerfMonitor.FRAME_STATS_ENABLED)
        EditorPerfHud(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(innerPadding)
                .padding(end = 8.dp, top = 4.dp),
        )
        // 定位落地前不画滚动条：它的滑块位置直接跟着 scrollState 走，
        // 定位过程中会看到滑块先跳到半路再滑到目标，正是要消掉的晃动
        if (bodySettled) {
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
}

/** 角标读数刷新间隔：比一个按键慢得多，只用来读数字，不参与输入路径。 */
private const val HUD_REFRESH_MS = 500L

/**
 * 进页等第一次完整排版结果的上限。
 * 只给几帧余量：整章在 contentLoaded 时已经装完，正常情况下排版结果下一两帧就到；
 * 等太久用户感知到的就是进页卡住，宁可位置略偏也不能拖。
 */
private const val POSITION_WAIT_MS = 96L

/** 进页预览从上次光标往回退多少字再对齐行首，用来保证预览首行是完整的一段。 */
private const val PREVIEW_BACKTRACK_CHARS = 240

/** 进页预览最多渲染多少字，够铺满几屏，排版成本与普通页面相当。 */
private const val PREVIEW_CHARS = 1200

/**
 * 输入链路诊断角标。
 *
 * 读数含义：
 * 第一行
 * - 变换「最」：进程内最慢一次显示变换，长章节首屏整篇变换就落在这一项；
 * - 变换「近×N」：最近一次耗时与累计次数，N 只有个位数说明还没进入打字稳态；
 * - 超帧：变换耗时超过一帧预算（16.67ms）的次数，反映按键被拖到掉帧的频次；
 * - 排版「近×N 最 尖」：变换结束到 onTextLayout 的延迟，等于一次按键多久才看到字，
 *   「最」与「尖（超一帧次数）」才看得出单字段整篇重排的天花板，不看近值会被抖动骗。
 * 第二行
 * - 准备：扫段落 + 逐点插入的耗时（近/最慢），段首缩进与段间空行的搬移代价在这里；
 * - 样式：句首放大、专注淡化、对话高亮、查找命中的收集与 addStyle（近/最慢）；
 *   两段分开看，几十毫秒的尖峰才能判断是搬移还是上样式，不必再靠猜；
 * - 组：正文区重组次数，用来确认拆组件后顶栏与面板不再跟着敲字重建；
 * - 帧/掉/长：窗口帧统计，直接反映手上感受到的卡顿频率。「首」已不再显示，
 *   因为进程内第一次变换通常发生在空章节上，读数恒为 0ms，没有诊断价值。
 *
 * 数字每 [HUD_REFRESH_MS] 取一次快照，只有读数真的变了才重组这一小块；点一下收起。
 */
@Composable
private fun EditorPerfHud(modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(true) }
    var snapshot by remember { mutableStateOf(EditorPerfMonitor.snapshot()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(HUD_REFRESH_MS)
            val next = EditorPerfMonitor.snapshot()
            if (next != snapshot) snapshot = next
        }
    }
    if (!expanded) return
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.82f),
        shape = RoundedCornerShape(6.dp),
        modifier = modifier.clickable { expanded = false },
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
            Text(
                text = "变换 最%.1f 近%.1f×%d 超帧%d · 排版 近%.1f×%d 最%.1f 尖%d".format(
                    snapshot.maxTransformMillis,
                    snapshot.transformMillis,
                    snapshot.transformCount,
                    snapshot.slowTransformCount,
                    snapshot.layoutMillis,
                    snapshot.layoutCount,
                    snapshot.maxLayoutMillis,
                    snapshot.layoutSpikeCount,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "准备 %.1f/最%.1f · 样式 %.1f/最%.1f · 组%d 帧%d 掉%d 长%.1fms".format(
                    snapshot.prepMillis,
                    snapshot.maxPrepMillis,
                    snapshot.styleMillis,
                    snapshot.maxStyleMillis,
                    snapshot.recomposeCount,
                    snapshot.frameCount,
                    snapshot.jankCount,
                    snapshot.maxFrameMillis,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
