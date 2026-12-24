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
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.debounce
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
    val draft by viewModel.draft.collectAsStateWithLifecycle()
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
    var titleEditing by remember { mutableStateOf(false) }
    val titleFocusRequester = remember { FocusRequester() }

    val wordCount = remember(draft) { TextMetrics.countWords(draft) }
    val wordCountLabel = stringResource(R.string.editor_word_count, wordCount)
    val statusText = when (saveState) {
        SaveState.Idle -> ""
        SaveState.Pending -> stringResource(R.string.editor_status_pending)
        SaveState.Saving -> stringResource(R.string.editor_status_saving)
        SaveState.Saved -> stringResource(R.string.editor_status_saved)
    }
    val editorTitleLabel = stringResource(R.string.editor_title)
    val chapterTitleLabel = chapter?.title?.takeIf { it.isNotBlank() } ?: editorTitleLabel

    val leaveEditor = {
        viewModel.saveNow()
        val cursor = viewModel.textState.selection.end
        val scroll = scrollState.value
        scope.launch { cursorStore.save(chapterId, cursor, scroll) }
        onBack()
    }
    BackHandler(onBack = leaveEditor)

    // 章节内容就绪后恢复上次退出时的光标与滚动位置，只恢复一次
    var positionRestored by remember(chapterId) { mutableStateOf(false) }
    LaunchedEffect(chapter?.id) {
        val loadedChapter = chapter ?: return@LaunchedEffect
        if (positionRestored) return@LaunchedEffect
        val saved = cursorStore.positionOf(loadedChapter.id).first()
        if (saved.cursor > 0) viewModel.restoreCursor(saved.cursor)
        if (saved.scroll > 0) {
            val reachable = withTimeoutOrNull(600L) {
                snapshotFlow { scrollState.maxValue }.first { it > 0 }
            }
            if (reachable != null) {
                scrollState.scrollTo(saved.scroll.coerceAtMost(scrollState.maxValue))
            }
        }
        positionRestored = true
    }

    // 光标与滚动位置随手写随手记，避免退出时协程被取消导致丢失
    LaunchedEffect(chapterId) {
        snapshotFlow { viewModel.textState.selection.end to scrollState.value }
            .debounce(400L)
            .collect { (cursor, scroll) ->
                cursorStore.save(chapterId, cursor, scroll)
            }
    }

    // 专注模式段落范围随光标与正文长度重算：只在光标移动或增删字符时算一次，
    // 段首标志只认空行与行首缩进，同长度替换不会改变段落结构。
    val focusRange by produceState<ParagraphRange?>(null, editorStyle.focusModeEnabled) {
        if (!editorStyle.focusModeEnabled) {
            value = null
            return@produceState
        }
        value = FocusModeEngine.computeParagraphRange(
            source = viewModel.textState.text,
            caret = viewModel.textState.selection.end,
            enabled = true,
        )
        snapshotFlow {
            viewModel.textState.selection.end to viewModel.textState.text.length
        }.collect { (caret, _) ->
            value = FocusModeEngine.computeParagraphRange(
                source = viewModel.textState.text,
                caret = caret,
                enabled = true,
            )
        }
    }
    val dimColor = MaterialTheme.colorScheme.onSurface.copy(alpha = FocusModeEngine.DIM_ALPHA)

    val matchColor = MaterialTheme.colorScheme.tertiaryContainer
    val activeMatchColor = MaterialTheme.colorScheme.primaryContainer
    val dialogueColor = editorStyle.dialogueHighlightColor.toColor(MaterialTheme.colorScheme.primary)
    val bodyColor = editorStyle.textColor.toColor(MaterialTheme.colorScheme.onSurface)
    val activeMatch = remember(findMatches, activeMatchIndex) {
        findMatches.matches.getOrNull(activeMatchIndex)
    }
    // 句首放大只放大字号与字重，行高仍由 bodyStyle 统一控制，避免每行高度跳动。
    val sentenceLeadStyle = if (
        editorStyle.sentenceLeadEnabled &&
        editorStyle.sentenceLeadScale > EditorStyle.MIN_SENTENCE_LEAD_SCALE
    ) {
        SpanStyle(
            fontSize = (editorStyle.fontSizeSp * editorStyle.sentenceLeadScale).sp,
            fontWeight = FontWeight.SemiBold,
            // SpanStyle 没有 lineHeight 参数，行高交给 bodyStyle 统一控制，字间距跟随正文。
            letterSpacing = editorStyle.letterSpacingEm.em,
        )
    } else {
        null
    }
    val transformation = remember(
        editorStyle,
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
            firstLineIndentChars = editorStyle.firstLineIndentChars,
            paragraphGapEnabled = editorStyle.paragraphGapEnabled,
            paragraphGap = if (editorStyle.paragraphGapEnabled) {
                editorStyle.paragraphGapSp.sp
            } else {
                TextUnit.Unspecified
            },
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
    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(
        color = bodyColor,
        fontFamily = editorFontFamily,
        fontSize = editorStyle.fontSizeSp.sp,
        lineHeight = (editorStyle.fontSizeSp * editorStyle.lineHeightMultiplier).sp,
        letterSpacing = editorStyle.letterSpacingEm.em,
        textAlign = editorStyle.textAlign.toTextAlign(),
    )
    val bodyHorizontalPadding = editorStyle.horizontalPaddingDp.dp
    val bodyBottomPadding = editorStyle.bottomPaddingDp.dp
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
    val inputSettings by editorPreferences.inputSettings
        .collectAsStateWithLifecycle(initialValue = EditorInputSettings())
    val inputTransformation = remember(inputSettings) { EditorInputTransformation(inputSettings) }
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
                    IconButton(onClick = viewModel::undo, enabled = canUndo) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = stringResource(R.string.editor_undo),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = viewModel::redo, enabled = canRedo) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = stringResource(R.string.editor_redo),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = {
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
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FormatAlignLeft,
                            contentDescription = stringResource(R.string.editor_format_paragraph),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = { showStyle = true }) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = stringResource(R.string.editor_style_short),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Box {
                        IconButton(onClick = onReadChapter) {
                            Icon(
                                imageVector = Icons.Filled.MenuBook,
                                contentDescription = stringResource(R.string.editor_read_chapter),
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.editor_more),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        // Expressive 菜单：重命名 / 输入与视图开关 / 行操作 / 创作辅助各成一块，
                        // 功能开关与同组项目放在同一块内，不再单独成块。
                        val menuGroupCount = 4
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
                                ExpressiveMenuSwitchItem(
                                    checked = editorStyle.focusModeEnabled,
                                    onCheckedChange = { enabled ->
                                        scope.launch { editorPreferences.setFocusMode(enabled) }
                                    },
                                    text = { Text(stringResource(R.string.editor_focus_mode)) },
                                    shape = ExpressiveMenuItemShape(0, 4),
                                )
                                ExpressiveMenuSwitchItem(
                                    checked = inputSettings.symbolBarVisible,
                                    onCheckedChange = { visible ->
                                        scope.launch { editorPreferences.setSymbolBarVisible(visible) }
                                    },
                                    text = { Text(stringResource(R.string.editor_symbol_bar)) },
                                    shape = ExpressiveMenuItemShape(1, 4),
                                )
                                ExpressiveMenuSwitchItem(
                                    checked = inputSettings.smartIndentEnabled,
                                    onCheckedChange = { enabled ->
                                        scope.launch { editorPreferences.setSmartIndent(enabled) }
                                    },
                                    text = { Text(stringResource(R.string.editor_smart_indent)) },
                                    shape = ExpressiveMenuItemShape(2, 4),
                                )
                                ExpressiveMenuSwitchItem(
                                    checked = inputSettings.bracketEnterExitEnabled,
                                    onCheckedChange = { enabled ->
                                        scope.launch { editorPreferences.setBracketEnterExit(enabled) }
                                    },
                                    text = { Text(stringResource(R.string.editor_bracket_exit)) },
                                    shape = ExpressiveMenuItemShape(3, 4),
                                )
                            }
                            ExpressiveMenuGroupGap()
                            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(2, menuGroupCount)) {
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
                            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(3, menuGroupCount)) {
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        showNameGen = true
                                    },
                                    text = { Text(stringResource(R.string.editor_more_name_gen)) },
                                    shape = ExpressiveMenuItemShape(0, 1),
                                )
                            }
                        }
                    }
                },
            )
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
                if (titleEditing) {
                    // 标题走自己的一套 TextFieldState 与撤销栈，与正文撤销互不影响
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(innerPadding)
                            .fillMaxWidth()
                            .padding(
                                start = bodyHorizontalPadding,
                                end = bodyHorizontalPadding,
                                top = 8.dp,
                                bottom = 2.dp,
                            ),
                    ) {
                        BasicTextField(
                            state = viewModel.titleState,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(titleFocusRequester)
                                .onFocusChanged { state ->
                                    if (!state.isFocused && titleEditing) {
                                        viewModel.commitTitle()
                                        titleEditing = false
                                    }
                                },
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = chapterHeaderFontFamily,
                                fontSize = editorStyle.chapterHeaderFontSizeSp.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = editorStyle.chapterHeaderColor.toColor(MaterialTheme.colorScheme.primary),
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            lineLimits = TextFieldLineLimits.SingleLine,
                        )
                    }
                    LaunchedEffect(titleEditing) {
                        if (titleEditing) titleFocusRequester.requestFocus()
                    }
                } else {
                    Text(
                        text = chapterTitleLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = chapterHeaderFontFamily,
                            fontSize = editorStyle.chapterHeaderFontSizeSp.sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = editorStyle.chapterHeaderColor.toColor(MaterialTheme.colorScheme.primary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(innerPadding)
                            .fillMaxWidth()
                            .clickable { titleEditing = true }
                            .padding(
                                start = bodyHorizontalPadding,
                                end = bodyHorizontalPadding,
                                top = 8.dp,
                                bottom = 2.dp,
                            ),
                    )
                }
            }
            // 行间线条依赖编辑区真实排版结果，layout 结果只在绘制阶段读取，避免进排版循环。
            val lineLayoutState = remember { mutableStateOf<TextLayoutResult?>(null) }
            Box(modifier = Modifier.fillMaxWidth().weight(1f).imePadding()) {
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
                        ),
                    textStyle = bodyStyle,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    lineLimits = TextFieldLineLimits.MultiLine(),
                    outputTransformation = transformation,
                    inputTransformation = inputTransformation,
                    onTextLayout = { getResult -> lineLayoutState.value = getResult() },
                    scrollState = scrollState,
                )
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
                            .padding(
                                start = bodyHorizontalPadding,
                                end = bodyHorizontalPadding,
                                top = 16.dp,
                                bottom = 16.dp + bodyBottomPadding,
                            ),
                    )
                }
                if (inputSettings.symbolBarVisible) {
                    // 浮在正文之上、跟随键盘上移，不改变正文的排版与滚动结构
                    EditorSymbolBar(
                        onSymbol = { symbol -> viewModel.insertSymbol(symbol) },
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
                if (draft.isEmpty()) {
                    Text(
                        text = stringResource(R.string.editor_placeholder),
                        style = bodyStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(innerPadding)
                            .fillMaxWidth()
                            .padding(horizontal = bodyHorizontalPadding, vertical = 16.dp),
                    )
                }
            }
        }
    }

    if (showNameGen) {
        NameGenDialog(onDismiss = { showNameGen = false })
    }

}

/**
 * 正文下方的插入符号栏。
 *
 * 符号本身不参与正文排版，点击后通过 ViewModel 以一次编辑写入 TextFieldState，
 * 成对符号的光标落在两个符号之间，因此这一栏的每次插入同样可被正文撤销栈撤销。
 */
@Composable
internal fun EditorSymbolBar(
    onSymbol: (EditorSymbol) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        tonalElevation = 3.dp,
        shadowElevation = 3.dp,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            EditorSymbols.all.forEach { symbol ->
                Text(
                    text = symbol.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSymbol(symbol) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
    }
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

/** 字色偏好转成实际写进正文样式的颜色，跟随主题时直接使用主题前景色。 */
internal fun EditorTextColor.toColor(themeColor: Color): Color = when (this) {
    EditorTextColor.Theme -> themeColor
    EditorTextColor.Ink -> Color(0xFF1A1A1A)
    EditorTextColor.Sepia -> Color(0xFF5B4636)
    EditorTextColor.Green -> Color(0xFF1F4D3A)
    EditorTextColor.Navy -> Color(0xFF1B2A4A)
}

/** 字色偏好对应的文案资源。 */
internal fun EditorTextColor.labelRes(): Int = when (this) {
    EditorTextColor.Theme -> R.string.editor_style_text_color_theme
    EditorTextColor.Ink -> R.string.editor_style_text_color_ink
    EditorTextColor.Sepia -> R.string.editor_style_text_color_sepia
    EditorTextColor.Green -> R.string.editor_style_text_color_green
    EditorTextColor.Navy -> R.string.editor_style_text_color_navy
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
internal fun EditorDialogueColor.toColor(themeColor: Color): Color = when (this) {
    EditorDialogueColor.Theme -> themeColor
    EditorDialogueColor.Blue -> Color(0xFF1D6FB8)
    EditorDialogueColor.Amber -> Color(0xFFB07D1A)
    EditorDialogueColor.Green -> Color(0xFF2E7D4F)
    EditorDialogueColor.Purple -> Color(0xFF6A4CA8)
    EditorDialogueColor.Rose -> Color(0xFFB3456A)
    EditorDialogueColor.Teal -> Color(0xFF1C7E7A)
    EditorDialogueColor.Gray -> Color(0xFF6B6B6B)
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
}
