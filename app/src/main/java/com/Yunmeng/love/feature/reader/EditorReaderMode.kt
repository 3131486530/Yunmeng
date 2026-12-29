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
import androidx.compose.runtime.setValue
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
    val displayText = remember(chapterText, indentChars, autoBlankLine) {
        ReaderDisplayText.displayTextOf(chapterText, indentChars, autoBlankLine)
    }
    // 整章只构建一次带样式的文本：句首放大改变字宽，分页必须按带样式的文本排版。
    val styledChapter = remember(
        chapterText,
        displayText,
        indentChars,
        sentenceLeadStyle,
        style.dialogueHighlightEnabled,
        dialogueColor,
        autoBlankLine,
    ) {
        ReaderDisplayText.styleOf(
            source = chapterText,
            displayText = displayText,
            indentChars = indentChars,
            sentenceLeadStyle = sentenceLeadStyle,
            dialogueColor = if (style.dialogueHighlightEnabled) dialogueColor else Color.Unspecified,
            autoBlankLine = autoBlankLine,
        )
    }
    // 段落起点按展示文本计算：缩进不增删换行符，段落索引与原始正文一致。
    val paragraphStarts = remember(displayText) { ReaderPaginator.paragraphStartsOf(displayText) }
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
     * 两章正文恰好完全相同时分页列表是同一个缓存实例，只按 [paginated] 作键会漏掉换章，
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
        // 正文的 hashCode 是 O(文本长度) 的，重组时每帧重算一遍没有意义，按内容记住一次。
        val contentHash = remember(styledChapter) { styledChapter.hashCode() }
        val paginated = remember(styledChapter, bodyStyle, textWidthPx, textHeightPx, layoutDirection) {
            // 整章排版是进页的主要成本：同样式同尺寸下命中缓存就直接复用偏移区间，
            // 目录来回跳、从相邻章翻回都不再重新排版整章。
            val cacheKey = ReaderPageCache.keyOf(
                contentHash = contentHash,
                textLength = styledChapter.length,
                style = bodyStyle,
                widthPx = textWidthPx,
                heightPx = textHeightPx,
                layoutDirection = layoutDirection,
            )
            ReaderPageCache.get(cacheKey) ?: ReaderPaginator.paginate(
                text = styledChapter,
                measurer = measurer,
                style = bodyStyle,
                widthPx = textWidthPx,
                heightPx = textHeightPx,
                layoutDirection = layoutDirection,
            ).also { pages -> ReaderPageCache.put(cacheKey, pages) }
        }
        // 内容键一起进 key：换章即使分页列表命中同一份缓存，也要把「新一章已分页」这件事报给上层。
        LaunchedEffect(paginated, paginationContentKey) { onPaginated(paginated) }

        // 页码越界时落到最后一页：回翻上一章用最大下标表示「末页」意图，
        // 新章分页一出来就直接落在末页，不会先闪第一页再跳过去。
        val safePageIndex = if (paginated.isEmpty()) 0 else pageIndex.coerceIn(0, paginated.lastIndex)
        val page = paginated.getOrNull(safePageIndex)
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
        var pageLayout by remember(page, safePageIndex) {
            mutableStateOf<TextLayoutResult?>(null)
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
                    .pointerInput(paginated.size, pageIndex) {
                        detectTapGestures { offset ->
                            // 与常见阅读软件一致：整页可点，左三分之一上一页、
                            // 右三分之一下一页、中间三分之一呼出或收起工具栏。
                            // 屏幕边缘不再排除，系统侧滑返回优先于应用触摸，不受影响。
                            val width = size.width.toFloat()
                            if (width <= 0f) return@detectTapGestures
                            when {
                                offset.x < width / 3f -> onRequestPage(-1)
                                offset.x > width * 2f / 3f -> onRequestPage(1)
                                else -> onTapBody()
                            }
                        }
                    }
            ) {
                if (paginated.isEmpty()) {
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = pageSlice,
                        style = bodyStyle,
                        // 字色由编辑器排版决定，这里不再用页面配色覆盖。
                        color = Color.Unspecified,
                        onTextLayout = { result -> pageLayout = result },
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds(),
                    )
                    // 行间线条与编辑器同源：位置取自这一页的真实排版结果。
                    if (style.lineRuleEnabled) {
                        PagedLineRules(
                            layout = pageLayout,
                            color = lineRuleColor,
                            alpha = style.lineRuleAlpha,
                            style = style.lineRuleStyle,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
            footer(pageIndex, paginated.size)
        }
        overlay?.invoke(this)
    }
}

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

