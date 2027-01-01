package com.Yunmeng.love.feature.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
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
import com.Yunmeng.love.core.reader.ReaderPage
import com.Yunmeng.love.core.reader.ReaderPageCache
import com.Yunmeng.love.core.reader.ReaderPaginator
import com.Yunmeng.love.feature.editor.PagedLineRules
import com.Yunmeng.love.feature.editor.rememberEditorBodyTextStyle
import com.Yunmeng.love.feature.editor.toColor
import com.Yunmeng.love.feature.editor.toTextAlign
import com.Yunmeng.love.ui.theme.LocalBaseColorScheme
import java.util.concurrent.atomic.AtomicBoolean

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
    val dialogueColor = style.dialogueHighlightColor.toColor(accentColor, style.dialogueCustomColorArgb)
    // 句首强调只有放大一种形态，关闭或放大比例为 0 时不着样式。
    val sentenceLeadStyle = remember(
        style.sentenceLeadEnabled,
        style.sentenceLeadScale,
        style.fontSizeSp,
        style.letterSpacingEm,
    ) {
        if (!style.sentenceLeadEnabled || style.sentenceLeadScale <= EditorStyle.MIN_SENTENCE_LEAD_SCALE) {
            null
        } else {
            SpanStyle(
                fontSize = (style.fontSizeSp * style.sentenceLeadScale).sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = style.letterSpacingEm.em,
            )
        }
    }
    val lineRuleColor = remember(style.lineRuleColor, bodyColor, accentColor, mutedColor) {
        style.lineRuleColor.toColor(
            bodyColor = bodyColor,
            accentColor = accentColor,
            mutedColor = mutedColor,
        )
    }
    val indentChars = EditorStyle.PARAGRAPH_INDENT_CHARS
    // 自动空一行：与编辑器共用同一份排版计划，段落之间补一行空行，正文里不写空行字符。
    val autoBlankLine = style.autoBlankLineEnabled
    val dialogueStyleColor = if (style.dialogueHighlightEnabled) dialogueColor else Color.Unspecified
    // 整章只扫一遍：展示文本、带样式文本与段落起点由同一次全文扫描产出。
    // 以前展示文本扫一遍、样式中再扫一遍、段落起点又数一遍，长章进页白走两遍全文。
    // 句首放大改变字宽，分页必须按带样式的文本排版，所以样式也在这一次里套好。
    val styled = remember(
        chapterText,
        indentChars,
        autoBlankLine,
        sentenceLeadStyle,
        dialogueStyleColor,
    ) {
        ReaderDisplayText.buildStyledChapter(
            source = chapterText,
            indentChars = indentChars,
            sentenceLeadStyle = sentenceLeadStyle,
            dialogueColor = dialogueStyleColor,
            autoBlankLine = autoBlankLine,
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
    pageIndex: Int,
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
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = style.horizontalPaddingDp.dp,
    verticalPadding: Dp = 16.dp,
    footerHeight: Dp = 26.dp,
    bottomPadding: Dp = 0.dp,
    /** 朗读高亮等场景可以整页替换渲染内容；为空时按 [styledChapter] 切片。 */
    pageOverride: AnnotatedString? = null,
    footer: @Composable (pageIndex: Int, pageCount: Int) -> Unit,
    overlay: (@Composable BoxScope.() -> Unit)? = null,
) {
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
        // 屏幕上已经有过分页：页高或样式再变时一律当场重排，不做延后。
        // 这时候行表缓存基本都命中，重排只是按新页高重切页，反而比延后早一帧出字。
        // 用普通引用而不是 State：这个标记只影响「要不要延后排版」，不需要参与重组。
        val hasShownPages = remember { AtomicBoolean(false) }
        // 整章排版是进页的主要成本：命中缓存就直接复用偏移区间，
        // 目录来回跳、从相邻章翻回都不再重新排版整章。
        // 短章在本次组合里一次排完（常见章节只有几毫秒，第一帧就有正文，行为与以前一致）；
        // 首次进入超过阈值的长章把整章排版挪到首帧之后，点进超长章节时不会有那么一帧被排版整个占住。
        val immediatePages = remember(paginationKey) {
            ReaderPageCache.get(paginationKey) ?: run {
                val deferPagination =
                    !hasShownPages.get() && styledChapter.length > READER_DEFERRED_PAGINATION_CHARS
                if (deferPagination) {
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
                    ).also { pages -> ReaderPageCache.put(paginationKey, pages) }
                }
            }
        }
        var deferredPages by remember(paginationKey) {
            mutableStateOf<List<ReaderPage>?>(null)
        }
        val paginated: List<ReaderPage>? = immediatePages ?: deferredPages
        LaunchedEffect(paginationKey) {
            if (immediatePages != null) return@LaunchedEffect
            // 先把这一帧画出去（背景、页码栏、换章途中的上一章画面），紧接着再对整章排版。
            withFrameNanos { }
            deferredPages = ReaderPaginator.paginate(
                text = styledChapter,
                measurer = measurer,
                style = bodyStyle,
                widthPx = textWidthPx,
                heightPx = textHeightPx,
                layoutDirection = layoutDirection,
                contentHash = contentHash,
            ).also { pages -> ReaderPageCache.put(paginationKey, pages) }
        }
        val pageList: List<ReaderPage> = paginated ?: emptyList()
        // 内容键一起进 key：换章即使分页列表命中同一份缓存，也要把「新一章已分页」这件事报给上层。
        LaunchedEffect(pageList, paginationContentKey) { onPaginated(pageList) }
        LaunchedEffect(pageList.isEmpty()) {
            if (pageList.isNotEmpty()) hasShownPages.set(true)
        }

        // 页码越界时落到最后一页：回翻上一章用最大下标表示「末页」意图，
        // 新章分页一出来就直接落在末页，不会先闪第一页再跳过去。
        val safePageIndex = if (pageList.isEmpty()) 0 else pageIndex.coerceIn(0, pageList.lastIndex)
        val page = pageList.getOrNull(safePageIndex)
        // 当前页直接取整章带样式文本的切片，span 随切片一起带过来，页面里不再重复判定。
        val pageSlice: AnnotatedString = remember(page, styledChapter, pageOverride) {
            pageOverride ?: if (page == null) {
                AnnotatedString("")
            } else {
                styledChapter.subSequence(
                    page.startOffset.coerceIn(0, styledChapter.length),
                    page.endOffset.coerceIn(page.startOffset.coerceIn(0, styledChapter.length), styledChapter.length),
                )
            }
        }
        // 手势回调只取最新这一份：手势本身不必随翻页重建，省掉每次翻页重装一次 pointerInput。
        val currentOnRequestPage by rememberUpdatedState(onRequestPage)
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
                                offset.x < width / 3f -> currentOnRequestPage(-1)
                                offset.x > width * 2f / 3f -> currentOnRequestPage(1)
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
            footer(pageIndex, pageList.size)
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
) {
    var pageLayout by remember(pageText) { mutableStateOf<TextLayoutResult?>(null) }
    Box(modifier = modifier) {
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
 * 超过这个字符数的章节，整章排版挪到首帧之后执行。
 *
 * 一次整章排版要按行量完整章：两三万字以上动辄几十毫秒，正好压在「点进阅读页」的那一帧上，
 * 首帧被排版占住，触摸与返回键都要等它跑完。短章（绝大多数章节）仍然在首帧内一次排完，
 * 出字时机与以前一致，不会有空白帧；只有超长章节才先出界面、紧接着排版。
 */
private const val READER_DEFERRED_PAGINATION_CHARS = 20_000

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

