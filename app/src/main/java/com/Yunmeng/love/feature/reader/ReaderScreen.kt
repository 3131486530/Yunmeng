package com.Yunmeng.love.feature.reader

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.core.reader.ReaderPage
import com.Yunmeng.love.core.reader.ReaderPaginator
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.reader.ReaderStyle
import com.Yunmeng.love.core.tts.ReaderSpeechController
import com.Yunmeng.love.feature.bookshelf.BookshelfViewModel
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveMenuPanelHeader
import com.Yunmeng.love.ui.ExpressiveMenuPanelScrollColumn
import com.Yunmeng.love.ui.ExpressiveStepperRow
import com.Yunmeng.love.ui.ExpressiveTocRow
import com.Yunmeng.love.ui.expressiveMenuPanelMaxHeight
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    onOpenNovel: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: BookshelfViewModel = viewModel(
        factory = viewModelFactory {
            initializer { BookshelfViewModel(
                    novelDao = application.container.novelDao,
                    chapterDao = application.container.chapterDao,
                    coverStore = application.container.coverStore,
                ) }
        },
    )
    val novels by viewModel.novels.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.reader_title),
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (novels.isEmpty()) {
                    ReaderEmpty(modifier = Modifier.padding(padding))
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Text(
                                text = stringResource(R.string.reader_pick_novel),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        items(novels, key = { it.id }) { novel ->
                            PickNovelCard(novel = novel, onClick = { onOpenNovel(novel.id) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderEmpty(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = stringResource(R.string.bookshelf_empty_title), style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = stringResource(R.string.bookshelf_empty_desc), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PickNovelCard(novel: NovelEntity, onClick: () -> Unit) {
    val untitled = stringResource(R.string.novel_untitled)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = novel.title.ifBlank { untitled },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.novel_meta, novel.chapterCount, novel.wordCount),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private data class ReaderPalette(
    val background: Color,
    val content: Color,
    val secondary: Color,
)

/** 阅读页配色直接取自应用主题，与编辑器保持完全一致的底色与文字色。 */
@Composable
private fun readerPalette(): ReaderPalette {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme) {
        ReaderPalette(
            background = scheme.background,
            content = scheme.onBackground,
            secondary = scheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingScreen(
    novelId: Long,
    startChapterId: Long? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: ReadingViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                ReadingViewModel(
                    novelDao = application.container.novelDao,
                    chapterDao = application.container.chapterDao,
                    progressDao = application.container.readProgressDao,
                    preferences = application.container.readerPreferences,
                    novelId = novelId,
                    startChapterId = startChapterId,
                )
            }
        },
    )
    val novel by viewModel.novel.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val currentChapter by viewModel.currentChapter.collectAsStateWithLifecycle()
    val style by viewModel.style.collectAsStateWithLifecycle()
    val restoreIndex by viewModel.restoreParagraphIndex.collectAsStateWithLifecycle()

    var showToc by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // 顶栏为浮层，默认隐藏；点击屏幕中间切换显示。正文始终按满高排版并预留顶栏高度的空白，
    // 因此顶栏显隐不改变可用高度，不会触发重新分页，也不遮挡正文。
    var chromeVisible by rememberSaveable { mutableStateOf(false) }

    val palette = readerPalette()
    val bodyStyle = remember(
        style.fontSizeSp,
        style.lineHeightMultiplier,
        style.serifEnabled,
        style.fontId,
        style.fontColorArgb,
    ) {
        TextStyle(
            fontSize = style.fontSizeSp.sp,
            lineHeight = (style.fontSizeSp * style.lineHeightMultiplier).sp,
            // 设置里指定了全局字体时优先用它，未指定（系统字体）再沿用衬线开关。
            fontFamily = EditorFontCatalog.familyOf(application, style.fontId)
                ?: if (style.serifEnabled) FontFamily.Serif else FontFamily.Default,
            // 全局字体颜色选了自定义色就照它渲染，跟随主题时交给外层内容色。
            color = if (style.fontColorArgb == ReaderStyle.COLOR_FOLLOW_THEME) {
                Color.Unspecified
            } else {
                Color(style.fontColorArgb)
            },
        )
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val chapterText = currentChapter?.content.orEmpty()
    val paragraphStarts = remember(chapterText) { ReaderPaginator.paragraphStartsOf(chapterText) }

    var pages by remember(currentChapter?.id) { mutableStateOf<List<ReaderPage>>(emptyList()) }
    var pageIndex by remember(currentChapter?.id) { mutableIntStateOf(0) }
    var anchorOffset by remember(currentChapter?.id) { mutableStateOf(0) }
    var lastChapterId by remember { mutableStateOf<Long?>(null) }
    var pendingLastPage by remember { mutableStateOf(false) }

    val currentIndex = chapters.indexOfFirst { it.id == currentChapter?.id }
    val canGoPrevious = currentIndex > 0
    val canGoNext = currentIndex >= 0 && currentIndex < chapters.lastIndex

    val context = LocalContext.current
    val pageText = pages.getOrNull(pageIndex)?.textOf(chapterText).orEmpty()

    val speech = remember { ReaderSpeechController(context) }
    DisposableEffect(Unit) { onDispose { speech.release() } }
    val speechState by speech.state.collectAsStateWithLifecycle()
    LaunchedEffect(speechState.error) {
        val message = speechState.error ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    val highlightedPage: AnnotatedString = remember(
        pageText,
        speechState.speaking,
        speechState.sentenceIndex,
        speechState.spokenText,
        palette.content,
    ) {
        val range = speechState.sentences.getOrNull(speechState.sentenceIndex)
        if (speechState.speaking && speechState.spokenText == pageText && range != null && range.last < pageText.length) {
            buildAnnotatedString {
                append(pageText)
                addStyle(SpanStyle(background = palette.content.copy(alpha = 0.14f)), range.first, range.last + 1)
            }
        } else {
            AnnotatedString(pageText)
        }
    }

    val translateScope = rememberCoroutineScope()
    var translateOpen by remember { mutableStateOf(false) }
    var translating by remember { mutableStateOf(false) }
    var translatedText by remember { mutableStateOf("") }
    var translateError by remember { mutableStateOf<String?>(null) }
    var translateTarget by remember { mutableStateOf("") }
    var translateQueuedSeconds by remember { mutableStateOf(0) }

    fun runTranslate() {
        if (translating) return
        translateOpen = true
        translateError = null
        translatedText = ""
        translateQueuedSeconds = 0
        if (pageText.isBlank()) {
            translating = false
            translateError = "当前页没有可翻译的文字"
            return
        }
        translating = true
        translateScope.launch {
            val settings = application.container.translatePreferences.settings.first()
            translateTarget = settings.targetLanguage
            val result = application.container.translateClient.translate(
                settings = settings,
                text = pageText,
                onQueued = { waitMillis ->
                    translateQueuedSeconds =
                        ((waitMillis + 999L) / 1000L).toInt().coerceAtLeast(1)
                },
            )
            translating = false
            translateQueuedSeconds = 0
            result.fold(
                onSuccess = { translatedText = it },
                onFailure = { error -> translateError = error.message ?: "翻译失败" },
            )
        }
    }

    fun saveCurrentPage() {
        val page = pages.getOrNull(pageIndex) ?: return
        viewModel.saveProgressNow(page.paragraphIndex)
    }

    fun goPage(delta: Int) {
        if (pages.isEmpty()) return
        val target = pageIndex + delta
        if (target in pages.indices) {
            pageIndex = target
            return
        }
        if (delta > 0) {
            if (!canGoNext) return
            pendingLastPage = false
            viewModel.nextChapter()
        } else {
            if (!canGoPrevious) return
            pendingLastPage = true
            viewModel.previousChapter()
        }
    }

    fun leaveReader() {
        saveCurrentPage()
        onBack()
    }

    BackHandler { leaveReader() }

    LaunchedEffect(pageIndex, currentChapter?.id) { speech.stop() }

    LaunchedEffect(pageIndex, pages) {
        val page = pages.getOrNull(pageIndex) ?: return@LaunchedEffect
        anchorOffset = page.startOffset
    }

    LaunchedEffect(pageIndex, pages) {
        val page = pages.getOrNull(pageIndex) ?: return@LaunchedEffect
        delay(READER_PROGRESS_DEBOUNCE_MILLIS)
        viewModel.saveProgress(page.paragraphIndex)
    }

    val headerNovelTitle = novel?.title.orEmpty()
    val headerChapterTitle = currentChapter?.title.orEmpty()
    val headerUntitled = stringResource(R.string.novel_untitled)
    val headerReaderTitle = when {
        headerChapterTitle.isNotBlank() -> headerChapterTitle
        headerNovelTitle.isNotBlank() -> headerNovelTitle
        else -> headerUntitled
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        containerColor = palette.background,
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(palette.background)
                    .padding(padding),
            ) {
                val horizontalPadding = 22.dp
                val verticalPadding = 16.dp
                val footerHeight = 26.dp
                val textWidthPx = with(density) {
                    (maxWidth - horizontalPadding * 2).roundToPx().coerceAtLeast(0)
                }
                val textHeightPx = with(density) {
                    (maxHeight - verticalPadding * 2 - footerHeight).roundToPx().coerceAtLeast(0)
                }

                val paginated = remember(chapterText, bodyStyle, textWidthPx, textHeightPx) {
                    ReaderPaginator.paginate(
                        text = chapterText,
                        measurer = measurer,
                        style = bodyStyle,
                        widthPx = textWidthPx,
                        heightPx = textHeightPx,
                        layoutDirection = layoutDirection,
                    )
                }

                LaunchedEffect(paginated, currentChapter?.id) {
                    val chapterChanged = lastChapterId != currentChapter?.id
                    lastChapterId = currentChapter?.id
                    pages = paginated
                    if (paginated.isEmpty()) {
                        pageIndex = 0
                        return@LaunchedEffect
                    }
                    val targetOffset = if (chapterChanged) {
                        val paragraphIndex = restoreIndex.coerceIn(0, paragraphStarts.lastIndex)
                        paragraphStarts[paragraphIndex]
                    } else {
                        anchorOffset
                    }
                    val targetIndex = if (chapterChanged && pendingLastPage) {
                        paginated.lastIndex
                    } else {
                        paginated.indexOfLast { it.startOffset <= targetOffset }.coerceAtLeast(0)
                    }
                    pageIndex = targetIndex.coerceIn(0, paginated.lastIndex)
                    pendingLastPage = false
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .pointerInput(paginated.size, currentIndex) {
                                detectTapGestures { offset ->
                                    val width = size.width.toFloat()
                                    when {
                                        offset.x < width / 3f -> goPage(-1)
                                        offset.x > width * 2f / 3f -> goPage(1)
                                        else -> chromeVisible = !chromeVisible
                                    }
                                }
                            }
                            .pointerInput(paginated.size, currentIndex) {
                                val threshold = READER_SWIPE_THRESHOLD_DP.dp.toPx()
                                var accumulated = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { accumulated = 0f },
                                    onDragEnd = {
                                        when {
                                            accumulated <= -threshold -> goPage(1)
                                            accumulated >= threshold -> goPage(-1)
                                        }
                                        accumulated = 0f
                                    },
                                ) { _, dragAmount -> accumulated += dragAmount }
                            },
                    ) {
                        if (paginated.isEmpty()) {
                            Text(
                                text = stringResource(R.string.reader_chapter_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.secondary,
                            )
                        } else {
                            Text(
                                text = highlightedPage,
                                style = bodyStyle,
                                color = palette.content,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clipToBounds(),
                            )
                        }
                    }
                    // 底部只保留页码，放在原先章节位置（右端）。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(footerHeight),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.reader_page_position,
                                pageIndex + 1,
                                pages.size.coerceAtLeast(1),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondary,
                        )
                    }
                }
                if (chromeVisible) {
                    ReaderTopBar(
                        title = headerReaderTitle,
                        speaking = speechState.speaking,
                        tocExpanded = showToc,
                        settingsExpanded = showSettings,
                        translateExpanded = translateOpen,
                        tocPanel = {
                            ReaderTocPanel(
                                chapters = chapters,
                                currentChapterId = currentChapter?.id,
                                onClose = { showToc = false },
                                onPick = { chapterId ->
                                    showToc = false
                                    pendingLastPage = false
                                    viewModel.openChapter(chapterId)
                                },
                            )
                        },
                        settingsPanel = {
                            ReaderSettingsPanel(
                                style = style,
                                onFontSizeChange = { delta -> viewModel.stepFontSize(delta) },
                                onLineHeightChange = { delta -> viewModel.stepLineHeight(delta) },
                                onFontChange = { fontId -> viewModel.setFontId(fontId) },
                                onClose = { showSettings = false },
                            )
                        },
                        translatePanel = {
                            ReaderTranslatePanel(
                                targetTitle = translateTarget,
                                translating = translating,
                                queuedSeconds = translateQueuedSeconds,
                                error = translateError,
                                translatedText = translatedText,
                                bodyStyle = bodyStyle,
                                contentColor = palette.content,
                                onClose = { translateOpen = false },
                            )
                        },
                        onTocDismiss = { showToc = false },
                        onSettingsDismiss = { showSettings = false },
                        onTranslateDismiss = { translateOpen = false },
                        modifier = Modifier.align(Alignment.TopCenter),
                        onBack = { leaveReader() },
                        onSpeak = {
                            if (speechState.speaking) {
                                speech.stop()
                            } else {
                                speech.speak(pageText)
                            }
                        },
                        onTranslate = { runTranslate() },
                        onToc = { showToc = true },
                        onSettings = { showSettings = true },
                    )
                }
            }
        }
    }

}

/**
 * 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。
 */
@Composable
private fun ReaderTocPanel(
    chapters: List<ChapterEntity>,
    currentChapterId: Long?,
    onClose: () -> Unit,
    onPick: (Long) -> Unit,
) {
    ExpressiveMenuPanelScrollColumn {
        ExpressiveMenuPanelHeader(
            title = stringResource(R.string.reader_toc),
            onClose = onClose,
        )
        chapters.forEachIndexed { index, chapter ->
            TocRow(
                chapter = chapter,
                index = index,
                selected = chapter.id == currentChapterId,
                onClick = { onPick(chapter.id) },
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

/* 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。 */
@Composable
private fun ReaderTranslatePanel(
    targetTitle: String,
    translating: Boolean,
    queuedSeconds: Int,
    error: String?,
    translatedText: String,
    bodyStyle: TextStyle,
    contentColor: Color,
    onClose: () -> Unit,
) {
    ExpressiveMenuPanelScrollColumn {
        ExpressiveMenuPanelHeader(
            title = if (targetTitle.isBlank()) {
                stringResource(R.string.reader_translate)
            } else {
                stringResource(R.string.reader_translate_title, targetTitle)
            },
            onClose = onClose,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            when {
                translating -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = if (queuedSeconds > 0) {
                            stringResource(R.string.reader_translate_queued, queuedSeconds)
                        } else {
                            stringResource(R.string.reader_translate_running)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                error != null -> Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                else -> Text(
                    text = translatedText,
                    style = bodyStyle,
                    color = contentColor,
                )
            }
        }
    }
}

private const val READER_PROGRESS_DEBOUNCE_MILLIS = 600L
private const val READER_SWIPE_THRESHOLD_DP = 48

@Composable
private fun TocRow(
    chapter: ChapterEntity,
    index: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val untitled = stringResource(R.string.novel_untitled)
    ExpressiveTocRow(
        title = stringResource(
            R.string.reader_toc_entry,
            index + 1,
            chapter.title.ifBlank { untitled },
        ),
        subtitle = stringResource(R.string.editor_word_count, chapter.wordCount),
        selected = selected,
        onClick = onClick,
    )
}

/* 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。 */
@Composable
private fun ReaderSettingsPanel(
    style: ReaderStyle,
    onFontSizeChange: (Int) -> Unit,
    onLineHeightChange: (Float) -> Unit,
    onFontChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    ExpressiveMenuPanelScrollColumn {
        ExpressiveMenuPanelHeader(
            title = stringResource(R.string.reader_settings),
            onClose = onClose,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            StepperRow(
                label = stringResource(R.string.reader_font_size),
                value = stringResource(R.string.reader_font_size_value, style.fontSizeSp),
                onDecrease = { onFontSizeChange(-1) },
                onIncrease = { onFontSizeChange(1) },
            )

            StepperRow(
                label = stringResource(R.string.reader_line_height),
                value = stringResource(R.string.reader_line_height_value, style.lineHeightMultiplier),
                onDecrease = { onLineHeightChange(-ReaderStyle.LINE_HEIGHT_STEP) },
                onIncrease = { onLineHeightChange(ReaderStyle.LINE_HEIGHT_STEP) },
            )

            // 阅读页正文字体独立设置：只影响阅读正文，与设置页的全局字体互不干涉。
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = stringResource(R.string.reader_font_family), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        EditorFontCatalog.SYSTEM_FONT_ID to R.string.editor_style_font_system,
                        EditorFontCatalog.SANS_FONT_ID to R.string.editor_style_font_sans,
                        EditorFontCatalog.SERIF_FONT_ID to R.string.editor_style_font_serif,
                        EditorFontCatalog.MONO_FONT_ID to R.string.editor_style_font_mono,
                    ).forEach { (id, labelRes) ->
                        FilterChip(
                            selected = style.fontId == id ||
                                (id == EditorFontCatalog.SERIF_FONT_ID &&
                                    style.fontId == EditorFontCatalog.SYSTEM_FONT_ID &&
                                    style.serifEnabled),
                            onClick = { onFontChange(id) },
                            label = { Text(text = stringResource(labelRes)) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 阅读页浮层顶栏：覆盖在正文上方的固定留白区域，不参与正文布局计量，
 * 因此显示或隐藏都不会改变正文可用高度、不会触发重新分页。
 */
@Composable
private fun ReaderTopBar(
    title: String,
    speaking: Boolean,
    tocExpanded: Boolean,
    settingsExpanded: Boolean,
    translateExpanded: Boolean,
    tocPanel: @Composable ColumnScope.() -> Unit,
    settingsPanel: @Composable ColumnScope.() -> Unit,
    translatePanel: @Composable ColumnScope.() -> Unit,
    onTocDismiss: () -> Unit,
    onSettingsDismiss: () -> Unit,
    onTranslateDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onSpeak: () -> Unit,
    onTranslate: () -> Unit,
    onToc: () -> Unit,
    onSettings: () -> Unit,
) {
    KakuyomuCompactTopBar(
        title = title,
        // 顶栏自身消费空白区域的点击，避免穿透到正文触发翻页或再次切换显隐。
        modifier = modifier.pointerInput(Unit) { detectTapGestures { } },
        onBack = onBack,
        actions = {
            IconButton(onClick = onSpeak, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (speaking) Icons.Filled.Stop else Icons.Filled.VolumeUp,
                    contentDescription = stringResource(
                        if (speaking) R.string.reader_speak_stop else R.string.reader_speak,
                    ),
                    modifier = Modifier.size(20.dp),
                )
            }
            Box {
                IconButton(onClick = onTranslate, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Translate,
                        contentDescription = stringResource(R.string.reader_translate),
                        modifier = Modifier.size(20.dp),
                    )
                }
                // 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。
                ExpressiveMenuSheet(
                    expanded = translateExpanded,
                    onDismissRequest = onTranslateDismiss,
                    content = translatePanel,
                )
            }
            Box {
                IconButton(onClick = onToc, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = stringResource(R.string.reader_toc),
                        modifier = Modifier.size(20.dp),
                    )
                }
                ExpressiveMenuSheet(
                    expanded = tocExpanded,
                    onDismissRequest = onTocDismiss,
                    content = tocPanel,
                )
            }
            Box {
                IconButton(onClick = onSettings, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.reader_settings),
                        modifier = Modifier.size(20.dp),
                    )
                }
                ExpressiveMenuSheet(
                    expanded = settingsExpanded,
                    onDismissRequest = onSettingsDismiss,
                    content = settingsPanel,
                )
            }
        },
    )
}

@Composable
private fun StepperRow(
    label: String,
    value: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    ExpressiveStepperRow(
        label = label,
        onDecrease = onDecrease,
        onIncrease = onIncrease,
        value = value,
    )
}
