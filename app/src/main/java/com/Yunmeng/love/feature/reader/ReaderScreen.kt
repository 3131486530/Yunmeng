package com.Yunmeng.love.feature.reader

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.feature.kakuyomu.COMPACT_TOP_BAR_ROW_HEIGHT
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.core.reader.ReaderDisplayText
import com.Yunmeng.love.core.reader.ReaderMeasureSpec
import com.Yunmeng.love.core.reader.ReaderPage
import com.Yunmeng.love.core.reader.ReaderPaginator
import com.Yunmeng.love.core.reader.ReaderPositionStore
import com.Yunmeng.love.core.reader.ReadingEntry
import com.Yunmeng.love.core.reader.ReadingSession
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import com.Yunmeng.love.feature.editor.EditorIconButton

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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (novels.isEmpty()) {
                    ReaderEmpty(modifier = Modifier.padding(padding))
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        cacheWindow = LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp),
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
    // 阅读页的 ViewModel 必须按「本次进入的是哪一章」区分：ViewModelStore 挂在宿主 Activity 上，
    // 不换 key 就会把上一次进入的那一章连同它的位置一起复用，
    // 表现为不管从目录还是编辑器点第几章进入，都回到上次看的那一章那一页。
    // 键的口径与轻小说单话页（key = "$workId/$episodeId"）保持一致。
    val viewModel: ReadingViewModel = viewModel(
        key = "reader-$novelId-${startChapterId ?: -1L}",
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
    // 兜底：即使拿到的是复用的实例，也要保证「从哪一章进来就读哪一章」，
    // 不在这一章上沿用别处留下的段落位置。
    LaunchedEffect(novelId, startChapterId) {
        val target = startChapterId?.takeIf { it > 0L } ?: return@LaunchedEffect
        if (viewModel.currentChapterId.value != target) {
            viewModel.openChapterAt(target, 0)
        }
    }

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
    val loadedChapterText by viewModel.currentChapterText.collectAsStateWithLifecycle()
    // 只有「正文已经属于当前章节」时才替换显示内容，换章途中保持上一章画面，避免空白闪一下
    var shownChapterText by remember { mutableStateOf("") }
    var shownChapterId by remember { mutableStateOf<Long?>(null) }
    // 整章显示层参数与正文样式同源：界面与后台预排用同一份推导，不各推一遍。
    val styledAccentColor = MaterialTheme.colorScheme.primary
    val styledParams = remember(style, styledAccentColor) {
        editorReaderStyledParamsOf(
            style = style,
            dialogueColor = editorReaderDialogueStyleColorOf(style, styledAccentColor),
        )
    }
    // 后台已经扫好的这一章显示层。超长章第一次上屏时，整章扫描不再压在主线程那一帧上。
    var preparedChapter by remember { mutableStateOf<ReaderPreparedChapter?>(null) }
    // 上一次真正把显示层建出来的是哪一章（普通数组保存，写它不触发重组）。
    val styledChapterIdRef = remember { longArrayOf(Long.MIN_VALUE) }
    val preparedForShown = preparedChapter?.takeIf { it.source === shownChapterText }
    // 只有「换到一章没建过显示层的超长章」才把整章扫描挪到后台：
    // 短章、缓存里已有的章、以及同一章改字号/边距导致的重建，仍旧当场建，
    // 出字时机与以前完全一致，也不会平白多一帧空白。
    val styledDeferred = preparedForShown == null &&
        shownChapterText.length > READER_DEFERRED_PAGINATION_CHARS &&
        shownChapterId != null &&
        styledChapterIdRef[0] != shownChapterId &&
        ReaderDisplayText.cachedStyledChapter(
            source = shownChapterText,
            indentChars = styledParams.indentChars,
            sentenceLeadStyle = styledParams.sentenceLeadStyle,
            dialogueColor = styledParams.dialogueColor,
            autoBlankLine = styledParams.autoBlankLine,
        ) == null
    val readerStyles = rememberEditorReaderTextStyles(
        chapterText = if (styledDeferred) "" else shownChapterText,
        style = style,
        prepared = preparedForShown,
    )
    // 记下这一章已经有了显示层：之后同一章改样式不会再走后台，避免重排时先空一帧。
    SideEffect {
        val chapterId = shownChapterId
        if (!styledDeferred && chapterId != null && shownChapterText.isNotEmpty()) {
            styledChapterIdRef[0] = chapterId
        }
    }
    val bodyStyle = readerStyles.bodyStyle
    val styledChapter = readerStyles.styledChapter
    // 屏幕上车这一份正文（也就是马上要被排版的这份正文）属于哪一章。
    // 分页结果的归属只能按它来标，绝不能按 currentChapter 标：换章时 currentChapter 立刻
    // 变成新章，可排版用的还是上一章正文，标成新章就会把上一章的页数当成新章的合法范围。
    val paginationChapterId = shownChapterId
    val paragraphStarts = readerStyles.paragraphStarts
    val lineRuleColor = readerStyles.lineRuleColor
    // 正文可用尺寸快照，由阅读模式正文组件回传：拿到后就能在后台把下一章提前排好版。
    var measureSpec by remember { mutableStateOf<ReaderMeasureSpec?>(null) }

    // 翻页规则与阅读位置统一交给共用会话：分页带章节标识、换章冻结页码、回翻停末页；
    // 页码落在 ReaderPositionStore，与轻小说阅读共用同一套位置存储。
    val context = LocalContext.current
    val session = remember(novelId, startChapterId) {
        ReadingSession(
            workId = novelId.toString(),
            contentId = "",
            restoredPage = null,
        )
    }
    val pages = session.pages
    // 当前页起始偏移只给定位逻辑看，不参与界面绘制：用普通数组存，翻页时不再多一次重组。
    val anchorOffset = remember(currentChapter?.id) { intArrayOf(0) }
    var lastChapterId by remember { mutableStateOf<Long?>(null) }

    // 本次换章落在哪一页：单章阅读（进入阅读模式、编辑器点读、目录选章）按这一章记住的页码；
    // 连续阅读跨章时，从末页翻到下一章从第一页开始，从第一页翻回上一章停在末页。
    var entryIntent by remember { mutableStateOf(ReadingEntry.Restore) }

    // 换章时把会话跟到这一章，并同步读出这一章上次读到的页码：位置以页为准，先读盘再定位。
    // 续读意图只对这一次换章生效，用掉就清掉，避免影响之后的目录选章等入口。
    LaunchedEffect(currentChapter?.id) {
        val chapterId = currentChapter?.id ?: return@LaunchedEffect
        val intent = entryIntent
        entryIntent = ReadingEntry.Restore
        session.followContent(
            contentId = chapterId.toString(),
            restoredPage = ReaderPositionStore.read(context, novelId, chapterId),
            intent = intent,
        )
    }

    // 换章时等正文就绪再整体替换，并把页码一次放到位：
    // 这一章记着页码就落回那一页，没记过（或旧数据）才从首页开始，避免出现「先闪第一页再跳」。
    LaunchedEffect(loadedChapterText, currentChapter?.id) {
        val (textChapterId, text) = loadedChapterText
        if (textChapterId == null || textChapterId != currentChapter?.id) return@LaunchedEffect
        val isNewChapter = textChapterId != shownChapterId
        shownChapterId = textChapterId
        shownChapterText = text
        if (isNewChapter && session.isReady(textChapterId)) {
            // 分页已跟上才定位，否则交给下面的收敛逻辑，避免用旧分页算页码。
            // 落点顺序与分页结算一致：续读意图 > 这一章记着的页码 > 第一页。
            val target = when (session.entryIntent) {
                ReadingEntry.FirstPage -> 0
                ReadingEntry.LastPage -> session.pages.lastIndex.coerceAtLeast(0)
                ReadingEntry.Restore -> session.restoredPage ?: 0
            }
            session.settle(target)
        }
    }

    // 超长章整章显示层在后台建：一次全文扫描动辄几十毫秒，压在主线程上就是进页那一帧被占住。
    // 扫完顺手按当前几何把这一章也排好版，正文一上屏就能直接切页，中间不再等第二次。
    LaunchedEffect(styledDeferred, shownChapterText, styledParams, bodyStyle, measureSpec) {
        if (!styledDeferred) return@LaunchedEffect
        val text = shownChapterText
        val prepared = withContext(Dispatchers.Default) {
            val built = ReaderDisplayText.buildStyledChapterCached(
                source = text,
                indentChars = styledParams.indentChars,
                sentenceLeadStyle = styledParams.sentenceLeadStyle,
                dialogueColor = styledParams.dialogueColor,
                autoBlankLine = styledParams.autoBlankLine,
            )
            val spec = measureSpec
            if (spec != null) {
                ReaderPaginator.paginateAsync(
                    text = built.styled,
                    context = context,
                    style = bodyStyle,
                    widthPx = spec.widthPx,
                    heightPx = spec.heightPx,
                    layoutDirection = spec.layoutDirection,
                    contentHash = built.styled.hashCode(),
                    density = spec.density,
                )
            }
            ReaderPreparedChapter(text, built)
        }
        preparedChapter = prepared
    }

    // 预排相邻章：正文早就预取进内存了，这里再按当前几何在后台把显示层与分页一起排好。
    // 顺着往下翻到下一章、或者退回去翻上一章，带样式正文与分页都已经就绪，进页只剩切页。
    LaunchedEffect(measureSpec, shownChapterId, styledParams, bodyStyle, chapters) {
        val spec = measureSpec ?: return@LaunchedEffect
        // 以「屏幕上正在显示的那一章」为基准找相邻章：换章途中不会算错位。
        val index = chapters.indexOfFirst { it.id == shownChapterId }
        if (index < 0) return@LaunchedEffect
        val nextChapterId = chapters.getOrNull(index + 1)?.id
        val previousChapterId = chapters.getOrNull(index - 1)?.id
        if (nextChapterId == null && previousChapterId == null) return@LaunchedEffect
        // 先把上一章正文取进内存，再取下一章：预取表按访问顺序淘汰，
        // 下一章放在最后取，翻到它的时候才不会被刚取的上一章挤掉。
        val previousText = previousChapterId?.let { viewModel.chapterTextFor(it) }.orEmpty()
        val nextText = nextChapterId?.let { viewModel.chapterTextFor(it) }.orEmpty()
        val preparedNext = withContext(Dispatchers.Default) {
            var preparedNext: ReaderPreparedChapter? = null
            if (nextText.isNotEmpty()) {
                val nextStyled = ReaderDisplayText.buildStyledChapterCached(
                    source = nextText,
                    indentChars = styledParams.indentChars,
                    sentenceLeadStyle = styledParams.sentenceLeadStyle,
                    dialogueColor = styledParams.dialogueColor,
                    autoBlankLine = styledParams.autoBlankLine,
                )
                // 排完自动进行表缓存与分页缓存，下一章真正上屏时两者都命中。
                ReaderPaginator.paginateAsync(
                    text = nextStyled.styled,
                    context = context,
                    style = bodyStyle,
                    widthPx = spec.widthPx,
                    heightPx = spec.heightPx,
                    layoutDirection = spec.layoutDirection,
                    contentHash = nextStyled.styled.hashCode(),
                    density = spec.density,
                )
                preparedNext = ReaderPreparedChapter(nextText, nextStyled)
            }
            // 上一章只往缓存里放：往回翻时不至于再从零扫一遍整章、量一遍行。
            if (previousText.isNotEmpty()) {
                val previousStyled = ReaderDisplayText.buildStyledChapterCached(
                    source = previousText,
                    indentChars = styledParams.indentChars,
                    sentenceLeadStyle = styledParams.sentenceLeadStyle,
                    dialogueColor = styledParams.dialogueColor,
                    autoBlankLine = styledParams.autoBlankLine,
                )
                ReaderPaginator.paginateAsync(
                    text = previousStyled.styled,
                    context = context,
                    style = bodyStyle,
                    widthPx = spec.widthPx,
                    heightPx = spec.heightPx,
                    layoutDirection = spec.layoutDirection,
                    contentHash = previousStyled.styled.hashCode(),
                    density = spec.density,
                )
            }
            preparedNext
        }
        // 认得上（同一份正文实例）才会被采用，认不上就当没预排过，行为与以前一致。
        if (preparedNext != null) {
            preparedChapter = preparedNext
        }
    }

    val currentIndex = remember(chapters, currentChapter?.id) {
        chapters.indexOfFirst { it.id == currentChapter?.id }
    }
    val canGoPrevious = currentIndex > 0
    val canGoNext = currentIndex >= 0 && currentIndex < chapters.lastIndex

    val speech = remember { ReaderSpeechController(context) }
    DisposableEffect(Unit) { onDispose { speech.release() } }
    // 这里只拿 State 本身，不把「读到第几句」这类字段读进本层组合：
    // 读了就会在每推进一句时把整个阅读页（Scaffold、顶栏、浮层、页脚）重组一遍。
    val speechState = speech.state.collectAsStateWithLifecycle()
    val speechSpeaking = remember(speechState) { derivedStateOf { speechState.value.speaking } }
    LaunchedEffect(speech) {
        snapshotFlow { speechState.value.error }.collectLatest { message ->
            if (message != null) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    // 朗读高亮只在页内按这一页的真实排版结果画背景，正文不再为了高亮复制一份带样式的副本：
    // 以前每推进一句正文实例都变，Text 就要把整页重新排一次版。
    val highlightColor = palette.content.copy(alpha = 0.14f)

    fun currentHighlight(pageText: String): ReaderPageHighlight? {
        val state = speechState.value
        if (!state.speaking || state.spokenText != pageText) return null
        val range = state.sentences.getOrNull(state.sentenceIndex) ?: return null
        if (range.first < 0 || range.last >= pageText.length) return null
        return ReaderPageHighlight(range, highlightColor)
    }

    // 当前页文本只在真正要朗读时才取，不在组合期算：算在组合期等于又在读页码和分页。
    fun currentPageText(): String {
        val page = session.pages.getOrNull(session.pageIndex) ?: return ""
        val chapterText = readerStyles.styledChapter
        return chapterText.subSequence(
            page.startOffset.coerceIn(0, chapterText.length),
            page.endOffset.coerceIn(0, chapterText.length),
        ).text
    }

    fun saveCurrentPage() {
        val chapterId = currentChapter?.id ?: return
        // 分页还没跟上这一章时（换章途中屏幕上仍是上一章），这一页码不属于当前章，不能落盘
        if (!session.isReady(chapterId)) return
        val pageIndex = session.pageIndex
        val page = pages.getOrNull(pageIndex) ?: return
        // 页码就是这一章的阅读位置，落在与轻小说共用的位置存储里；段落索引仍写进 Room。
        ReaderPositionStore.save(context, novelId, chapterId, pageIndex)
        viewModel.saveProgressNow(page.paragraphIndex)
    }

    fun goPage(delta: Int) {
        if (session.turn(delta) != null) return
        if (delta > 0) {
            if (!canGoNext) return
            // 连续阅读从末页翻到下一章：下一章从第一页开始，不接着这一章记着的页码
            entryIntent = ReadingEntry.FirstPage
            viewModel.nextChapter()
        } else {
            if (!canGoPrevious) return
            // 连续阅读从第一页翻回上一章：上一章停在末页，同样不看它自己记着的页码
            entryIntent = ReadingEntry.LastPage
            viewModel.previousChapter()
        }
    }

    fun leaveReader() {
        saveCurrentPage()
        onBack()
    }

    BackHandler { leaveReader() }

    // 翻页的收尾动作单独一组：页码只在这里订阅，翻页重组的就只是这个小组合，
    // 不必把整个阅读页（Scaffold、顶栏、浮层、页脚）重跑一遍。
    ReaderPageTurnEffects(
        session = session,
        novelId = novelId,
        chapterId = currentChapter?.id,
        anchorOffset = anchorOffset,
        onPageTurn = { if (speechSpeaking.value) speech.stop() },
        onProgressDebounced = { paragraphIndex -> viewModel.saveProgress(paragraphIndex) },
    )

    // 分页结果由阅读模式正文组件回传；页码定位、跨章续读与「上一章回退到末页」仍由阅读页负责。
    LaunchedEffect(pages, currentChapter?.id, session.pagesKey) {
        // 换章途中旧章的分页结果不能用来算页码：那会把「回翻到末页」的意图提前消费掉，
        // 表现为从第二章左翻，落到第一章的开头。
        val chapterId = currentChapter?.id ?: return@LaunchedEffect
        if (!session.isReady(chapterId)) return@LaunchedEffect
        if (pages.isEmpty() || paragraphStarts.isEmpty()) {
            session.jumpTo(0)
            return@LaunchedEffect
        }
        val chapterChanged = lastChapterId != chapterId
        lastChapterId = chapterId
        // 换章落点顺序：续读意图（跨章从末页翻过来的从第一页开始、翻回去的停末页）>
        // 这一章上次读到的页码 > 老进度的段落索引换算，保证旧数据照样能定位上去。
        val entry = session.entryIntent
        val restored = if (chapterChanged && entry == ReadingEntry.Restore) session.restoredPage else null
        val targetIndex = when {
            chapterChanged && entry == ReadingEntry.FirstPage -> 0
            chapterChanged && entry == ReadingEntry.LastPage -> pages.lastIndex
            restored != null -> restored.coerceIn(0, pages.lastIndex)
            else -> {
                val targetOffset = if (chapterChanged) {
                    val paragraphIndex = restoreIndex.coerceIn(0, paragraphStarts.lastIndex)
                    paragraphStarts[paragraphIndex]
                } else {
                    anchorOffset[0]
                }
                pages.indexOfLast { it.startOffset <= targetOffset }.coerceAtLeast(0)
            }
        }
        session.settle(targetIndex)
    }

    // 首屏快分页只在「落点确定是这一章第 0 页」时打开：续读页码、跨章回翻末页、老进度的
    // 段落定位都依赖完整页数，仍旧等整章排完再上屏；这一章已经分过页（改字号、边距导致的重排）
    // 也走完整排版，不会先闪第 1 页再跳回原来那一页。
    val restoreStartsAtFirst = session.restoredPage == null && restoreIndex <= 0
    val allowHeadPages = !session.isReady(paginationChapterId) &&
        (session.entryIntent == ReadingEntry.FirstPage ||
            (session.entryIntent == ReadingEntry.Restore && restoreStartsAtFirst))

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
                    // 页码由正文组件自己读：翻页时重组的是正文，阅读页主体不跟着重跑。
                    pageIndexProvider = { session.pageIndex },
                    emptyText = stringResource(R.string.reader_chapter_empty),
                    onPaginated = { paginated -> session.onPaginated(paginationChapterId, paginated) },
                    paginationContentKey = paginationChapterId,
                    onMeasureSpec = { spec -> measureSpec = spec },
                    // 首屏先出前几页：整章随后在后台补，进页那一帧不再等整章测量。
                    allowHeadPages = allowHeadPages,
                    onRequestPage = { delta -> goPage(delta) },
                    onTapBody = { chromeVisible = !chromeVisible },
                    horizontalPadding = style.horizontalPaddingDp.dp,
                    verticalPadding = 16.dp,
                    footerHeight = 26.dp,
                    // 正文底部留白是阅读页自己的口径，不再取章节编辑器的 bottomPaddingDp。
                    bottomPadding = 0.dp,
                    pageHighlight = { pageText -> currentHighlight(pageText) },
                    // 超长章还没建好显示层：先留空，别把正常长章显示成「本章还没有内容」。
                    deferStyled = styledDeferred,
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
                        // 浮层显隐、目录展开、朗读状态都只在这一层订阅：
                        // 叫出工具栏或推进一句朗读，不会让正文分页组件跟着重组。
                        ReaderOverlayChrome(
                            visible = { chromeVisible },
                            title = headerReaderTitle,
                            speaking = { speechSpeaking.value },
                            tocExpanded = { showToc },
                            chapters = chapters,
                            currentChapterId = currentChapter?.id,
                            onTocClose = { showToc = false },
                            onTocPick = { chapterId ->
                                showToc = false
                                // 目录选章是单章阅读，按这一章记住的页码进入
                                entryIntent = ReadingEntry.Restore
                                viewModel.openChapter(chapterId)
                            },
                            onBack = { leaveReader() },
                            onSpeak = {
                                if (speechSpeaking.value) {
                                    speech.stop()
                                } else {
                                    speech.speak(currentPageText())
                                }
                            },
                            onToc = { showToc = true },
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    },
                )
            }
        }
    }

}

/**
 * 翻页之后的收尾动作：停朗读、记当前页起点、把阅读位置落盘。
 *
 * 页码只在这个小组合里订阅。以前这三件事直接写在阅读页里，页码一变整个阅读页
 * （Scaffold、正文分页组件、顶栏、页脚）都要重组一遍；现在翻页重组的只有这里。
 */
@Composable
private fun ReaderPageTurnEffects(
    session: ReadingSession,
    novelId: Long,
    chapterId: Long?,
    anchorOffset: IntArray,
    onPageTurn: () -> Unit,
    onProgressDebounced: (Int) -> Unit,
) {
    val context = LocalContext.current
    val pageIndex = session.pageIndex
    val pages = session.pages
    LaunchedEffect(pageIndex, chapterId) { onPageTurn() }
    LaunchedEffect(pageIndex, pages) {
        val page = pages.getOrNull(pageIndex) ?: return@LaunchedEffect
        anchorOffset[0] = page.startOffset
    }
    LaunchedEffect(pageIndex, pages, chapterId, session.pagesKey) {
        val currentChapterId = chapterId ?: return@LaunchedEffect
        // 换章途中分页结果还属于上一章，这一页码不能写进当前章的位置：
        // 否则「第一章 27 页翻到第二章 13 页」会把第二章的页码记成第一章读到第 13 页。
        if (!session.isReady(currentChapterId)) return@LaunchedEffect
        val page = pages.getOrNull(pageIndex) ?: return@LaunchedEffect
        // 页码先落位置存储（内存即刻生效，进程被杀也不丢），段落索引随后防抖写进 Room，
        // 供作品页「继续阅读」与同步使用。
        ReaderPositionStore.save(context, novelId, currentChapterId, pageIndex)
        delay(READER_PROGRESS_DEBOUNCE_MILLIS)
        onProgressDebounced(page.paragraphIndex)
    }
}

/**
 * 阅读页浮层（顶栏 + 目录面板）。
 *
 * 显隐、目录展开与朗读状态都用「读的时候才取值」的入口传入：这些状态只在这里被读到，
 * 叫出工具栏、开合目录、开始/停止朗读都只让这一层重组，正文分页组件不受影响。
 */
@Composable
private fun ReaderOverlayChrome(
    visible: () -> Boolean,
    title: String,
    speaking: () -> Boolean,
    tocExpanded: () -> Boolean,
    chapters: List<ChapterEntity>,
    currentChapterId: Long?,
    onTocClose: () -> Unit,
    onTocPick: (Long) -> Unit,
    onBack: () -> Unit,
    onSpeak: () -> Unit,
    onToc: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible()) return
    ReaderTopBar(
        title = title,
        speaking = speaking(),
        tocExpanded = tocExpanded(),
        tocPanel = {
            ReaderTocPanel(
                chapters = chapters,
                currentChapterId = currentChapterId,
                onClose = onTocClose,
                onPick = onTocPick,
            )
        },
        onTocDismiss = onTocClose,
        modifier = modifier,
        onBack = onBack,
        onSpeak = onSpeak,
        onToc = onToc,
    )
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
/* 菜单类入口统一从屏幕底部展开（ExpressiveMenuSheet），不再锚定触发控件，也不再叠加浮层卡片。 */
@Composable
private fun ReaderTopBar(
    title: String,
    speaking: Boolean,
    tocExpanded: Boolean,
    tocPanel: @Composable ColumnScope.() -> Unit,
    onTocDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onSpeak: () -> Unit,
    onToc: () -> Unit,
) {
    KakuyomuCompactTopBar(
        title = title,
        // 阅读模式顶栏不显示翻译额度牌：读书时这一行只留返回、朗读与目录
        showQuotaChip = false,
        // 顶栏吃掉落在自己身上的触摸，避免点击穿透到正文被当成翻页。
        modifier = modifier.consumeReaderOverlayTouches(),
        onBack = onBack,
        actions = {
                        EditorIconButton(
                icon = if (speaking) Icons.Filled.Stop else Icons.Filled.VolumeUp,
                label = stringResource(
                        if (speaking) R.string.reader_speak_stop else R.string.reader_speak,
                    ),
                onClick = onSpeak,
                buttonSize = COMPACT_TOP_BAR_ROW_HEIGHT,
            )
            Box {
                                EditorIconButton(
                    icon = Icons.Filled.Menu,
                    label = stringResource(R.string.reader_toc),
                    onClick = onToc,
                    buttonSize = COMPACT_TOP_BAR_ROW_HEIGHT,
                )
                ExpressiveMenuSheet(
                    expanded = tocExpanded,
                    onDismissRequest = onTocDismiss,
                    content = tocPanel,
                )
            }
        },
    )
}
