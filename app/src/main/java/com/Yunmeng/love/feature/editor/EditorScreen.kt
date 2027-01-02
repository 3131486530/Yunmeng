package com.Yunmeng.love.feature.editor

import androidx.activity.compose.BackHandler
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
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
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.editor.EditorCursorStore
import com.Yunmeng.love.core.editor.EditorLastChapterStore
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
import com.Yunmeng.love.feature.kakuyomu.CompactTopBarTitleText
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.statusBarKeepHeight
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
import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.MutableState

@OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.FlowPreview::class)
/** 导出文件落在应用私有目录，再由 FileProvider 交给系统分享面板。 */
private const val EXPORT_DIR = "exports"

/** 章节标题不能用作文件名时的兜底名。 */
private const val EXPORT_FALLBACK_NAME = "chapter"

/** 文件名最长取这么多个字符，避免超长标题撑爆文件名长度上限。 */
private const val EXPORT_NAME_MAX_CHARS = 48

/** 文件名里不能出现的字符，一律换成下划线。 */
private val EXPORT_ILLEGAL_CHARS = Regex("""[\\/:*?"<>|\s]+""")

/** 目录侧滑栏右侧留出的宽度：就是一个顶栏图标按钮的触摸宽度，抽屉不铺满全屏。 */
private const val EditorDirectoryDrawerEdgeGap = 48

/**
 * 把绘制起点向上顶出一截，布局尺寸不变。
 *
 * 章节编辑器这一页在导航容器里照常让位状态栏（让位对所有页面恒定，转场时页面才不会被上下抽动），
 * 但目录抽屉要连状态栏那一条一起盖住，所以这一页自己把画布向上多铺一条状态栏的高度：
 * 子项按「原高度 + extraTop」测量、向上偏移 extraTop 放置，报给父级的尺寸仍是页面本身的大小，
 * 既不违反父约束，也不会改变任何内容在屏幕上的位置，只是顶部多出一块可绘制的区域。
 */
private fun Modifier.overflowTopBy(extraTop: Dp): Modifier = this.layout { measurable, constraints ->
    val extraPx = extraTop.roundToPx().coerceAtLeast(0)
    if (extraPx == 0) {
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    } else {
        // 测量时把上界放宽一圈，子项才能按「页面高 + 状态栏」铺开；
        // 报给父级的尺寸仍旧夹回约束范围，父级看到的还是原来那一页。
        val placeable = measurable.measure(
            constraints.copy(
                minHeight = constraints.minHeight + extraPx,
                maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + extraPx else constraints.maxHeight,
            ),
        )
        layout(
            width = if (constraints.hasBoundedWidth) constraints.constrainWidth(placeable.width) else placeable.width,
            height = if (constraints.hasBoundedHeight) constraints.constrainHeight(placeable.height) else placeable.height,
        ) {
            placeable.place(0, -extraPx)
        }
    }
}

@Composable
fun EditorScreen(
    novelId: Long,
    chapterId: Long,
    onBack: () -> Unit,
    onReadChapter: () -> Unit,
    onOpenGraph: () -> Unit = {},
    onOpenChapter: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    /** 退出时把正文原样回传，供词库编辑这类复用编辑器的场景取走内容。 */
    captureTextOnExit: ((String) -> Unit)? = null,
    /** 精简模式：隐藏阅读、更多、符号栏与快捷功能栏，只留纯文本编辑。 */
    minimalMode: Boolean = false,
    /**
     * 让整页画布向上多铺出一条状态栏的高度。
     *
     * 导航容器对每一页统一让位状态栏（让位恒定，转场里页面才不会被上下抽动），
     * 而这一页的目录抽屉要连状态栏那一条一起盖住，所以由页面自己把画布往上多铺一格：
     * 布局尺寸还是页面大小，只有绘制起点顶到屏幕最上沿，正文与顶栏的位置一点没变。
     * 页面不在导航容器里（词库编辑这类复用场景）时保持 false，否则内容会被顶出屏幕。
     */
    statusBarOverflow: Boolean = false,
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
    val chapterState by viewModel.chapter.collectAsStateWithLifecycle()
    // 自动保存每 700ms 会把字数与更新时间写回章节对象，每回写一次就是一个新对象：
    // 在这一层直接读它，等于每次落盘都把整页（正文区、底栏、目录抽屉、弹层）重组一遍。
    // 这一页真正用到的章节字段只有身份与标题，把值折成这两个键——字数与更新时间的回写
    // 从此不再牵动页面结构；顶栏的实时字数本来就有自己的订阅（见 EditorWordCountTitle），
    // 装载完成前的占位字数取进入本章时的值，够用。
    val chapter = remember(chapterState?.id, chapterState?.title) { chapterState }
    // 实时字数与保存状态都不在这一层订阅：字数每敲一个键都会变，
    // 在这一层读它等于让整页（正文区、底栏、抽屉、弹层）跟着每一次按键重组一遍。
    // 字数交给顶栏标题那个独立的小重组范围（见 EditorWordCountTitle），
    // 保存状态在这一页没有任何显示位（顶栏只显示字数），因此不再订阅。
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val findMatches by viewModel.matches.collectAsStateWithLifecycle()
    val activeMatchIndex by viewModel.activeMatchIndex.collectAsStateWithLifecycle()
    val caseSensitive by viewModel.caseSensitive.collectAsStateWithLifecycle()

    val editorPreferences = remember(application) { EditorPreferences(application) }
    val paragraphPreferences = remember(application) { ParagraphFormatPreferences(application) }
    val cursorStore = remember(application) { EditorCursorStore(application) }
    val lastChapterStore = remember(application) { EditorLastChapterStore(application) }
    val editorStyle by editorPreferences.style.collectAsStateWithLifecycle(initialValue = EditorStyle())
    val paragraphSettings by paragraphPreferences.settings
        .collectAsStateWithLifecycle(initialValue = ParagraphFormatSettings())
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // 目录侧滑栏：只从左侧向右滑或点顶栏目录图标打开，正文手势不受影响
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    // 侧滑栏不铺满全屏：右边固定留出一个顶栏图标按钮的宽度，正文一眼可见
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val drawerWidth = (screenWidthDp - EditorDirectoryDrawerEdgeGap).dp.coerceAtLeast(240.dp)
    val directoryChapters by viewModel.chapters.collectAsStateWithLifecycle()
    val directoryNovel by viewModel.novel.collectAsStateWithLifecycle()
    var pendingDeleteChapter by remember { mutableStateOf<ChapterEntity?>(null) }
    // 正文按块摊在 LazyColumn 上，滚动状态由列表持有；
    // 顶层只拿它记断点位置，不读每帧变化，敲字时这一层不跟着重组
    val listState = rememberLazyListState()

    val appliedFormatMessage = stringResource(R.string.editor_format_applied)
    val emptyFormatMessage = stringResource(R.string.editor_format_empty)
    val unchangedFormatMessage = stringResource(R.string.editor_format_unchanged)
    val replacedOneMessage = stringResource(R.string.editor_replace_one_done)
    val noMatchMessage = stringResource(R.string.editor_find_none)
    val replaceDoneTemplate = stringResource(R.string.editor_replace_done)
    val emptyLineMessage = stringResource(R.string.editor_line_empty)
    val lineMoveEdgeMessage = stringResource(R.string.editor_line_move_edge)
    val exportChooserLabel = stringResource(R.string.editor_export_chooser)
    val exportEmptyMessage = stringResource(R.string.editor_export_empty)
    val exportFailedMessage = stringResource(R.string.editor_export_failed)
    val exportDoneTemplate = stringResource(R.string.editor_export_done)

    // 导出本章：正文按块流式写文件（千万字不拼整章字符串），再交给系统分享面板。
    // 文件落在应用私有目录，由 FileProvider 授权临时读权限，导完不用留垃圾在中转目录。
    val exportChapter: () -> Unit = {
        scope.launch {
            if (viewModel.totalChars.value == 0) {
                snackbarHostState.showSnackbar(exportEmptyMessage)
                return@launch
            }
            val dir = File(application.filesDir, EXPORT_DIR)
            val rawName = chapter?.title.orEmpty().replace(EXPORT_ILLEGAL_CHARS, "_").trim()
            val safeName = rawName.ifBlank { EXPORT_FALLBACK_NAME }.take(EXPORT_NAME_MAX_CHARS)
            val target = File(dir, "$safeName.txt")
            // 写文件是 suspend 调用（正文拍完引用后在 IO 线程写），不能塞进 runCatching 的普通 lambda
            val written = runCatching {
                dir.mkdirs()
                viewModel.exportBlocks { texts ->
                    BufferedWriter(
                        OutputStreamWriter(FileOutputStream(target), Charsets.UTF_8),
                    ).use { writer -> texts.forEach { writer.write(it) } }
                }
            }.isSuccess
            if (!written || target.length() == 0L) {
                snackbarHostState.showSnackbar(exportFailedMessage)
                return@launch
            }
            val shared = runCatching {
                val uri = FileProvider.getUriForFile(
                    application,
                    "${application.packageName}.fileprovider",
                    target,
                )
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, chapter?.title.orEmpty())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                application.startActivity(
                    Intent.createChooser(send, exportChooserLabel)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
            if (shared) {
                snackbarHostState.showSnackbar(exportDoneTemplate.format(target.name))
            } else {
                snackbarHostState.showSnackbar(exportFailedMessage)
            }
        }
        Unit
    }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showStyle by remember { mutableStateOf(false) }
    var showNameGen by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    var showQuickConfig by remember { mutableStateOf(false) }

    val editorTitleLabel = stringResource(R.string.editor_title)
    val chapterTitleLabel = chapter?.title?.takeIf { it.isNotBlank() } ?: editorTitleLabel

    // 进页不做遮罩、不做预览、不做等待：整章一次性装载，排版只走一次，进页即正文。
    val leaveEditor = {
        viewModel.saveNow()
        val cursor = viewModel.globalCursor()
        // 关闭时不必读整章像素滚动：光标已经能确定章节内的落脚点
        scope.launch { cursorStore.save(chapterId, cursor, 0) }
        // 直接取内存里的正文，不依赖异步落库
        captureTextOnExit?.invoke(viewModel.captureText())
        onBack()
    }
    BackHandler(onBack = leaveEditor)

    val bodyLoaded by viewModel.contentLoaded.collectAsStateWithLifecycle()
    // 顶栏字数：正文还在装载时直接用章节行上的字数，避免进页瞬间显示 0 或一路往上跳。
    // 装载完成后再切回块模型累加出来的实时字数，两者口径都是 TextMetrics.countWords。
    val settledWordCount = remember(chapter?.id, chapter?.wordCount) { chapter?.wordCount }

    // 记住这部作品最后编辑的章节：从书架点开作品时直接落回这一章，而不是每次都回到第一章。
    // 等章节实体真正读出来再记，避免路由里带了个已删的 id 也把记录写脏。
    LaunchedEffect(chapter?.id) {
        val current = chapter ?: return@LaunchedEffect
        lastChapterStore.save(current.novelId, current.id)
    }

    // 上次退出的光标位置决定进页后落到哪里，读一次就够。
    // 用路由里的 chapterId 直接读，不等章节实体落地。
    val savedPosition by produceState<EditorReadingPosition?>(null, chapterId) {
        value = cursorStore.positionOf(chapterId).first()
    }

    // 整章装完后恢复光标与块内偏移；滚动定位交给正文区一次对齐，这里不再反复试位
    LaunchedEffect(chapter?.id, bodyLoaded, savedPosition) {
        if (!bodyLoaded) return@LaunchedEffect
        val position = savedPosition ?: return@LaunchedEffect
        viewModel.restorePosition(position.cursor, position.scroll)
    }

    // 光标与滚动位置随手写随手记，避免退出时协程被取消导致丢失。
    // 记的是整章偏移（块下标 + 块内偏移换算），块边界怎么切都不影响断点续写
    LaunchedEffect(chapterId) {
        snapshotFlow {
            Triple(
                viewModel.globalCursor(),
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
            )
        }
            .debounce(400L)
            .collect { (cursor, _, firstOffset) ->
                if (!viewModel.contentLoaded.value) return@collect
                cursorStore.save(chapterId, cursor, firstOffset)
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
    // 隐藏手机状态栏现在由根组合统一收口（全局生效，不再随编辑器进出反复显隐）：
    // 开关仍然在这个页面的「更多」面板里改，窗口这一层不由本页负责。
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
    // 输入内核与块模型共用一张交接票据：这轮按键改了哪一段，输入层算过一次就够，
    // 提交侧不必再把整块正文比一遍。票据核对不过时提交侧自己回退，正确性不依赖它
    val inputTransformation = remember(inputSettings, viewModel) {
        EditorInputTransformation(inputSettings, viewModel.editTickets)
    }
    val copyDoneMessage = stringResource(R.string.editor_copy_all_done)
    val copyEmptyMessage = stringResource(R.string.editor_copy_all_empty)
    // 快捷功能栏每一项都直接复用编辑器与作品层级已有的能力，不新开页面、不复制逻辑
    val handleQuickAction: (EditorQuickAction) -> Unit = { action ->
        when (action) {
            EditorQuickAction.NameGen -> showNameGen = true
            EditorQuickAction.Reader -> onReadChapter()
            EditorQuickAction.Graph -> onOpenGraph()
            EditorQuickAction.NewChapter -> viewModel.createChapter(onCreated = onOpenChapter)
            EditorQuickAction.CopyAll -> {
                // 复制全部是一次性动作，这里才把块拼成整章，日常编辑不拼
                val fullText = viewModel.captureText()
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
    // 状态栏那一条的高度是固定的：隐藏开关只把时间、电量这些信息隐掉，高度留着，
    // 顶栏、抽屉书名行都从这里让位，开关状态变化时两者的位置都不会跳。
    val statusBarTop = statusBarKeepHeight()

    ModalNavigationDrawer(
        drawerState = drawerState,
        // 导航容器对所有页面统一让位状态栏，这一页的内容起点就在状态栏下沿。
        // 目录抽屉要连状态栏那一条一起盖住，所以整页画布向上多铺一条状态栏的高度：
        // 正文、顶栏在屏幕上的位置一点没变，只是顶部多出一块能画的区域，抽屉面板直接铺到屏幕最顶。
        // 词库编辑这类不在导航容器里的复用场景传 false，不去顶出屏幕。
        modifier = if (statusBarOverflow) Modifier.overflowTopBy(statusBarTop) else Modifier,
        // 沉浸写作时禁掉手势，避免误触；正常模式只认从左边框向右滑
        gesturesEnabled = !minimalMode,
        // 右侧留出来的那一窄条是正文本身，不压暗：不要遮罩，露出来的就是顶栏下面那块正文
        scrimColor = Color.Transparent,
        drawerContent = {
            // 抽屉从屏幕最顶铺下来：这一页的顶边不再让位给状态栏，面板铺满整高，
            // 状态栏那一条也被面板盖住，右侧只留出固定的那一窄条给正文。
            Box(modifier = Modifier.fillMaxHeight().requiredWidth(drawerWidth)) {
            // 面板整体照抄章节编辑器顶部工具栏那层 Surface：直角、surface 同色、tonal 0、
            // shadowElevation 8dp。抽屉右侧露出来的那条就是这层阴影投出来的，和顶栏底部
            // 是同一套参数，不是透明也不是压暗遮罩，正文不做任何处理。
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 8.dp,
            ) {
                EditorChapterDrawer(
                    novelTitle = directoryNovel?.title.orEmpty(),
                    chapters = directoryChapters,
                    currentChapterId = chapterId,
                    // 拉开（含正在拉开的动画）就算打开：目录要在这时候滚到当前章节
                    isOpen = drawerState.isOpen || drawerState.targetValue == DrawerValue.Open,
                    onOpenChapter = { targetId ->
                        scope.launch { drawerState.close() }
                        if (targetId != chapterId) onOpenChapter(targetId)
                    },
                    onDeleteChapter = { target -> pendingDeleteChapter = target },
                    onMoveChapter = viewModel::moveChapter,
                    onNewChapter = {
                        scope.launch { drawerState.close() }
                        viewModel.createChapter(onCreated = onOpenChapter)
                    },
                    // 面板底铺到屏幕顶，内容只避开状态栏那一条：书名行和章节编辑器顶栏同一基线。
                    // 用固定高度而不是 windowInsetsPadding，隐藏状态栏图标后 insets 归零时书名行不会顶到屏幕边。
                    modifier = Modifier.padding(top = statusBarTop),
                )
            }

            // 状态栏那一条（书名行上方那块空带）用不透明同色块压在最上面，和章节编辑器顶栏
            // 顶部完全一样：顶栏/书名行自身的 elevation 投影会向上溢出到这条空带里，露出一道
            // 横向阴影，顶部就融不进背景。编辑器顶栏是靠「顶栏画完再盖一层同色块」压掉的，
            // 这里把那层盖块提到面板之上、按屏幕坐标整条盖住，绘制顺序在面板与书名行之后，
            // 不受面板裁剪影响，顶部只剩背景色，只留书名行底部那一道阴影。
            if (statusBarTop > 0.dp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .height(statusBarTop)
                        .background(MaterialTheme.colorScheme.surface),
                )
            }
            }
        },
    ) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier,
    ) { innerPadding ->
        // 页面顶边不再由根 Scaffold 让位，正文这层自己避开状态栏那一条；高度用固定值，
        // 隐藏状态栏图标后 insets 归零时正文不会整体上移，顶栏也不会贴到屏幕最上沿
        Column(modifier = Modifier.fillMaxSize().padding(top = statusBarTop)) {
            KakuyomuCompactTopBar(
                // 字数不进这一层的字符串参数：它是每键都变的，放这里会把整页一起拖着重组。
                // 真正显示由下面的 titleContent 插槽负责，那个插槽自带独立重组范围。
                title = "",
                titleContent = {
                    EditorWordCountTitle(
                        viewModel = viewModel,
                        bodyLoaded = bodyLoaded,
                        settledWordCount = settledWordCount,
                        rowHeight = EDITOR_TOP_BAR_ROW_HEIGHT,
                    )
                },
                subtitle = null,
                onBack = leaveEditor,
                // 写稿时不看翻译额度，标题行只放字数与撤销重做这类编辑动作
                showQuotaChip = false,
                // 行高定死成和目录侧滑栏书名行同一个常量：抽屉拉开时两层的顶边、底边都齐平
                titleRowHeight = EDITOR_TOP_BAR_ROW_HEIGHT,
                // 状态栏那一条的同色盖块用固定高度：隐藏图标后 insets 归零，顶栏阴影不会露到屏幕顶
                statusBarCover = statusBarTop,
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

                    if (!minimalMode) {
                        EditorIconButton(
                            icon = Icons.AutoMirrored.Filled.List,
                            label = stringResource(R.string.editor_toc),
                            onClick = { scope.launch { drawerState.open() } },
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
                                    shape = ExpressiveMenuItemShape(0, 4),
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
                                    shape = ExpressiveMenuItemShape(1, 4),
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
                                    shape = ExpressiveMenuItemShape(2, 4),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                                ExpressiveMenuItem(
                                    onClick = {
                                        showMoreMenu = false
                                        exportChapter()
                                    },
                                    text = { Text(stringResource(R.string.editor_export_chapter)) },
                                    shape = ExpressiveMenuItemShape(3, 4),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Share,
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
                                    shape = ExpressiveMenuItemShape(0, 4),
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
                                    shape = ExpressiveMenuItemShape(1, 4),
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
                                    shape = ExpressiveMenuItemShape(2, 4),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardReturn,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                                ExpressiveMenuSwitchItem(
                                    checked = inputSettings.hideSystemStatusBar,
                                    onCheckedChange = { hidden ->
                                        scope.launch { editorPreferences.setHideSystemStatusBar(hidden) }
                                    },
                                    text = { Text(stringResource(R.string.editor_hide_status_bar)) },
                                    shape = ExpressiveMenuItemShape(3, 4),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.VisibilityOff,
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
                    // 章节名不再限制单行：长标题自己折行显示，最多铺到五行，正文区照常往下顺延
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 5),
                )
            }
            // 正文编辑区整块下沉成独立组件：正文输入法、自绘光标、行间线条、底栏与滚动条
            // 都收在里面，只在正文结构变化时重组；顶栏、查找面板、样式面板不再被敲字拖着刷新。
            EditorBodyArea(
                viewModel = viewModel,
                minimalMode = minimalMode,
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
                listState = listState,
                bodyLoaded = bodyLoaded,
                // 选区复制、剪切、删除的提示统一走页面底部 snackbar，不额外弹对话框
                onNotice = { message -> scope.launch { snackbarHostState.showSnackbar(message) } },
            )
        }
    }
    }

    val deleteTarget = pendingDeleteChapter
    if (deleteTarget != null) {
        ExpressiveAlertDialog(
            onDismissRequest = { pendingDeleteChapter = null },
            title = { Text(text = stringResource(R.string.writer_delete_chapter)) },
            text = {
                val targetTitle = deleteTarget.title.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.novel_untitled)
                Text(text = stringResource(R.string.writer_delete_chapter_message, targetTitle))
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeleteChapter = null
                    viewModel.deleteChapter(deleteTarget.id) {
                        // 删掉的正是当前章：切到剩下最近的一章，一章不剩就现建一章，页面不空转
                        if (deleteTarget.id == chapterId) {
                            val next = directoryChapters.firstOrNull { it.id != deleteTarget.id }
                            if (next != null) {
                                onOpenChapter(next.id)
                            } else {
                                viewModel.createChapter(onCreated = onOpenChapter)
                            }
                        }
                    }
                }) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteChapter = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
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

/** 顶栏字数的显示收敛延迟：连打时顶栏每秒最多重排几次，停手后立即落到准确值。 */
private const val WORD_COUNT_SHOW_DELAY_MS = 200L

/**
 * 顶栏里的实时字数。
 *
 * 单独抽成一个可组合函数，是因为它的输入（字数）每敲一个键都会变一次：
 * 把它关在自己的重组范围里，敲字时只有这一个 Text 重新量一遍，
 * 正文区、底栏工具栏、目录抽屉都不会被这份每秒十几次的变化带上。
 *
 * 正文还没装载完时先显示章节行上落的字数，避免进页瞬间显示 0 或者一路往上跳；
 * 装载完成后切到块模型累加出来的实时字数，两边口径都是 TextMetrics.countWords。
 */
@Composable
private fun EditorWordCountTitle(
    viewModel: EditorViewModel,
    bodyLoaded: Boolean,
    settledWordCount: Int?,
    rowHeight: Dp,
) {
    // 打字时每敲一个键字数都会变一次，这一条标题就得重新排一次版：字符串要重新拼，
    // 文本要重新量一遍宽度。显示上留一个收敛延迟就够了——连打时每秒最多更新几次，
    // 停手之后立刻落到准确值，省掉的是每键一次顶栏测量
    val liveWordCount by produceState(
        initialValue = viewModel.wordCount.value,
        key1 = viewModel,
    ) {
        viewModel.wordCount.collect { value ->
            // collect 里挂着这段延迟，连打期间上游是 StateFlow 的合并语义：
            // 中间那些字数根本不会送到这里，只留最新的一次数完
            delay(WORD_COUNT_SHOW_DELAY_MS)
            this@produceState.value = value
        }
    }
    val wordCount = if (bodyLoaded) liveWordCount else settledWordCount ?: liveWordCount
    CompactTopBarTitleText(
        title = stringResource(R.string.editor_word_count, wordCount),
        titleRowHeight = rowHeight,
    )
}
