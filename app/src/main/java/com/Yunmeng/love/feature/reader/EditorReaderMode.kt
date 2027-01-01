package com.Yunmeng.love.feature.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.editor.EditorLineRuleStyle
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.core.reader.ReaderDisplayText
import com.Yunmeng.love.core.reader.ReaderMeasureSpec
import com.Yunmeng.love.core.reader.ReaderPage
import com.Yunmeng.love.core.reader.ReaderPageCache
import com.Yunmeng.love.core.reader.ReaderPaginator
import com.Yunmeng.love.feature.editor.PagedLineRules
import com.Yunmeng.love.feature.editor.rememberEditorBodyTextStyle
import com.Yunmeng.love.feature.editor.toColor
import com.Yunmeng.love.feature.editor.toTextAlign
import com.Yunmeng.love.ui.theme.LocalBaseColorScheme

/**
 * 章节编辑器的阅读模式：正文排版、显示层样式与分页渲染只有这一份实现。
 *
 * 阅读模式（阅读页）与轻小说阅读都调用本文件的 [rememberEditorReaderTextStyles] 与
 * [EditorReaderPagedBody]，避免出现两套正文样式或两套翻页交互。
 */
@Immutable
class EditorReaderTextStyles(
    /** 正文字体、字号、行高、字距、对齐与字色，全部取章节编辑器偏好。 */
    val bodyStyle: TextStyle,
    /** 整章带样式文本：段首缩进 + 句首放大 + 对话高亮。 */
    val styledChapter: AnnotatedString,
    /** 每段起始字符偏移，用于按段落定位。 */
    val paragraphStarts: IntArray,
    /** 行间线条颜色。 */
    val lineRuleColor: Color,
    /**
     * 下面四项是构建整章显示层用的原始参数。
     *
     * 留着它们是为了让调用方能按同一套规则在后台把「下一章」提前排好版：
     * 换章时正文与分页都已经在缓存里，进页只剩切页，不用再等一次全文扫描与整章测量。
     */
    val indentChars: Int,
    val autoBlankLine: Boolean,
    val sentenceLeadStyle: SpanStyle?,
    val dialogueColor: Color,
)

/**
 * 构建整章显示层所需的原始参数。
 *
 * 单独抽出来是为了让阅读页在后台用同一套参数把「下一章」或者「还没扫过的超长章」提前建好：
 * 缩进、自动空一行、句首放大、对话高亮这些推导只留一份实现，界面侧不再各推一遍。
 */
@Immutable
class EditorReaderStyledParams(
    val indentChars: Int,
    val autoBlankLine: Boolean,
    val sentenceLeadStyle: SpanStyle?,
    val dialogueColor: Color,
)

/** 对话高亮色：关闭时为 [Color.Unspecified]，等同于「不套对话样式」。 */
fun editorReaderDialogueStyleColorOf(style: EditorStyle, accentColor: Color): Color =
    if (style.dialogueHighlightEnabled) {
        style.dialogueHighlightColor.toColor(accentColor, style.dialogueCustomColorArgb)
    } else {
        Color.Unspecified
    }

/**
 * 按编辑器偏好推导整章显示层参数。纯函数，界面线程与后台线程都按这一份口径取参数。
 *
 * [dialogueColor] 传 [editorReaderDialogueStyleColorOf] 的结果：关闭对话高亮时为
 * [Color.Unspecified]，扫描时就不会去收集对话区间。
 */
fun editorReaderStyledParamsOf(style: EditorStyle, dialogueColor: Color): EditorReaderStyledParams {
    // 句首强调只有放大一种形态，关闭或放大比例为 0 时不着样式。
    val sentenceLeadStyle = if (
        !style.sentenceLeadEnabled || style.sentenceLeadScale <= EditorStyle.MIN_SENTENCE_LEAD_SCALE
    ) {
        null
    } else {
        SpanStyle(
            fontSize = (style.fontSizeSp * style.sentenceLeadScale).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = style.letterSpacingEm.em,
        )
    }
    return EditorReaderStyledParams(
        indentChars = EditorStyle.PARAGRAPH_INDENT_CHARS,
        autoBlankLine = style.autoBlankLineEnabled,
        sentenceLeadStyle = sentenceLeadStyle,
        dialogueColor = dialogueColor,
    )
}

/**
 * 后台已经建好的整章显示层。
 *
 * [source] 与界面当前这一章的正文是同一个字符串实例，用来确认这份结果属于要上屏的那一章：
 * 认不上就退回当场构建，宁可贵一点也不会把上一章的排版贴到新章上。
 */
@Immutable
class ReaderPreparedChapter(
    val source: String,
    val styled: ReaderDisplayText.StyledChapter,
)

/**
 * 按章节编辑器偏好构建阅读模式正文样式。
 *
 * [chapterText] 是数据库/网络给的原始纯文本；段首缩进与句首放大只存在于展示文本里，
 * 段落索引仍与原始正文一致。
 */
@Composable
fun rememberEditorReaderTextStyles(
    chapterText: String,
    style: EditorStyle,
    /**
     * 后台已经建好的这一章显示层。认得上就直接用，主线程这一次只做装配；
     * 认不上（不是同一份正文）就当场构建，行为与以前一致。
     */
    prepared: ReaderPreparedChapter? = null,
): EditorReaderTextStyles {
    val application = LocalContext.current.applicationContext
    // 界面字体颜色不应串进正文，「跟随主题」取未染色的原始配色。
    val baseColorScheme = LocalBaseColorScheme.current ?: MaterialTheme.colorScheme
    val bodyFontFamily = remember(application, style.fontId) {
        EditorFontCatalog.familyOf(application, style.fontId)
    }
    val bodyColor = style.textColor.toColor(baseColorScheme.onBackground, style.textColorCustomArgb)
    // 正文行框与写作台共用同一份构造：行高倍数、字体留白、行高居中方式都同源。
    val bodyStyle = rememberEditorBodyTextStyle(
        style = style,
        fontFamily = bodyFontFamily,
        color = bodyColor,
    )
    val accentColor = MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    // 缩进、自动空一行、句首放大、对话高亮四项参数与阅读页后台预排共用同一份推导，
    // 界面侧与后台侧不会出现两套口径。
    val styledParams = remember(
        style.sentenceLeadEnabled,
        style.sentenceLeadScale,
        style.fontSizeSp,
        style.letterSpacingEm,
        style.autoBlankLineEnabled,
        style.dialogueHighlightEnabled,
        style.dialogueHighlightColor,
        style.dialogueCustomColorArgb,
        accentColor,
    ) {
        editorReaderStyledParamsOf(style, editorReaderDialogueStyleColorOf(style, accentColor))
    }
    val lineRuleColor = remember(style.lineRuleColor, bodyColor, accentColor, mutedColor) {
        style.lineRuleColor.toColor(
            bodyColor = bodyColor,
            accentColor = accentColor,
            mutedColor = mutedColor,
        )
    }
    val indentChars = styledParams.indentChars
    // 自动空一行：与编辑器共用同一份排版计划，段落之间补一行空行，正文里不写空行字符。
    val autoBlankLine = styledParams.autoBlankLine
    val sentenceLeadStyle = styledParams.sentenceLeadStyle
    val dialogueStyleColor = styledParams.dialogueColor
    // 整章只扫一遍：展示文本、带样式文本与段落起点由同一次全文扫描产出。
    // 以前展示文本扫一遍、样式中再扫一遍、段落起点又数一遍，长章进页白走两遍全文。
    // 句首放大改变字宽，分页必须按带样式的文本排版，所以样式也在这一次里套好。
    val styled = remember(chapterText, styledParams, prepared) {
        // 后台已经扫好的这一章直接用，主线程这一次不再扫全文。
        prepared?.takeIf { it.source === chapterText }?.styled
            ?: ReaderDisplayText.buildStyledChapterCached(
                source = chapterText,
                indentChars = styledParams.indentChars,
                sentenceLeadStyle = styledParams.sentenceLeadStyle,
                dialogueColor = styledParams.dialogueColor,
                autoBlankLine = styledParams.autoBlankLine,
            )
    }
    val styledChapter = styled.styled
    // 段落起点按展示文本计算：缩进不增删换行符，段落索引与原始正文一致。
    val paragraphStarts = styled.paragraphStarts
    return remember(styledChapter, bodyStyle, paragraphStarts, lineRuleColor) {
        EditorReaderTextStyles(
            bodyStyle = bodyStyle,
            styledChapter = styledChapter,
            paragraphStarts = paragraphStarts,
            lineRuleColor = lineRuleColor,
            indentChars = indentChars,
            autoBlankLine = autoBlankLine,
            sentenceLeadStyle = sentenceLeadStyle,
            dialogueColor = dialogueStyleColor,
        )
    }
}

/**
 * 阅读模式正文：按可用尺寸把整章带样式文本分页，点击左/右三分之一翻页、点击中间回调
 * [onTapBody]，并绘制与编辑器同源的行间线条。
 *
 * 只保留点击翻页：横向滑动会和系统返回手势抢事件，翻页不再用手势。
 * 页码、进度、跨章与朗读高亮都由调用方持有，本组件只负责测量、渲染与手势。
 */
@Composable
fun EditorReaderPagedBody(
    styledChapter: AnnotatedString,
    bodyStyle: TextStyle,
    style: EditorStyle,
    lineRuleColor: Color,
    /**
     * 当前页码。想避免翻页时连带重组整个页面时改用 [pageIndexProvider]，
     * 由本组件自己订阅页码，重组的范围就只落在正文里。
     */
    pageIndex: Int = 0,
    emptyText: String,
    onPaginated: (List<ReaderPage>) -> Unit,
    onRequestPage: (Int) -> Unit,
    onTapBody: () -> Unit,
    /**
     * 这份分页属于哪一段内容（章节 id / 话 id）。只用来决定「分页变化时是否重新回调」：
     * 两章正文恰好完全相同时分页列表是同一个缓存实例，只按分页列表作键会漏掉换章，
     * 上层就永远不知道新的一章已经分好页。
     */
    paginationContentKey: Any? = null,
    /**
     * 正文可用尺寸回传：调用方拿到一次几何快照后，就能在后台按同样尺寸把下一章预先排好版，
     * 跨章翻页时不必再等一次整章测量。
     */
    onMeasureSpec: ((ReaderMeasureSpec) -> Unit)? = null,
    /**
     * 页码读取入口。给了它就以它为准，[pageIndex] 只作兜底：
     * 页码在这个 lambda 里读，订阅它的是本组件，翻页时上层页面不会被一起重组。
     */
    pageIndexProvider: (() -> Int)? = null,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = style.horizontalPaddingDp.dp,
    verticalPadding: Dp = 16.dp,
    footerHeight: Dp = 26.dp,
    bottomPadding: Dp = 0.dp,
    /**
     * 朗读高亮：给一个「按当前页正文算出高亮区间」的入口，页面按自己的真实排版结果把背景画在
     * 正文下面。
     *
     * 以前是把整页正文复制一份、再往副本上叠一层背景 span 交给 Text：每推进一句，正文实例就变一次，
     * Text 就要把整页重新排版一遍，读长章时逐句都在排一次版。改成画在下面之后，正文实例始终不变，
     * 排一次版用到底，高亮推进只是重画几个矩形。状态也只在这个入口被调用时读，
     * 订阅范围落在页内，不会因为朗读推进把整页重组一遍。
     */
    pageHighlight: ((pageText: String) -> ReaderPageHighlight?)? = null,
    /**
     * 整章显示层还在后台构建（只有超长章第一次上屏才会出现）。
     *
     * 这一帧不排版、也不显示「本章还没有内容」：正常的长章不能被误读成空章，
     * 正文区留空等后台结果上屏，页脚照旧出。
     */
    deferStyled: Boolean = false,
    /**
     * 首屏快分页：这一章还没排过版时，先在前台只排前面几页让正文立刻出字，整章随后在后台补上。
     *
     * 只在「落点确定是第 0 页」时打开：续读页码、跨章回翻末页、老进度的段落定位都依赖完整页数，
     * 仍然等整章排完再上屏，不会先闪第一页再跳到记住的那一页。
     */
    allowHeadPages: Boolean = false,
    footer: @Composable (pageIndex: Int, pageCount: Int) -> Unit,
    overlay: (@Composable BoxScope.() -> Unit)? = null,
) {
    // 页码优先从 provider 读：这样「翻页」只让本组件重组，宿主页面不必跟着重跑一遍。
    val currentPageIndex = pageIndexProvider?.invoke() ?: pageIndex
    if (deferStyled) {
        Box(modifier = modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            ) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f))
                footer(currentPageIndex, 0)
            }
            overlay?.invoke(this)
        }
        return
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val layoutDirection = LocalLayoutDirection.current
        val textWidthPx = with(density) {
            (maxWidth - horizontalPadding * 2).roundToPx().coerceAtLeast(0)
        }
        val textHeightPx = with(density) {
            (maxHeight - verticalPadding * 2 - footerHeight - bottomPadding).roundToPx().coerceAtLeast(0)
        }
        // 几何尺寸每次变化只回调一次：上层据此在后台预排下一章，不参与本组件的重组。
        val measureSpec = remember(textWidthPx, textHeightPx, density, layoutDirection) {
            ReaderMeasureSpec(
                widthPx = textWidthPx,
                heightPx = textHeightPx,
                density = density,
                layoutDirection = layoutDirection,
            )
        }
        LaunchedEffect(measureSpec) {
            if (textWidthPx > 0 && textHeightPx > 0) onMeasureSpec?.invoke(measureSpec)
        }
        val contentHash = remember(styledChapter) { styledChapter.hashCode() }
        val paginationKey = remember(
            contentHash,
            styledChapter.length,
            bodyStyle,
            textWidthPx,
            textHeightPx,
            layoutDirection,
        ) {
            ReaderPageCache.keyOf(
                contentHash = contentHash,
                textLength = styledChapter.length,
                style = bodyStyle,
                widthPx = textWidthPx,
                heightPx = textHeightPx,
                layoutDirection = layoutDirection,
            )
        }
        // 上次真正排好版的是哪一章：内容变了才算「换章」，页高/字号变化是同一章重排。
        val measuredContentHash = remember { intArrayOf(Int.MIN_VALUE) }
        val applicationContext = LocalContext.current.applicationContext
        val cacheHit = remember(paginationKey) { ReaderPageCache.get(paginationKey) }
        // 首屏先出前几页：没缓存过这一章时，前台只量文本前缀就把第一屏排出来，
        // 整章交给后台补。页边界是真实断行算的，跟整章排版的前几页一致，
        // 整章补上来时当前页不用重新定位，读者也看不出页数变多了。
        val headPages = remember(paginationKey) {
            if (cacheHit != null || !allowHeadPages) {
                null
            } else {
                ReaderPaginator.paginateHead(
                    text = styledChapter,
                    measurer = measurer,
                    style = bodyStyle,
                    widthPx = textWidthPx,
                    heightPx = textHeightPx,
                    layoutDirection = layoutDirection,
                )
            }
        }
        // 整章测量搬到后台线程：换到一章没排过的长章、或者首屏已经先出了页，都不占这一帧。
        // 同一章因为页高、字号、边距变化而重排仍然当场排——行表缓存基本都命中，
        // 重切页是微秒级，改成后台反而会让正文区先空几帧。
        val measureOffMain = cacheHit == null &&
            measuredContentHash[0] != contentHash &&
            (headPages != null || styledChapter.length > READER_DEFERRED_PAGINATION_CHARS)
        val immediatePages = remember(paginationKey) {
            cacheHit ?: if (measureOffMain) {
                null
            } else {
                ReaderPaginator.paginate(
                    text = styledChapter,
                    measurer = measurer,
                    style = bodyStyle,
                    widthPx = textWidthPx,
                    heightPx = textHeightPx,
                    layoutDirection = layoutDirection,
                    contentHash = contentHash,
                ).also { pages ->
                    measuredContentHash[0] = contentHash
                    ReaderPageCache.put(paginationKey, pages)
                }
            }
        }
        var backgroundPages by remember(paginationKey) {
            mutableStateOf<List<ReaderPage>?>(null)
        }
        // 首屏页先顶上去，整章在后台补：完整结果一到就整份换掉，首屏那几页的边界与它一致。
        val paginated: List<ReaderPage>? = immediatePages ?: backgroundPages ?: headPages
        LaunchedEffect(paginationKey) {
            if (immediatePages != null) return@LaunchedEffect
            // 长章整章测量在后台线程完成，主线程这一帧不被逐字断行占住，返回后只按页高切页上屏。
            // 后台测量不可用时退回主线程同步排版，宁可慢一点也不会空着。
            val pages = ReaderPaginator.paginateAsync(
                text = styledChapter,
                context = applicationContext,
                style = bodyStyle,
                widthPx = textWidthPx,
                heightPx = textHeightPx,
                layoutDirection = layoutDirection,
                contentHash = contentHash,
                density = density,
            ) ?: ReaderPaginator.paginate(
                text = styledChapter,
                measurer = measurer,
                style = bodyStyle,
                widthPx = textWidthPx,
                heightPx = textHeightPx,
                layoutDirection = layoutDirection,
                contentHash = contentHash,
            )
            measuredContentHash[0] = contentHash
            ReaderPageCache.put(paginationKey, pages)
            backgroundPages = pages
        }
        val pageList: List<ReaderPage> = paginated ?: emptyList()
        // 内容键一起进 key：换章即使分页列表命中同一份缓存，也要把「新一章已分页」这件事报给上层。
        LaunchedEffect(pageList, paginationContentKey) { onPaginated(pageList) }
        // 页码越界时落到最后一页：回翻上一章用最大下标表示「末页」意图，
        // 新章分页一出来就直接落在末页，不会先闪第一页再跳过去。
        val safePageIndex = if (pageList.isEmpty()) 0 else currentPageIndex.coerceIn(0, pageList.lastIndex)
        val page = pageList.getOrNull(safePageIndex)
        // 当前页直接取整章带样式文本的切片，span 随切片一起带过来，页面里不再重复判定。
        val pageSlice: AnnotatedString = remember(page, styledChapter) {
            if (page == null) {
                AnnotatedString("")
            } else {
                styledChapter.subSequence(
                    page.startOffset.coerceIn(0, styledChapter.length),
                    page.endOffset.coerceIn(page.startOffset.coerceIn(0, styledChapter.length), styledChapter.length),
                )
            }
        }
        // 手势回调只取最新这一份：手势本身不必随翻页重建，省掉每次翻页重装一次 pointerInput。
        // 首屏只排了前几页时，向后越界不代表这一章真到头（整章还在后台排）：这一小段时间里
        // 先不往下一章翻，免得「这一章还有几十页」被当成末页直接跳走。
        val headOnly = headPages != null && paginated === headPages
        val guardedPageRequest: (Int) -> Unit = { delta ->
            if (headOnly && delta > 0 && currentPageIndex >= pageList.lastIndex) {
                Unit
            } else {
                onRequestPage(delta)
            }
        }
        val currentPageRequest by rememberUpdatedState(guardedPageRequest)
        val currentOnTapBody by rememberUpdatedState(onTapBody)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            // 与常见阅读软件一致：整页可点，左三分之一上一页、
                            // 右三分之一下一页、中间三分之一呼出或收起工具栏。
                            // 屏幕边缘不再排除，系统侧滑返回优先于应用触摸，不受影响。
                            val width = size.width.toFloat()
                            if (width <= 0f) return@detectTapGestures
                            when {
                                offset.x < width / 3f -> currentPageRequest(-1)
                                offset.x > width * 2f / 3f -> currentPageRequest(1)
                                else -> currentOnTapBody()
                            }
                        }
                    }
            ) {
                when {
                    pageList.isNotEmpty() -> ReaderPageContent(
                        pageText = pageSlice,
                        bodyStyle = bodyStyle,
                        lineRuleEnabled = style.lineRuleEnabled,
                        lineRuleColor = lineRuleColor,
                        lineRuleAlpha = style.lineRuleAlpha,
                        lineRuleStyle = style.lineRuleStyle,
                        highlight = pageHighlight,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // 长章分页还没回来：这里什么都不画（背景由调用方给），
                    // 不能显示「本章还没有内容」——正常章节会被误读成空章。
                    paginated == null -> Unit
                    else -> Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // 页脚高度恒定占住：首屏还在后台补整章时页数不可信，页码先不画，
            // 免得「1/3」下一秒跳成「1/87」；正文可用高度也保持不变，不触发重新分页。
            Box(modifier = Modifier.fillMaxWidth().height(footerHeight)) {
                if (!headOnly) footer(currentPageIndex, pageList.size)
            }
        }
        overlay?.invoke(this)
    }
}

/**
 * 一页正文与行间线条。
 *
 * 单独拆出来是为了把「这一页排完才知道的排版结果」关在页内：onTextLayout 回填后只重组本组件，
 * 不再把整个分页组件（页脚、浮层、手势）一起重跑一遍；排版结果按页文本记住，
 * 翻页时不会把上一页的行位置带到新页上。
 */
@Composable
private fun ReaderPageContent(
    pageText: AnnotatedString,
    bodyStyle: TextStyle,
    lineRuleEnabled: Boolean,
    lineRuleColor: Color,
    lineRuleAlpha: Float,
    lineRuleStyle: EditorLineRuleStyle,
    modifier: Modifier = Modifier,
    /** 朗读高亮入口；被调用时才读朗读状态，订阅范围落在本组件，不牵动分页组件。 */
    highlight: ((pageText: String) -> ReaderPageHighlight?)? = null,
) {
    var pageLayout by remember(pageText) { mutableStateOf<TextLayoutResult?>(null) }
    Box(modifier = modifier) {
        // 朗读高亮画在正文下面：正文实例不变，Text 只排一次版，高亮推进只重画这几个矩形。
        val layout = pageLayout
        val mark = highlight?.invoke(pageText.text)
        if (layout != null && mark != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawReaderHighlight(layout, mark.range, mark.color)
            }
        }
        Text(
            text = pageText,
            style = bodyStyle,
            // 字色由编辑器排版决定，这里不再用页面配色覆盖。
            color = Color.Unspecified,
            onTextLayout = { result -> pageLayout = result },
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
        )
        // 行间线条与编辑器同源：位置取自这一页的真实排版结果。
        if (lineRuleEnabled) {
            PagedLineRules(
                layout = pageLayout,
                color = lineRuleColor,
                alpha = lineRuleAlpha,
                style = lineRuleStyle,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 页内朗读高亮：要涂的一段字符区间与颜色。
 *
 * 只描述区间、不携带文本，正文因此不必为了高亮复制一份带样式的副本。
 */
@Immutable
class ReaderPageHighlight(
    val range: IntRange,
    val color: Color,
)

/**
 * 按这一页的真实排版结果把高亮区间涂出来。
 *
 * 左右边界取区间首尾字符的字形框，顶底取同一行的字形框：与以前叠在 span 上的背景色
 * 走的是同一份排版数据，视觉上一致，但不再需要重建带样式的正文。
 */
private fun DrawScope.drawReaderHighlight(
    layout: TextLayoutResult,
    range: IntRange,
    color: Color,
) {
    val length = layout.layoutInput.text.length
    if (length <= 0) return
    val start = range.first.coerceIn(0, length - 1)
    val endExclusive = (range.last + 1).coerceIn(start + 1, length)
    val firstLine = layout.getLineForOffset(start)
    val lastLine = layout.getLineForOffset(endExclusive - 1)
    for (line in firstLine..lastLine) {
        // 一行一行涂：一句跨行时按行切开，行尾与行首不会多涂到别的行上。
        val segmentStart = maxOf(start, layout.getLineStart(line))
        val segmentEnd = minOf(endExclusive, layout.getLineEnd(line, visibleEnd = true))
        if (segmentStart >= segmentEnd) continue
        val head = layout.getBoundingBox(segmentStart)
        val tail = layout.getBoundingBox(segmentEnd - 1)
        if (head == Rect.Zero && tail == Rect.Zero) continue
        val left = minOf(head.left, tail.left)
        val right = maxOf(head.right, tail.right)
        val top = minOf(head.top, tail.top)
        val bottom = maxOf(head.bottom, tail.bottom)
        if (right <= left || bottom <= top) continue
        drawRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size(right - left, bottom - top),
        )
    }
}

/**
 * 超过这个字符数的章节，整章排版挪到首帧之后执行。
 *
 * 一次整章排版要按行量完整章：两三万字以上动辄几十毫秒，正好压在「点进阅读页」的那一帧上，
 * 首帧被排版占住，触摸与返回键都要等它跑完。短章（绝大多数章节）仍然在首帧内一次排完，
 * 出字时机与以前一致，不会有空白帧；只有超长章节才先出界面、紧接着排版。
 */
internal const val READER_DEFERRED_PAGINATION_CHARS = 20_000

/**
 * 浮层顶栏的触摸拦截。
 *
 * 顶栏浮在正文之上，必须自己吃掉落在它身上的触摸事件：否则点击顶栏空白处、或者
 * 手指稍微偏出返回按钮一点，事件就穿透到正文，被当成左/右三分之一点击而翻页，
 * 表现为「点返回按钮却翻了一页，还退不出去」。
 *
 * 在 Main 阶段消费：内部图标按钮先处理完自己的点击，这里再把剩余事件消费掉，
 * 不会影响按钮本身的点击。
 */
fun Modifier.consumeReaderOverlayTouches(): Modifier = this.pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            event.changes.forEach { change -> change.consume() }
        } while (event.changes.any { it.pressed })
    }
}

