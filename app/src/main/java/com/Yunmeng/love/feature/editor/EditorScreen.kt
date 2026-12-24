package com.Yunmeng.love.feature.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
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
import com.Yunmeng.love.feature.naming.NameGenDialog
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.editor.EditorCursorStore
import com.Yunmeng.love.core.editor.EditorDisplayTransformation
import com.Yunmeng.love.core.editor.EditorLineRuleColor
import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.editor.EditorStyle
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
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.Yunmeng.love.core.editor.EditorInputSettings
import com.Yunmeng.love.core.editor.EditorInputTransformation
import com.Yunmeng.love.core.editor.EditorSymbol
import com.Yunmeng.love.core.editor.EditorSymbols
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.FilterChip
import androidx.compose.ui.text.font.FontFamily
import com.Yunmeng.love.core.editor.EditorDialogueColor
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.ui.ExpressiveMenuGroupGap
import com.Yunmeng.love.ui.ExpressiveMenuItemShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.FlowPreview::class)
@Composable
fun EditorScreen(
    novelId: Long,
    chapterId: Long,
    onBack: () -> Unit,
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

    var showRename by remember { mutableStateOf(false) }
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
    val metaText = remember(wordCountLabel, statusText) {
        listOf(wordCountLabel, statusText).filter { it.isNotBlank() }.joinToString(" · ")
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
                title = chapterTitleLabel,
                subtitle = metaText,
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
                    IconButton(onClick = { showFind = !showFind }) {
                        Icon(
                            imageVector = Icons.Filled.FindReplace,
                            contentDescription = stringResource(R.string.editor_find_replace),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    TextButton(onClick = { showStyle = true }) {
                        Text(
                            text = stringResource(R.string.editor_style_short),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.editor_more),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        // Expressive 菜单：重命名、写作开关、行操作、创作辅助四组，组内按位置取圆角。
                        DropdownMenuPopup(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 4)) {
                                DropdownMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        showRename = true
                                    },
                                    text = { Text(stringResource(R.string.editor_rename)) },
                                    shape = ExpressiveMenuItemShape(0, 1),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                            }
                            ExpressiveMenuGroupGap()
                            DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, 4)) {
                                SelectableDropdownMenuItem(
                                    selected = editorStyle.focusModeEnabled,
                                    onClick = {
                                        showMoreMenu = false
                                        scope.launch { editorPreferences.setFocusMode(!editorStyle.focusModeEnabled) }
                                    },
                                    text = {
                                        Text(
                                            text = if (editorStyle.focusModeEnabled) {
                                                stringResource(R.string.editor_focus_mode_on)
                                            } else {
                                                stringResource(R.string.editor_focus_mode_off)
                                            },
                                        )
                                    },
                                    shapes = MenuDefaults.itemShape(0, 4),
                                    selectedLeadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                                SelectableDropdownMenuItem(
                                    selected = inputSettings.symbolBarVisible,
                                    onClick = {
                                        showMoreMenu = false
                                        scope.launch {
                                            editorPreferences.setSymbolBarVisible(!inputSettings.symbolBarVisible)
                                        }
                                    },
                                    text = { Text(stringResource(R.string.editor_symbol_bar)) },
                                    shapes = MenuDefaults.itemShape(1, 4),
                                    selectedLeadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                                SelectableDropdownMenuItem(
                                    selected = inputSettings.smartIndentEnabled,
                                    onClick = {
                                        showMoreMenu = false
                                        scope.launch {
                                            editorPreferences.setSmartIndent(!inputSettings.smartIndentEnabled)
                                        }
                                    },
                                    text = { Text(stringResource(R.string.editor_smart_indent)) },
                                    shapes = MenuDefaults.itemShape(2, 4),
                                    selectedLeadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                                SelectableDropdownMenuItem(
                                    selected = inputSettings.bracketEnterExitEnabled,
                                    onClick = {
                                        showMoreMenu = false
                                        scope.launch {
                                            editorPreferences.setBracketEnterExit(!inputSettings.bracketEnterExitEnabled)
                                        }
                                    },
                                    text = { Text(stringResource(R.string.editor_bracket_exit)) },
                                    shapes = MenuDefaults.itemShape(3, 4),
                                    selectedLeadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                            }
                            ExpressiveMenuGroupGap()
                            DropdownMenuGroup(shapes = MenuDefaults.groupShape(2, 4)) {
                                DropdownMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        if (!viewModel.selectCurrentLine()) {
                                            scope.launch { snackbarHostState.showSnackbar(emptyLineMessage) }
                                        }
                                    },
                                    text = { Text(stringResource(R.string.editor_line_select)) },
                                    shape = ExpressiveMenuItemShape(0, 4),
                                )
                                DropdownMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        if (!viewModel.deleteCurrentLine()) {
                                            scope.launch { snackbarHostState.showSnackbar(emptyLineMessage) }
                                        }
                                    },
                                    text = { Text(stringResource(R.string.editor_line_delete)) },
                                    shape = ExpressiveMenuItemShape(1, 4),
                                )
                                DropdownMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        if (!viewModel.moveCurrentLine(up = true)) {
                                            scope.launch { snackbarHostState.showSnackbar(lineMoveEdgeMessage) }
                                        }
                                    },
                                    text = { Text(stringResource(R.string.editor_line_move_up)) },
                                    shape = ExpressiveMenuItemShape(2, 4),
                                )
                                DropdownMenuItem(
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
                            DropdownMenuGroup(shapes = MenuDefaults.groupShape(3, 4)) {
                                DropdownMenuItem(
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
            if (showFind) {
                FindReplacePanel(
                    matches = findMatches,
                    activeIndex = activeMatchIndex,
                    onQueryChange = viewModel::setFindQuery,
                    onCaseSensitiveChange = viewModel::setCaseSensitive,
                    onPrevious = { viewModel.moveToPreviousMatch() },
                    onNext = { viewModel.moveToNextMatch() },
                    onReplaceCurrent = { replacement ->
                        if (viewModel.replaceCurrent(replacement)) {
                            scope.launch {
                                snackbarHostState.showSnackbar(replacedOneMessage)
                            }
                        }
                    },
                    onReplaceAll = { replacement ->
                        val count = viewModel.replaceAll(replacement)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (count > 0) replaceDoneTemplate.format(count) else noMatchMessage,
                            )
                        }
                    },
                    onClose = {
                        viewModel.setFindQuery("")
                        showFind = false
                    },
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
                                top = 2.dp,
                            ),
                    ) {
                        BasicTextField(
                            state = viewModel.titleState,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(titleFocusRequester),
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = editorStyle.chapterHeaderColor.toColor(MaterialTheme.colorScheme.primary),
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            lineLimits = TextFieldLineLimits.SingleLine,
                        )
                        IconButton(onClick = { viewModel.titleUndo() }, enabled = titleCanUndo) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = stringResource(R.string.editor_title_undo),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(onClick = { viewModel.titleRedo() }, enabled = titleCanRedo) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Redo,
                                contentDescription = stringResource(R.string.editor_title_redo),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                viewModel.commitTitle()
                                titleEditing = false
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = stringResource(R.string.editor_title_commit),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    LaunchedEffect(titleEditing) {
                        if (titleEditing) titleFocusRequester.requestFocus()
                    }
                } else {
                    Text(
                        text = chapterTitleLabel,
                        style = MaterialTheme.typography.titleMedium,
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
                            top = 16.dp,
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
    if (showRename) {
        RenameChapterDialog(
            initialTitle = chapterTitleLabel,
            onDismiss = { showRename = false },
            onConfirm = { title ->
                viewModel.renameChapter(title)
                showRename = false
            },
        )
    }

    if (showStyle) {
        EditorStyleDialog(
            style = editorStyle,
            paragraphSettings = paragraphSettings,
            onStepFontSize = { delta -> scope.launch { editorPreferences.stepFontSize(delta) } },
            onStepLineHeight = { delta -> scope.launch { editorPreferences.stepLineHeight(delta) } },
            onStepIndent = { delta -> scope.launch { editorPreferences.stepIndentChars(delta) } },
            onToggleParagraphGap = { enabled ->
                scope.launch { editorPreferences.setParagraphGapEnabled(enabled) }
            },
            onStepParagraphGap = { delta -> scope.launch { editorPreferences.stepParagraphGap(delta) } },
            onStepLetterSpacing = { delta -> scope.launch { editorPreferences.stepLetterSpacing(delta) } },
            onStepTextAlign = { scope.launch { editorPreferences.stepTextAlign() } },
            onStepHorizontalPadding = { delta -> scope.launch { editorPreferences.stepHorizontalPadding(delta) } },
            onStepBottomPadding = { delta -> scope.launch { editorPreferences.stepBottomPadding(delta) } },
            onStepTextColor = { scope.launch { editorPreferences.stepTextColor() } },
            onToggleDialogueHighlight = { enabled ->
                scope.launch { editorPreferences.setDialogueHighlight(enabled) }
            },
            onStepDialogueHighlightColor = { scope.launch { editorPreferences.stepDialogueHighlightColor() } },
            importedFonts = importedFonts,
            onSelectFont = { fontId -> scope.launch { editorPreferences.setFontId(fontId) } },
            onImportFont = { importFontLauncher.launch(arrayOf("font/ttf", "font/otf", "font/ttc", "application/octet-stream")) },
            onToggleChapterHeader = { visible -> scope.launch { editorPreferences.setChapterHeader(visible) } },
            onStepChapterHeaderColor = { scope.launch { editorPreferences.stepChapterHeaderColor() } },
            onToggleSentenceLead = { enabled -> scope.launch { editorPreferences.setSentenceLead(enabled) } },
            onStepSentenceLeadScale = { delta -> scope.launch { editorPreferences.stepSentenceLeadScale(delta) } },
            onToggleLineRule = { enabled -> scope.launch { editorPreferences.setLineRule(enabled) } },
            onStepLineRulePercent = { delta -> scope.launch { editorPreferences.stepLineRulePercent(delta) } },
            onStepLineRuleColor = { scope.launch { editorPreferences.stepLineRuleColor() } },
            onToggleBreakMark = { mark -> scope.launch { paragraphPreferences.toggleBreakMark(mark) } },
            onAddCustomMarks = { text -> scope.launch { paragraphPreferences.addCustomMarks(text) } },
            onToggleFormatIndent = { enabled -> scope.launch { paragraphPreferences.setIndent(enabled) } },
            onToggleFormatBlankLine = { enabled -> scope.launch { paragraphPreferences.setBlankLine(enabled) } },
            onReset = { scope.launch { editorPreferences.reset() } },
            onDismiss = { showStyle = false },
        )
    }

}

/**
 * 正文下方的插入符号栏。
 *
 * 符号本身不参与正文排版，点击后通过 ViewModel 以一次编辑写入 TextFieldState，
 * 成对符号的光标落在两个符号之间，因此这一栏的每次插入同样可被正文撤销栈撤销。
 */
@Composable
private fun EditorSymbolBar(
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

@Composable
private fun FindReplacePanel(
    matches: FindMatches,
    activeIndex: Int,
    onQueryChange: (String) -> Unit,
    onCaseSensitiveChange: (Boolean) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReplaceCurrent: (String) -> Unit,
    onReplaceAll: (String) -> Unit,
    onClose: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }

    LaunchedEffect(query) { onQueryChange(query) }
    LaunchedEffect(caseSensitive) { onCaseSensitiveChange(caseSensitive) }

    Surface(tonalElevation = 3.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text(stringResource(R.string.editor_find_hint)) },
                )
                val counterText = when {
                    query.isEmpty() -> ""
                    matches.count == 0 -> stringResource(R.string.editor_find_none)
                    else -> "${activeIndex + 1}/${matches.count}"
                }
                if (counterText.isNotEmpty()) {
                    Text(
                        text = counterText,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
                IconButton(onClick = onPrevious, enabled = matches.count > 0) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.editor_find_previous),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onNext, enabled = matches.count > 0) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.editor_find_next),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.editor_find_close),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = replacement,
                    onValueChange = { replacement = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text(stringResource(R.string.editor_replace_hint)) },
                )
                IconButton(
                    onClick = { caseSensitive = !caseSensitive },
                    enabled = true,
                ) {
                    Text(
                        text = "Aa",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (caseSensitive) FontWeight.Bold else FontWeight.Normal,
                        color = if (caseSensitive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                TextButton(
                    onClick = { onReplaceCurrent(replacement) },
                    enabled = matches.count > 0,
                ) {
                    Text(stringResource(R.string.editor_replace_one))
                }
                TextButton(
                    onClick = { onReplaceAll(replacement) },
                    enabled = matches.count > 0,
                ) {
                    Text(stringResource(R.string.editor_replace_all))
                }
            }
            if (matches.truncated) {
                Text(
                    text = stringResource(R.string.editor_find_truncated, FindReplaceEngine.MAX_MATCHES),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RenameChapterDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_rename_title)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                label = { Text(stringResource(R.string.editor_rename_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title) },
                enabled = title.isNotBlank(),
            ) {
                Text(stringResource(R.string.editor_rename_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.editor_rename_cancel))
            }
        },
    )
}

@Composable
private fun EditorStyleDialog(
    style: EditorStyle,
    paragraphSettings: ParagraphFormatSettings,
    onStepFontSize: (Int) -> Unit,
    onStepLineHeight: (Float) -> Unit,
    onStepIndent: (Int) -> Unit,
    onToggleParagraphGap: (Boolean) -> Unit,
    onStepParagraphGap: (Int) -> Unit,
    onStepLetterSpacing: (Float) -> Unit,
    onStepTextAlign: () -> Unit,
    onStepHorizontalPadding: (Int) -> Unit,
    onStepBottomPadding: (Int) -> Unit,
    onStepTextColor: () -> Unit,
    onToggleDialogueHighlight: (Boolean) -> Unit,
    onStepDialogueHighlightColor: () -> Unit,
    importedFonts: List<File>,
    onSelectFont: (String) -> Unit,
    onImportFont: () -> Unit,
    onToggleChapterHeader: (Boolean) -> Unit,
    onStepChapterHeaderColor: () -> Unit,
    onToggleSentenceLead: (Boolean) -> Unit,
    onStepSentenceLeadScale: (Float) -> Unit,
    onToggleLineRule: (Boolean) -> Unit,
    onStepLineRulePercent: (Int) -> Unit,
    onStepLineRuleColor: () -> Unit,
    onToggleBreakMark: (Char) -> Unit,
    onAddCustomMarks: (String) -> Unit,
    onToggleFormatIndent: (Boolean) -> Unit,
    onToggleFormatBlankLine: (Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var customMarks by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_style_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_style_section_body),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                EditorFontSelector(
                    fontId = style.fontId,
                    importedFonts = importedFonts,
                    onSelectFont = onSelectFont,
                    onImportFont = onImportFont,
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_font_size, style.fontSizeSp),
                    canDecrease = style.fontSizeSp > EditorStyle.MIN_FONT_SIZE,
                    canIncrease = style.fontSizeSp < EditorStyle.MAX_FONT_SIZE,
                    onDecrease = { onStepFontSize(-1) },
                    onIncrease = { onStepFontSize(1) },
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_line_height, style.lineHeightMultiplier),
                    canDecrease = style.lineHeightMultiplier > EditorStyle.MIN_LINE_HEIGHT + 0.001f,
                    canIncrease = style.lineHeightMultiplier < EditorStyle.MAX_LINE_HEIGHT - 0.001f,
                    onDecrease = { onStepLineHeight(-EditorStyle.LINE_HEIGHT_STEP) },
                    onIncrease = { onStepLineHeight(EditorStyle.LINE_HEIGHT_STEP) },
                )
                StyleStepperRow(
                    label = stringResource(
                        R.string.editor_style_indent,
                        stringResource(R.string.editor_style_indent_value, style.firstLineIndentChars),
                    ),
                    canDecrease = style.firstLineIndentChars > EditorStyle.MIN_INDENT_CHARS,
                    canIncrease = style.firstLineIndentChars < EditorStyle.MAX_INDENT_CHARS,
                    onDecrease = { onStepIndent(-1) },
                    onIncrease = { onStepIndent(1) },
                )
                StyleSwitchRow(
                    label = stringResource(
                        R.string.editor_style_paragraph_gap,
                        if (style.paragraphGapEnabled) {
                            stringResource(R.string.editor_style_on)
                        } else {
                            stringResource(R.string.editor_style_off)
                        },
                    ),
                    checked = style.paragraphGapEnabled,
                    onCheckedChange = { enabled -> onToggleParagraphGap(enabled) },
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_paragraph_gap_value, style.paragraphGapSp),
                    canDecrease = style.paragraphGapEnabled &&
                        style.paragraphGapSp > EditorStyle.MIN_PARAGRAPH_GAP_SP,
                    canIncrease = style.paragraphGapEnabled &&
                        style.paragraphGapSp < EditorStyle.MAX_PARAGRAPH_GAP_SP,
                    onDecrease = { onStepParagraphGap(-EditorStyle.PARAGRAPH_GAP_STEP) },
                    onIncrease = { onStepParagraphGap(EditorStyle.PARAGRAPH_GAP_STEP) },
                )

                StyleStepperRow(
                    label = stringResource(R.string.editor_style_letter_spacing, style.letterSpacingPercent),
                    canDecrease = style.letterSpacingEm > EditorStyle.MIN_LETTER_SPACING + 0.001f,
                    canIncrease = style.letterSpacingEm < EditorStyle.MAX_LETTER_SPACING - 0.001f,
                    onDecrease = { onStepLetterSpacing(-EditorStyle.LETTER_SPACING_STEP) },
                    onIncrease = { onStepLetterSpacing(EditorStyle.LETTER_SPACING_STEP) },
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_align, stringResource(style.textAlign.labelRes())),
                    canDecrease = true,
                    canIncrease = true,
                    onDecrease = onStepTextAlign,
                    onIncrease = onStepTextAlign,
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_horizontal_padding, style.horizontalPaddingDp),
                    canDecrease = style.horizontalPaddingDp > EditorStyle.MIN_HORIZONTAL_PADDING,
                    canIncrease = style.horizontalPaddingDp < EditorStyle.MAX_HORIZONTAL_PADDING,
                    onDecrease = { onStepHorizontalPadding(-EditorStyle.HORIZONTAL_PADDING_STEP) },
                    onIncrease = { onStepHorizontalPadding(EditorStyle.HORIZONTAL_PADDING_STEP) },
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_bottom_padding, style.bottomPaddingDp),
                    canDecrease = style.bottomPaddingDp > EditorStyle.MIN_BOTTOM_PADDING,
                    canIncrease = style.bottomPaddingDp < EditorStyle.MAX_BOTTOM_PADDING,
                    onDecrease = { onStepBottomPadding(-EditorStyle.BOTTOM_PADDING_STEP) },
                    onIncrease = { onStepBottomPadding(EditorStyle.BOTTOM_PADDING_STEP) },
                )
                StyleStepperRow(
                    label = stringResource(
                        R.string.editor_style_text_color,
                        stringResource(style.textColor.labelRes()),
                    ),
                    canDecrease = true,
                    canIncrease = true,
                    onDecrease = onStepTextColor,
                    onIncrease = onStepTextColor,
                )
                StyleSwitchRow(
                    label = stringResource(
                        R.string.editor_style_dialogue_highlight,
                        if (style.dialogueHighlightEnabled) {
                            stringResource(R.string.editor_style_on)
                        } else {
                            stringResource(R.string.editor_style_off)
                        },
                    ),
                    checked = style.dialogueHighlightEnabled,
                    onCheckedChange = { enabled -> onToggleDialogueHighlight(enabled) },
                )

                StyleStepperRow(
                    label = stringResource(
                        R.string.editor_style_dialogue_color,
                        stringResource(style.dialogueHighlightColor.labelRes()),
                    ),
                    canDecrease = style.dialogueHighlightEnabled,
                    canIncrease = style.dialogueHighlightEnabled,
                    onDecrease = { onStepDialogueHighlightColor() },
                    onIncrease = { onStepDialogueHighlightColor() },
                )
                StyleSwitchRow(
                    label = stringResource(
                        R.string.editor_style_chapter_header,
                        if (style.chapterHeaderVisible) {
                            stringResource(R.string.editor_style_on)
                        } else {
                            stringResource(R.string.editor_style_off)
                        },
                    ),
                    checked = style.chapterHeaderVisible,
                    onCheckedChange = { visible -> onToggleChapterHeader(visible) },
                )
                StyleStepperRow(
                    label = stringResource(
                        R.string.editor_style_chapter_header_color,
                        stringResource(style.chapterHeaderColor.labelRes()),
                    ),
                    canDecrease = true,
                    canIncrease = true,
                    onDecrease = onStepChapterHeaderColor,
                    onIncrease = onStepChapterHeaderColor,
                )
                StyleSwitchRow(
                    label = stringResource(
                        R.string.editor_style_sentence_lead,
                        if (style.sentenceLeadEnabled) {
                            stringResource(R.string.editor_style_on)
                        } else {
                            stringResource(R.string.editor_style_off)
                        },
                    ),
                    checked = style.sentenceLeadEnabled,
                    onCheckedChange = { enabled -> onToggleSentenceLead(enabled) },
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_sentence_lead_scale, style.sentenceLeadPercent),
                    canDecrease = style.sentenceLeadEnabled &&
                        style.sentenceLeadScale > EditorStyle.MIN_SENTENCE_LEAD_SCALE + 0.001f,
                    canIncrease = style.sentenceLeadEnabled &&
                        style.sentenceLeadScale < EditorStyle.MAX_SENTENCE_LEAD_SCALE - 0.001f,
                    onDecrease = { onStepSentenceLeadScale(-EditorStyle.SENTENCE_LEAD_STEP) },
                    onIncrease = { onStepSentenceLeadScale(EditorStyle.SENTENCE_LEAD_STEP) },
                )
                StyleSwitchRow(
                    label = stringResource(
                        R.string.editor_style_line_rule,
                        if (style.lineRuleEnabled) {
                            stringResource(R.string.editor_style_on)
                        } else {
                            stringResource(R.string.editor_style_off)
                        },
                    ),
                    checked = style.lineRuleEnabled,
                    onCheckedChange = { enabled -> onToggleLineRule(enabled) },
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_line_rule_alpha, style.lineRulePercent),
                    canDecrease = style.lineRuleEnabled &&
                        style.lineRulePercent > EditorStyle.MIN_LINE_RULE_PERCENT,
                    canIncrease = style.lineRuleEnabled &&
                        style.lineRulePercent < EditorStyle.MAX_LINE_RULE_PERCENT,
                    onDecrease = { onStepLineRulePercent(-EditorStyle.LINE_RULE_STEP) },
                    onIncrease = { onStepLineRulePercent(EditorStyle.LINE_RULE_STEP) },
                )
                StyleStepperRow(
                    label = stringResource(
                        R.string.editor_style_line_rule_color,
                        stringResource(style.lineRuleColor.labelRes()),
                    ),
                    canDecrease = style.lineRuleEnabled,
                    canIncrease = style.lineRuleEnabled,
                    onDecrease = onStepLineRuleColor,
                    onIncrease = onStepLineRuleColor,
                )

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.editor_style_section_paragraph),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                StyleSwitchRow(
                    label = stringResource(
                        R.string.editor_style_format_indent,
                        if (paragraphSettings.indent) {
                            stringResource(R.string.editor_style_on)
                        } else {
                            stringResource(R.string.editor_style_off)
                        },
                    ),
                    checked = paragraphSettings.indent,
                    onCheckedChange = { enabled -> onToggleFormatIndent(enabled) },
                )
                StyleSwitchRow(
                    label = stringResource(
                        R.string.editor_style_format_blank_line,
                        if (paragraphSettings.blankLine) {
                            stringResource(R.string.editor_style_on)
                        } else {
                            stringResource(R.string.editor_style_off)
                        },
                    ),
                    checked = paragraphSettings.blankLine,
                    onCheckedChange = { enabled -> onToggleFormatBlankLine(enabled) },
                )
                Text(
                    text = stringResource(R.string.editor_style_break_marks),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ParagraphFormatSettings.BUILTIN_OPTIONS.forEach { mark ->
                        val selected = paragraphSettings.breakMarks.contains(mark)
                        AssistChip(
                            onClick = { onToggleBreakMark(mark) },
                            label = { Text(mark.toString()) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = customMarks,
                        onValueChange = { customMarks = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text(stringResource(R.string.editor_style_break_marks_custom)) },
                    )
                    TextButton(
                        onClick = {
                            onAddCustomMarks(customMarks)
                            customMarks = ""
                        },
                    ) {
                        Text(stringResource(R.string.editor_style_break_marks_add))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onReset) {
                Text(stringResource(R.string.editor_style_reset))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.editor_style_close))
            }
        },
    )
}

@Composable
private fun StyleSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StyleStepperRow(
    label: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDecrease, enabled = canDecrease) {
                Text(stringResource(R.string.editor_style_decrease))
            }
            TextButton(onClick = onIncrease, enabled = canIncrease) {
                Text(stringResource(R.string.editor_style_increase))
            }
        }
    }
}

/** 对齐偏好转成显示层的对齐方式。 */
private fun EditorTextAlign.toTextAlign(): TextAlign = when (this) {
    EditorTextAlign.Start -> TextAlign.Start
    EditorTextAlign.Center -> TextAlign.Center
    EditorTextAlign.End -> TextAlign.End
    EditorTextAlign.Justify -> TextAlign.Justify
}

/** 对齐偏好对应的文案资源。 */
private fun EditorTextAlign.labelRes(): Int = when (this) {
    EditorTextAlign.Start -> R.string.editor_style_align_start
    EditorTextAlign.Center -> R.string.editor_style_align_center
    EditorTextAlign.End -> R.string.editor_style_align_end
    EditorTextAlign.Justify -> R.string.editor_style_align_justify
}

/** 字色偏好转成实际写进正文样式的颜色，跟随主题时直接使用主题前景色。 */
private fun EditorTextColor.toColor(themeColor: Color): Color = when (this) {
    EditorTextColor.Theme -> themeColor
    EditorTextColor.Ink -> Color(0xFF1A1A1A)
    EditorTextColor.Sepia -> Color(0xFF5B4636)
    EditorTextColor.Green -> Color(0xFF1F4D3A)
    EditorTextColor.Navy -> Color(0xFF1B2A4A)
}

/** 字色偏好对应的文案资源。 */
private fun EditorTextColor.labelRes(): Int = when (this) {
    EditorTextColor.Theme -> R.string.editor_style_text_color_theme
    EditorTextColor.Ink -> R.string.editor_style_text_color_ink
    EditorTextColor.Sepia -> R.string.editor_style_text_color_sepia
    EditorTextColor.Green -> R.string.editor_style_text_color_green
    EditorTextColor.Navy -> R.string.editor_style_text_color_navy
}

/** 行间线条配色对应的实际颜色。 */
private fun EditorLineRuleColor.toColor(
    bodyColor: Color,
    accentColor: Color,
    mutedColor: Color,
): Color = when (this) {
    EditorLineRuleColor.Body -> bodyColor
    EditorLineRuleColor.Accent -> accentColor
    EditorLineRuleColor.Muted -> mutedColor
}

/** 行间线条配色对应的文案资源。 */
private fun EditorLineRuleColor.labelRes(): Int = when (this) {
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
@Composable
private fun EditorLineRules(
    layoutState: State<TextLayoutResult?>,
    scrollState: ScrollState,
    color: Color,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.clipToBounds()) {
        val layout = layoutState.value ?: return@Canvas
        if (layout.lineCount <= 0) return@Canvas
        val strokeWidth = LINE_RULE_STROKE_DP.dp.toPx()
        val ruleColor = color.copy(alpha = alpha)
        val scrollTop = scrollState.value.toFloat()
        val visibleBottom = scrollTop + size.height
        // 二分定位首条可见行，避免长章每帧从头遍历。
        var startLine = 0
        var low = 0
        var high = layout.lineCount - 1
        while (low <= high) {
            val mid = (low + high) / 2
            if (layout.getLineBottom(mid) <= scrollTop) {
                low = mid + 1
            } else {
                startLine = mid
                high = mid - 1
            }
        }
        var line = startLine
        while (line < layout.lineCount) {
            val lineBottom = layout.getLineBottom(line)
            if (lineBottom > visibleBottom) break
            val y = lineBottom - scrollTop - strokeWidth / 2f
            if (y >= 0f && y <= size.height) {
                drawLine(
                    color = ruleColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = strokeWidth,
                )
            }
            line++
        }
    }
}

/**
 * 常驻滚动条：不依赖滚动时才出现的手势提示，长章节里始终给出当前位置。
 *
 * 滑块高度按可视区与总内容的比例换算，位置按当前 scrollState.value 换算出偏移，
 * 只读 scrollState，不参与拖拽，避免和正文自身的滚动嵌套冲突。
 */
@Composable
private fun EditorScrollBar(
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
@Composable
private fun EditorFontSelector(
    fontId: String,
    importedFonts: List<File>,
    onSelectFont: (String) -> Unit,
    onImportFont: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.editor_style_font),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EditorFontCatalog.builtInOptions.forEach { option ->
                FilterChip(
                    selected = fontId == option.id,
                    onClick = { onSelectFont(option.id) },
                    label = {
                        Text(
                            text = stringResource(option.labelRes),
                            maxLines = 1,
                        )
                    },
                )
            }
            importedFonts.forEach { file ->
                val id = EditorFontCatalog.idOf(file)
                FilterChip(
                    selected = fontId == id,
                    onClick = { onSelectFont(id) },
                    label = {
                        Text(
                            text = file.nameWithoutExtension,
                            maxLines = 1,
                        )
                    },
                )
            }
        }
        TextButton(onClick = onImportFont) {
            Text(text = stringResource(R.string.editor_style_font_import))
        }
    }
}

/** 对话高亮配色，全部取中低饱和度的可读色，夜间模式下也不刺眼。 */
private fun EditorDialogueColor.toColor(themeColor: Color): Color = when (this) {
    EditorDialogueColor.Theme -> themeColor
    EditorDialogueColor.Blue -> Color(0xFF1D6FB8)
    EditorDialogueColor.Amber -> Color(0xFFB07D1A)
    EditorDialogueColor.Green -> Color(0xFF2E7D4F)
    EditorDialogueColor.Purple -> Color(0xFF6A4CA8)
    EditorDialogueColor.Rose -> Color(0xFFB3456A)
    EditorDialogueColor.Teal -> Color(0xFF1C7E7A)
    EditorDialogueColor.Gray -> Color(0xFF6B6B6B)
}

private fun EditorDialogueColor.labelRes(): Int = when (this) {
    EditorDialogueColor.Theme -> R.string.editor_dialogue_color_theme
    EditorDialogueColor.Blue -> R.string.editor_dialogue_color_blue
    EditorDialogueColor.Amber -> R.string.editor_dialogue_color_amber
    EditorDialogueColor.Green -> R.string.editor_dialogue_color_green
    EditorDialogueColor.Purple -> R.string.editor_dialogue_color_purple
    EditorDialogueColor.Rose -> R.string.editor_dialogue_color_rose
    EditorDialogueColor.Teal -> R.string.editor_dialogue_color_teal
    EditorDialogueColor.Gray -> R.string.editor_dialogue_color_gray
}
