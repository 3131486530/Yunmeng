package com.Yunmeng.love.feature.reader

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.core.tts.ReaderSpeechController
import com.Yunmeng.love.feature.bookshelf.BookshelfViewModel
import com.Yunmeng.love.feature.editor.toColor
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveMenuPanelHeader
import com.Yunmeng.love.ui.ExpressiveMenuPanelScrollColumn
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
                    preferences = application.container.editorPreferences,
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
    // 顶栏为浮层，默认隐藏；点击屏幕中间切换显示。正文按满高排版、不预留顶栏高度，
    // 因此顶栏显隐不会改变可用高度、不会触发重新分页。
    var chromeVisible by rememberSaveable { mutableStateOf(false) }

    val palette = readerPalette()
    // 阅读正文完全调用章节编辑器的阅读模式：正文样式、显示层效果与分页渲染只有一份实现，
    // 阅读页不再维护自己的排版口径与设置项。
    val readerStyles = rememberEditorReaderTextStyles(
        chapterText = currentChapter?.content.orEmpty(),
        style = style,
    )
    val bodyStyle = readerStyles.bodyStyle
    val styledChapter = readerStyles.styledChapter
    val paragraphStarts = readerStyles.paragraphStarts
    val lineRuleColor = readerStyles.lineRuleColor

    var pages by remember(currentChapter?.id) { mutableStateOf<List<ReaderPage>>(emptyList()) }
    var pageIndex by remember(currentChapter?.id) { mutableIntStateOf(0) }
    var anchorOffset by remember(currentChapter?.id) { mutableStateOf(0) }
    var lastChapterId by remember { mutableStateOf<Long?>(null) }
    var pendingLastPage by remember { mutableStateOf(false) }

    val currentIndex = chapters.indexOfFirst { it.id == currentChapter?.id }
    val canGoPrevious = currentIndex > 0
    val canGoNext = currentIndex >= 0 && currentIndex < chapters.lastIndex

    val context = LocalContext.current
    // 当前页直接取整章带样式文本的切片，span 随切片一起带过来，页内不再重复判定。
    val pageSlice: AnnotatedString = remember(pages, pageIndex, styledChapter) {
        val page = pages.getOrNull(pageIndex)
        if (page == null) {
            AnnotatedString("")
        } else {
            styledChapter.subSequence(
                page.startOffset.coerceIn(0, styledChapter.length),
                page.endOffset.coerceIn(0, styledChapter.length),
            )
        }
    }
    val pageText = pageSlice.text

    val speech = remember { ReaderSpeechController(context) }
    DisposableEffect(Unit) { onDispose { speech.release() } }
    val speechState by speech.state.collectAsStateWithLifecycle()
    LaunchedEffect(speechState.error) {
        val message = speechState.error ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    val highlightedPage: AnnotatedString = remember(
        pageSlice,
        pageText,
        speechState.speaking,
        speechState.sentenceIndex,
        speechState.spokenText,
        palette.content,
    ) {
        val range = speechState.sentences.getOrNull(speechState.sentenceIndex)
        if (speechState.speaking && speechState.spokenText == pageText && range != null && range.last < pageText.length) {
            buildAnnotatedString {
                // 先带上整章样式（句首放大、对话高亮），再叠朗读背景色
                append(pageSlice)
                addStyle(SpanStyle(background = palette.content.copy(alpha = 0.14f)), range.first, range.last + 1)
            }
        } else {
            pageSlice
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

    // 分页结果由阅读模式正文组件回传；页码定位、跨章续读与「上一章回退到末页」仍由阅读页负责。
    LaunchedEffect(pages, currentChapter?.id) {
        if (pages.isEmpty() || paragraphStarts.isEmpty()) {
            pageIndex = 0
            return@LaunchedEffect
        }
        val chapterChanged = lastChapterId != currentChapter?.id
        lastChapterId = currentChapter?.id
        val targetOffset = if (chapterChanged) {
            val paragraphIndex = restoreIndex.coerceIn(0, paragraphStarts.lastIndex)
            paragraphStarts[paragraphIndex]
        } else {
            anchorOffset
        }
        val targetIndex = if (chapterChanged && pendingLastPage) {
            pages.lastIndex
        } else {
            pages.indexOfLast { it.startOffset <= targetOffset }.coerceAtLeast(0)
        }
        pageIndex = targetIndex.coerceIn(0, pages.lastIndex)
        pendingLastPage = false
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
                EditorReaderPagedBody(
                    styledChapter = styledChapter,
                    bodyStyle = bodyStyle,
                    style = style,
                    lineRuleColor = lineRuleColor,
                    pageIndex = pageIndex,
                    emptyText = stringResource(R.string.reader_chapter_empty),
                    onPaginated = { paginated -> pages = paginated },
                    onRequestPage = { delta -> goPage(delta) },
                    onTapBody = { chromeVisible = !chromeVisible },
                    horizontalPadding = style.horizontalPaddingDp.dp,
                    verticalPadding = 16.dp,
                    footerHeight = 26.dp,
                    // 正文底部留白是阅读页自己的口径，不再取章节编辑器的 bottomPaddingDp。
                    bottomPadding = 0.dp,
                    pageOverride = highlightedPage,
                    footer = { index, count ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.reader_page_position,
                                    index + 1,
                                    count.coerceAtLeast(1),
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondary,
                            )
                        }
                    },
                    overlay = {
                        if (chromeVisible) {
                            ReaderTopBar(
                                title = headerReaderTitle,
                                speaking = speechState.speaking,
                                tocExpanded = showToc,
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
                                translatePanel = {
                                    ReaderTranslatePanel(
                                        targetTitle = translateTarget,
                                        translating = translating,
                                        queuedSeconds = translateQueuedSeconds,
                                        error = translateError,
                                        translatedText = translatedText,
                                        bodyStyle = bodyStyle,
                                        // 译文沿用编辑器字色，与正文保持一致。
                                        contentColor = bodyStyle.color,
                                        onClose = { translateOpen = false },
                                    )
                                },
                                onTocDismiss = { showToc = false },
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
                            )
                        }
                    },
                )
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

/**
 * 阅读页浮层顶栏：覆盖在正文上方的固定留白区域，不参与正文布局计量，
 * 因此显示或隐藏都不会改变正文可用高度、不会触发重新分页。
 */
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
private fun ReaderTopBar(
    title: String,
    speaking: Boolean,
    tocExpanded: Boolean,
    translateExpanded: Boolean,
    tocPanel: @Composable ColumnScope.() -> Unit,
    translatePanel: @Composable ColumnScope.() -> Unit,
    onTocDismiss: () -> Unit,
    onTranslateDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onSpeak: () -> Unit,
    onTranslate: () -> Unit,
    onToc: () -> Unit,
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
        },
    )
}
