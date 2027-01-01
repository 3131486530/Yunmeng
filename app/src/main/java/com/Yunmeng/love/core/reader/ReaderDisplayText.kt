package com.Yunmeng.love.core.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.Yunmeng.love.core.editor.EditorDisplayTransformation

/**
 * 阅读页正文显示层排版：共用章节编辑器的缩进、自动空一行、句首放大、对话高亮规则。
 *
 * 编辑器走 EditorDisplayTransformation（OutputTransformation）的显示层，阅读页正文是只读的
 * 整章文本，没有输入缓冲区，所以这里直接用编辑器那份 [EditorDisplayTransformation.displayLayoutOf]
 * 排版计划渲染：
 * 1. displayTextOf：段首补全角空格缩进、段落之间补空行，正文本身不插任何字符；
 * 2. styleOf：在展示坐标上套句首放大与对话高亮，判定规则同样来自
 *    EditorDisplayTransformation，不另写一套。
 */
object ReaderDisplayText {

    /**
     * 整章显示层结果：[displayText] 是插好缩进与空行的展示文本，[styled] 是在展示坐标上套好
     * 句首放大与对话高亮的带样式文本，[paragraphStarts] 是展示文本里每段的起始字符偏移。
     * 三者必须来自同一次扫描，否则按段落定位与实际排版会错位。
     */
    class StyledChapter(
        val displayText: String,
        val styled: AnnotatedString,
        val paragraphStarts: IntArray,
    )

    /** 生成阅读页展示文本：段首缩进与自动空一行。 */
    fun displayTextOf(
        source: String,
        indentChars: Int,
        autoBlankLine: Boolean = false,
    ): String {
        if (source.isEmpty()) return source
        val layout = EditorDisplayTransformation.displayLayoutOf(
            source = source,
            indentChars = indentChars,
            includeTrailingParagraph = false,
            autoBlankLine = autoBlankLine,
        )
        if (layout.insertCount == 0) return source
        return layout.render(source)
    }

    /** 在展示文本上套句首放大与对话高亮。 */
    fun styleOf(
        source: String,
        displayText: String,
        indentChars: Int,
        sentenceLeadStyle: SpanStyle?,
        dialogueColor: Color,
        autoBlankLine: Boolean = false,
    ): AnnotatedString {
        val builder = AnnotatedString.Builder(displayText)
        if (source.isEmpty() || displayText.isEmpty()) return builder.toAnnotatedString()
        // 排版插入点、句首、对话三件事原来各扫一遍整章（长章节三遍），这里合并成一遍：
        // 插入点必须扫到全文，句首与对话顺路收集，结果与分别扫描逐项一致。
        val scan = EditorDisplayTransformation.scanLayoutAndStyles(
            source = source,
            indentChars = indentChars,
            autoBlankLine = autoBlankLine,
            collectLeads = sentenceLeadStyle != null,
            collectDialogue = dialogueColor != Color.Unspecified,
            includeTrailingParagraph = false,
        )
        val layout = scan.layout
        fun displayOffset(sourcePosition: Int): Int = layout.map(sourcePosition)
        if (sentenceLeadStyle != null) {
            val leads = scan.sentenceLeads
            var applied = 0
            for (leadPosition in leads) {
                if (applied >= EditorDisplayTransformation.MAX_SENTENCE_LEADS) break
                val leadStart = displayOffset(leadPosition)
                val leadEnd = displayOffset(leadPosition + 1)
                if (leadEnd > leadStart && leadEnd <= displayText.length) {
                    builder.addStyle(sentenceLeadStyle, leadStart, leadEnd)
                    applied++
                }
            }
        }
        if (dialogueColor != Color.Unspecified) {
            val pairs = scan.dialogueRanges
            // 对话色只有一种，样式建一次复用：原来每个对话区间都新建一个 SpanStyle
            val dialogueStyle = SpanStyle(color = dialogueColor)
            var applied = 0
            var pairIndex = 0
            while (pairIndex + 1 < pairs.size &&
                applied < EditorDisplayTransformation.MAX_DIALOGUE_RANGES) {
                val start = displayOffset(pairs[pairIndex])
                val endExclusive = displayOffset(pairs[pairIndex + 1] + 1)
                if (endExclusive > start && endExclusive <= displayText.length) {
                    builder.addStyle(dialogueStyle, start, endExclusive)
                    applied++
                }
                pairIndex += 2
            }
        }
        return builder.toAnnotatedString()
    }

    /**
     * 一次扫描同时产出展示文本、带样式文本与段落起点。
     *
     * 阅读页进页只需要这三样东西，而它们本来就出自同一次全文扫描：
     * 以前先 [displayTextOf] 扫一遍拿展示文本、再 [styleOf] 扫一遍套样式、最后再单独数一遍段落起点，
     * 长章节等于把整章多走了两遍。这里把三件事合成一次 [EditorDisplayTransformation.scanLayoutAndStyles]，
     * 段落起点随展示文本顺路收集，返回结果与分别调用逐项一致。
     */
    fun buildStyledChapter(
        source: String,
        indentChars: Int,
        sentenceLeadStyle: SpanStyle?,
        dialogueColor: Color,
        autoBlankLine: Boolean = false,
    ): StyledChapter {
        if (source.isEmpty()) {
            return StyledChapter(
                displayText = "",
                styled = AnnotatedString(""),
                paragraphStarts = intArrayOf(0),
            )
        }
        val collectDialogue = dialogueColor != Color.Unspecified
        val scan = EditorDisplayTransformation.scanLayoutAndStyles(
            source = source,
            indentChars = indentChars,
            autoBlankLine = autoBlankLine,
            collectLeads = sentenceLeadStyle != null,
            collectDialogue = collectDialogue,
            includeTrailingParagraph = false,
        )
        val layout = scan.layout
        // 插入点为空时直接复用原字符串，不做任何复制。
        val displayText = if (layout.insertCount == 0) source else layout.render(source)
        val builder = AnnotatedString.Builder(displayText)
        fun displayOffset(sourcePosition: Int): Int = layout.map(sourcePosition)
        if (sentenceLeadStyle != null) {
            val leads = scan.sentenceLeads
            var applied = 0
            for (leadPosition in leads) {
                if (applied >= EditorDisplayTransformation.MAX_SENTENCE_LEADS) break
                val leadStart = displayOffset(leadPosition)
                val leadEnd = displayOffset(leadPosition + 1)
                if (leadEnd > leadStart && leadEnd <= displayText.length) {
                    builder.addStyle(sentenceLeadStyle, leadStart, leadEnd)
                    applied++
                }
            }
        }
        if (collectDialogue) {
            val pairs = scan.dialogueRanges
            // 对话色只有一种，样式建一次复用
            val dialogueStyle = SpanStyle(color = dialogueColor)
            var applied = 0
            var pairIndex = 0
            while (pairIndex + 1 < pairs.size &&
                applied < EditorDisplayTransformation.MAX_DIALOGUE_RANGES) {
                val start = displayOffset(pairs[pairIndex])
                val endExclusive = displayOffset(pairs[pairIndex + 1] + 1)
                if (endExclusive > start && endExclusive <= displayText.length) {
                    builder.addStyle(dialogueStyle, start, endExclusive)
                    applied++
                }
                pairIndex += 2
            }
        }
        return StyledChapter(
            displayText = displayText,
            styled = builder.toAnnotatedString(),
            paragraphStarts = ReaderPaginator.paragraphStartsOf(displayText),
        )
    }

    /**
     * 整章显示层结果的缓存。
     *
     * 换章时阅读页拿到的是一份新的正文字符串，界面侧的 remember 必然要重跑一次；如果每次都
     * 从头扫一遍全文，跨章翻页、目录来回跳就都要在进页那一帧付一次整章扫描。
     * 键取内容指纹 + 样式参数，同一章同样式只扫一遍。容量很小：一章带样式文本连同 span 也就
     * 一两百 KB，留三章足够覆盖「上一章 / 当前章 / 下一章」。
     */
    private const val STYLED_CACHE_ENTRIES = 3

    private val styledCache =
        object : LinkedHashMap<String, StyledChapter>(STYLED_CACHE_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, StyledChapter>,
            ): Boolean = size > STYLED_CACHE_ENTRIES
        }

    /** 缓存键：内容指纹 + 样式参数。String.hashCode 第一次算完会记在字符串里，之后取键不再遍历正文。 */
    private fun styledCacheKey(
        source: String,
        indentChars: Int,
        sentenceLeadStyle: SpanStyle?,
        dialogueColor: Color,
        autoBlankLine: Boolean,
    ): String = buildString(96) {
        append(source.hashCode()).append('#')
        append(source.length).append('#')
        append(indentChars).append('#')
        append(sentenceLeadStyle?.hashCode() ?: 0).append('#')
        append(dialogueColor.value.toLong()).append('#')
        append(autoBlankLine)
    }

    /**
     * 只查缓存，不构建。
     *
     * 界面据此判断「这一章现在能不能当场拿到显示层」：拿不到的超长章就交给后台扫，
     * 主线程不为了这一次进页先卡一下。
     */
    fun cachedStyledChapter(
        source: String,
        indentChars: Int,
        sentenceLeadStyle: SpanStyle?,
        dialogueColor: Color,
        autoBlankLine: Boolean = false,
    ): StyledChapter? {
        if (source.isEmpty()) return null
        val key = styledCacheKey(source, indentChars, sentenceLeadStyle, dialogueColor, autoBlankLine)
        return synchronized(styledCache) { styledCache[key] }
    }

    /** 带缓存的整章显示层构建，结果与 [buildStyledChapter] 完全一致。 */
    fun buildStyledChapterCached(
        source: String,
        indentChars: Int,
        sentenceLeadStyle: SpanStyle?,
        dialogueColor: Color,
        autoBlankLine: Boolean = false,
    ): StyledChapter {
        if (source.isEmpty()) {
            return StyledChapter(
                displayText = "",
                styled = AnnotatedString(""),
                paragraphStarts = intArrayOf(0),
            )
        }
        // String.hashCode 第一次算完会记在字符串里，之后取缓存键不再遍历正文。
        val key = styledCacheKey(source, indentChars, sentenceLeadStyle, dialogueColor, autoBlankLine)
        synchronized(styledCache) { styledCache[key] }?.let { return it }
        val built = buildStyledChapter(
            source = source,
            indentChars = indentChars,
            sentenceLeadStyle = sentenceLeadStyle,
            dialogueColor = dialogueColor,
            autoBlankLine = autoBlankLine,
        )
        synchronized(styledCache) { styledCache[key] = built }
        return built
    }
}
