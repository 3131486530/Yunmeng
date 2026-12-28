package com.Yunmeng.love.feature.editor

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
    /** 退出时把正文原样回传，供词库编辑这类复用编辑器的场景取走内容。 */
    captureTextOnExit: ((String) -> Unit)? = null,
    /** 精简模式：隐藏阅读、更多、符号栏与快捷功能栏，只留纯文本编辑。 */
    minimalMode: Boolean = false,
    /** 目录标题：非空时顶栏出现目录入口，点击标题可滚动到对应段落。 */
    tocTitles: List<String> = emptyList(),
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

    // 进页不做遮罩、不做预览、不做等待：整章一次性装载，排版只走一次，进页即正文。
    var showTocMenu by remember { mutableStateOf(false) }
    // 目录跳转请求：顶栏只负责发请求，真正的滚动在正文区按排版结果换算
    val jumpRequest = remember { mutableStateOf<Int?>(null) }
    val leaveEditor = {
        viewModel.saveNow()
        val cursor = viewModel.textState.selection.end
        val scroll = scrollState.value
        scope.launch { cursorStore.save(chapterId, cursor, scroll) }
        // 直接取内存里的正文，不依赖异步落库
        captureTextOnExit?.invoke(viewModel.textState.text.toString())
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

    // 上次退出的光标位置决定进页后落到哪里，读一次就够。
    // 用路由里的 chapterId 直接读，不等章节实体落地。
    val savedPosition by produceState<EditorReadingPosition?>(null, chapterId) {
        value = cursorStore.positionOf(chapterId).first()
    }

    // 整章装完后恢复光标；滚动定位交给正文区一次对齐，这里不再反复试位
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
                if (!viewModel.contentLoaded.value) return@collect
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
    // 正文行框与阅读页共用同一份构造，避免两处行高口径漂移。
    val bodyStyle = rememberEditorBodyTextStyle(
        style = editorStyle,
        fontFamily = editorFontFamily,
        color = bodyColor,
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
                    if (tocTitles.isNotEmpty()) {
                        Box {
                            EditorIconButton(
                                icon = Icons.AutoMirrored.Filled.List,
                                label = stringResource(R.string.editor_toc),
                                onClick = { showTocMenu = true },
                            )
                            ExpressiveMenuSheet(
                                expanded = showTocMenu,
                                onDismissRequest = { showTocMenu = false },
                            ) {
                                ExpressiveMenuGroup(
                                    shapes = MenuDefaults.groupShape(0, maxOf(tocTitles.size, 1)),
                                ) {
                                    tocTitles.forEachIndexed { index, title ->
                                        ExpressiveMenuItem(
                                            onClick = {
                                                showTocMenu = false
                                                val offset = viewModel.textState.text.indexOf("【" + title + "】")
                                                if (offset >= 0) jumpRequest.value = offset
                                            },
                                            text = {
                                                val depth = title.count { it == '/' }
                                                Text(
                                                    text = title.substringAfterLast('/'),
                                                    modifier = Modifier.padding(start = (depth * 14).dp),
                                                    fontWeight = if (depth == 0) {
                                                        FontWeight.SemiBold
                                                    } else {
                                                        FontWeight.Normal
                                                    },
                                                )
                                            },
                                            shape = ExpressiveMenuItemShape(index, tocTitles.size),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (!minimalMode) {
                        EditorIconButton(
                            icon = Icons.Filled.MenuBook,
                            label = stringResource(R.string.editor_read_chapter),
                            onClick = onReadChapter,
                        )
                    }
                    if (!minimalMode) Box {
                        EditorIconButton(
                            icon = Icons.Filled.MoreVert,
                            label = stringResource(R.string.editor_more),
                            onClick = { showMoreMenu = true },
                        )
                        // Expressive 菜单：新建与复制 / 外观与功能入口 / 输入与视图开关 / 行操作 / 创作辅助各成一块，
                        // 排版、整理段落与快捷功能栏自定义都收进这里，顶栏只留高频入口。
                        val menuGroupCount = 5
                        ExpressiveMenuSheet(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, menuGroupCount)) {
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        handleQuickAction(EditorQuickAction.NewChapter)
                                    },
                                    text = { Text(stringResource(R.string.editor_quick_new_chapter)) },
                                    shape = ExpressiveMenuItemShape(0, 3),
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
                                    shape = ExpressiveMenuItemShape(1, 3),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        showFind = true
                                    },
                                    text = { Text(stringResource(R.string.editor_find_replace)) },
                                    shape = ExpressiveMenuItemShape(2, 3),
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
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.CenterFocusStrong,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                                ExpressiveMenuSwitchItem(
                                    checked = inputSettings.symbolBarVisible,
                                    onCheckedChange = { visible ->
                                        scope.launch { editorPreferences.setSymbolBarVisible(visible) }
                                    },
                                    text = { Text(stringResource(R.string.editor_symbol_bar)) },
                                    shape = ExpressiveMenuItemShape(1, 3),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Keyboard,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                                ExpressiveMenuSwitchItem(
                                    checked = inputSettings.bracketEnterExitEnabled,
                                    onCheckedChange = { enabled ->
                                        scope.launch { editorPreferences.setBracketEnterExit(enabled) }
                                    },
                                    text = { Text(stringResource(R.string.editor_bracket_exit)) },
                                    shape = ExpressiveMenuItemShape(2, 3),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardReturn,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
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
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.SelectAll,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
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
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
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
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.ArrowUpward,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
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
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.ArrowDownward,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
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
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.AutoFixHigh,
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
                minimalMode = minimalMode,
                jumpRequest = jumpRequest,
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
                savedScroll = savedPosition?.scroll ?: 0,
            )
        }
    }

    if (showNameGen) {
        NameGenDialog(
            onDismiss = { showNameGen = false },
            onPick = { name ->
                viewModel.insertName(name)
                showNameGen = false
            },
        )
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
    minimalMode: Boolean,
    jumpRequest: MutableState<Int?>,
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
    // 目录跳转：把字符位置换算成像素顶边，再滚过去；换算不出来时退回光标定位
    LaunchedEffect(jumpRequest.value) {
        val offset = jumpRequest.value ?: return@LaunchedEffect
        val layout = lineLayoutState.value
        if (layout != null) {
            val safe = offset.coerceIn(0, (layout.layoutInput.text.length - 1).coerceAtLeast(0))
            val top = layout.getBoundingBox(safe).top.toInt()
            // 标题直接贴到顶栏下沿，不再留多余上边距
            scrollState.scrollTo(top.coerceIn(0, scrollState.maxValue.coerceAtLeast(0)))
        }
        viewModel.jumpToOffset(offset)
        jumpRequest.value = null
    }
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

