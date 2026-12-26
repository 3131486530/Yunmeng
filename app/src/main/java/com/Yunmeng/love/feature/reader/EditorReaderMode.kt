package com.Yunmeng.love.feature.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.input.pointer.PointerInputScope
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
import com.Yunmeng.love.core.reader.ReaderPaginator
import com.Yunmeng.love.feature.editor.PagedLineRules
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
    val bodyStyle = remember(
        style.fontId,
        style.fontSizeSp,
        style.lineHeightMultiplier,
        style.letterSpacingEm,
        style.textAlign,
        style.textColor,
        style.textColorCustomArgb,
        baseColorScheme,
    ) {
        TextStyle(
            fontSize = style.fontSizeSp.sp,
            lineHeight = (style.fontSizeSp * style.lineHeightMultiplier).sp,
            letterSpacing = style.letterSpacingEm.em,
            textAlign = style.textAlign.toTextAlign(),
            fontFamily = EditorFontCatalog.familyOf(application, style.fontId) ?: FontFamily.Default,
            color = style.textColor.toColor(baseColorScheme.onBackground, style.textColorCustomArgb),
        )
    }
    val accentColor = MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val bodyColor = style.textColor.toColor(baseColorScheme.onBackground, style.textColorCustomArgb)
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
    // 段间空行与编辑器同一份规则：空行由显示层插入，正文里不写空行。
    val paragraphGap = remember(style.paragraphGapLineHeight, style.fontSizeSp) {
        maxOf(style.paragraphGapLineHeight, style.fontSizeSp.toFloat()).sp
    }
    val displayText = remember(chapterText, indentChars, paragraphGap) {
        ReaderDisplayText.displayTextOf(chapterText, indentChars, paragraphGap)
    }
    // 整章只构建一次带样式的文本：句首放大改变字宽，分页必须按带样式的文本排版。
    val styledChapter = remember(
        chapterText,
        displayText,
        indentChars,
        sentenceLeadStyle,
        style.dialogueHighlightEnabled,
        dialogueColor,
        paragraphGap,
    ) {
        ReaderDisplayText.styleOf(
            source = chapterText,
            displayText = displayText,
            indentChars = indentChars,
            sentenceLeadStyle = sentenceLeadStyle,
            dialogueColor = if (style.dialogueHighlightEnabled) dialogueColor else Color.Unspecified,
            paragraphGap = paragraphGap,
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
        val paginated = remember(styledChapter, bodyStyle, textWidthPx, textHeightPx, layoutDirection) {
            ReaderPaginator.paginate(
                text = styledChapter,
                measurer = measurer,
                style = bodyStyle,
                widthPx = textWidthPx,
                heightPx = textHeightPx,
                layoutDirection = layoutDirection,
            )
        }
        LaunchedEffect(paginated) { onPaginated(paginated) }

        val page = paginated.getOrNull(pageIndex)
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
        var pageLayout by remember(page, pageIndex) {
            mutableStateOf<TextLayoutResult?>(null)
        }

        val edgeExclusionPx = with(density) { READER_EDGE_EXCLUSION.roundToPx().toFloat() }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(paginated.size, pageIndex, edgeExclusionPx) {
                        detectReaderPageTaps(
                            edgeExclusionPx = edgeExclusionPx,
                            onTap = { position, width ->
                                when {
                                    position < width / 3f -> onRequestPage(-1)
                                    position > width * 2f / 3f -> onRequestPage(1)
                                    else -> onTapBody()
                                }
                            },
                        )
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

/**
 * 屏幕左右边缘留给系统返回手势的宽度。
 *
 * 系统返回手势是从屏幕边缘起手滑动的，正文在这里一律不当点击处理，
 * 否则「滑动返回」会被当成一次点击翻页：页面没退出去，反而翻了一页。
 * 取值比系统边缘手势带（约 20~30dp）更宽，覆盖各机型的手势区差异。
 */
private val READER_EDGE_EXCLUSION = 40.dp

/**
 * 阅读页正文点击翻页手势。
 *
 * 不用 detectTapGestures：它只看按下位置就认点击，抬手时手指早已划走、或者事件已经被
 * 系统返回手势 / 上层顶栏按钮接管，也照样算一次点击，真机上就表现为
 * 「滑动返回却翻了页」「点顶栏返回按钮却翻了页」。这里逐个事件判断，满足全部条件才算点击：
 * 1. 按下点未被其它组件消费，且不落在屏幕左右边缘（系统返回手势区）；
 * 2. 从按下到抬手，手指位移始终没有超过 touchSlop（超过即视为滑动，交给系统）；
 * 3. 抬手时事件没有被消费。
 */
internal suspend fun PointerInputScope.detectReaderPageTaps(
    edgeExclusionPx: Float,
    onTap: (positionX: Float, width: Float) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val width = size.width.toFloat()
        if (down.isConsumed) return@awaitEachGesture
        if (width <= edgeExclusionPx * 2f) return@awaitEachGesture
        if (down.position.x < edgeExclusionPx || down.position.x > width - edgeExclusionPx) {
            return@awaitEachGesture
        }
        val touchSlop = viewConfiguration.touchSlop
        var abandoned = false
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (change.isConsumed) abandoned = true
            if ((change.position - down.position).getDistance() > touchSlop) abandoned = true
            if (!change.pressed) {
                if (!abandoned && !change.isConsumed) onTap(change.position.x, width)
                break
            }
        }
    }
}
