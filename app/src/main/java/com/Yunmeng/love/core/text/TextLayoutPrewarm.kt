package com.Yunmeng.love.core.text

import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan

/**
 * 正文排版链路预热（分片版）。
 *
 * 长章节进页面时，第一次「变换 + 整篇排版」会同时承担字体首次加载、行布局类首次加载、
 * 带 span 的行内分段、JIT 解释执行等一次性成本。真机读数里同一段正文的稳态排版只有
 * 十几毫秒，冷启动那次却要几百毫秒，差距基本都在这些一次性成本上。
 *
 * 5.5.30 的旧版是在进程启动 400ms 后一次性跑完三轮，正好和首批正文装载、用户首次输入
 * 抢主线程，A/B 两组极值完全一致且掉帧变差，因此 5.5.31 撤掉。本版改为：
 * 由编辑页在正文装载完成（contentLoaded）之后再延迟触发，并且拆成 [STAGES] 个分片，
 * 每个分片只排一段短文本，分片之间由调用方让出线程，避免自造长帧。
 *
 * 只构造本地排版对象、不碰任何应用状态，失败也不影响功能。
 */
object TextLayoutPrewarm {

    /** 分片数量。调用方按 [warmUpStage] 逐片调用，片间让出一帧。 */
    const val STAGES = 3

    /** 是否已经跑过一次。进程内只预热一次，反复进出章节不再重复投入。 */
    @Volatile
    var warmedUp: Boolean = false
        private set

    /** 每个分片排版的段落数，控制单片的耗时不超过一帧太多。 */
    private const val STAGE_PARAGRAPHS = 6

    /** 预热样本的默认字号，接近正文默认字号在 2.75x 屏上的像素值。 */
    private const val DEFAULT_TEXT_SIZE_PX = 42f

    private const val DEFAULT_LINE_SPACING_MULTIPLIER = 1.6f

    private const val DEFAULT_WIDTH_PX = 900

    /** 旧「句首放大」路径的放大倍率，与编辑器句首放大的量级保持一致。 */
    private const val LEAD_SCALE = 1.25f

    private val PARAGRAPHS = listOf(
        "他抬头看了一眼天色，风从巷口灌进来，吹得檐上的灯笼晃了又晃。",
        "“你终于来了。”她没有回头，声音轻得像怕惊动什么。“我等了很久。”",
        "远处的钟声敲过三下，街上的影子已经稀了，只剩雨水顺着瓦楞往下淌。",
        "案上的灯芯爆了一下，纸页边缘卷起来，墨迹还没有干透。",
        "他把伞收拢靠在门边，鞋底的水在青砖上洇出两团暗色。",
        "“明天再说吧。”她合上本子，把笔搁在杯沿上，起身去关窗。",
    )

    /**
     * 跑第 [stage] 个分片的排版预热，可重复调用。
     *
     * @param stage 分片序号，取 0 到 [STAGES] - 1；越界会被折算回范围内。
     * @param textSizePx 样本字号，传正文实际字号更贴合，未知时用默认值。
     */
    fun warmUpStage(
        stage: Int,
        textSizePx: Float = DEFAULT_TEXT_SIZE_PX,
        lineSpacingMultiplier: Float = DEFAULT_LINE_SPACING_MULTIPLIER,
        widthPx: Int = DEFAULT_WIDTH_PX,
    ) {
        if (textSizePx <= 0f) return
        val index = if (stage < 0) 0 else stage % STAGES
        val sample = buildSample(index, textSizePx)
        val paint = TextPaint().apply {
            this.textSize = textSizePx
            this.color = Color.BLACK
            isAntiAlias = true
        }
        val layoutWidth = if (widthPx > 0) widthPx else DEFAULT_WIDTH_PX
        val spacing = if (lineSpacingMultiplier > 0f) lineSpacingMultiplier else DEFAULT_LINE_SPACING_MULTIPLIER
        val layout = StaticLayout.Builder
            .obtain(sample, 0, sample.length, paint, layoutWidth)
            .setLineSpacing(0f, spacing)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .build()
        // StaticLayout 的行数据是惰性算的，读一次行底位置把整篇行布局真正跑出来
        val lastLine = layout.lineCount - 1
        if (lastLine >= 0) {
            layout.getLineTop(lastLine)
        }
        if (index == STAGES - 1) {
            warmedUp = true
        }
    }

    /**
     * 构造一段带句首强调与对话色的样本。
     *
     * 句首强调在排版层表现为「同一行里出现不同字体或不同字号的 run」，会触发行内拆分与
     * 字体度量重算，是冷启动排版里最贵的一类路径。样本因此同时覆盖两条路径：
     * 段首加粗（当前句首方案，字号不变）与首段段首变大字号（旧的放大方案，供切回时预热）。
     */
    private fun buildSample(stage: Int, textSizePx: Float): CharSequence {
        val builder = StringBuilder()
        repeat(STAGE_PARAGRAPHS) { offset ->
            builder.append(PARAGRAPHS[(stage + offset) % PARAGRAPHS.size]).append('\n')
        }
        val text = builder.toString()
        val spannable = SpannableString(text)
        var lineStart = 0
        var paragraphIndex = 0
        while (lineStart < text.length) {
            if (text[lineStart] != '\n') {
                spannable.setSpan(
                    StyleSpan(Typeface.BOLD),
                    lineStart,
                    lineStart + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
                if (paragraphIndex == 0) {
                    spannable.setSpan(
                        AbsoluteSizeSpan((textSizePx * LEAD_SCALE).toInt()),
                        lineStart,
                        lineStart + 1,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                    )
                }
                paragraphIndex++
            }
            val lineEnd = text.indexOf('\n', lineStart)
            if (lineEnd < 0) break
            lineStart = lineEnd + 1
        }
        // 对话高亮：引号内换色，覆盖带颜色的 span 应用路径
        var searchFrom = 0
        while (searchFrom < text.length) {
            val open = text.indexOf('“', searchFrom)
            if (open < 0) break
            val close = text.indexOf('”', open + 1)
            if (close < 0) break
            spannable.setSpan(
                ForegroundColorSpan(Color.BLACK),
                open,
                close + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            searchFrom = close + 1
        }
        return spannable
    }
}
