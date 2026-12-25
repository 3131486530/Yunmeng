package com.Yunmeng.love.core.text

import android.graphics.Color
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan

/**
 * 正文排版链路预热。
 *
 * 长章节进页面时，第一次「变换 + 整篇排版」会同时承担字体首次加载、行布局类首次加载、
 * 带可变字号 span 的行内分段、JIT 解释执行等一次性成本。真机读数里同一段正文的稳态排版
 * 只有十几毫秒，冷启动那一次却要几百毫秒，差距基本都在这些一次性成本上。
 *
 * 这里在启动后抽空跑几轮等价的小规模排版，把上述成本提前到用户还在书架页时付掉，
 * 进章节那一帧只剩真正的排版计算。只构造本地对象、不碰任何应用状态，失败也不影响功能。
 */
object TextLayoutPrewarm {

    /** 预热轮数。首轮付类加载与字体加载，后续轮次让 JIT 完成编译。 */
    private const val ROUNDS = 3

    /** 预热样本的默认字号，接近正文默认字号在 2.75x 屏上的像素值。 */
    private const val DEFAULT_TEXT_SIZE_PX = 42f

    private const val DEFAULT_LINE_SPACING_MULTIPLIER = 1.6f

    private const val DEFAULT_WIDTH_PX = 900

    /** 句首放大相对正文的放大倍率，与编辑器里句首提示的放大比例保持同一量级。 */
    private const val LEAD_SCALE = 1.25f

    /**
     * 跑一轮排版预热，可重复调用。
     *
     * @param textSizePx 样本字号，传正文实际字号更贴合，未知时用默认值。
     */
    fun warmUp(
        textSizePx: Float = DEFAULT_TEXT_SIZE_PX,
        lineSpacingMultiplier: Float = DEFAULT_LINE_SPACING_MULTIPLIER,
        widthPx: Int = DEFAULT_WIDTH_PX,
    ) {
        if (textSizePx <= 0f) return
        val sample = buildSample(textSizePx)
        val paint = TextPaint().apply {
            this.textSize = textSizePx
            this.color = Color.BLACK
            isAntiAlias = true
        }
        val layoutWidth = if (widthPx > 0) widthPx else DEFAULT_WIDTH_PX
        repeat(ROUNDS) {
            val layout = StaticLayout.Builder
                .obtain(sample, 0, sample.length, paint, layoutWidth)
                .setLineSpacing(0f, lineSpacingMultiplier)
                .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                .build()
            // StaticLayout 的行数据是惰性算的，读一次行底位置把整篇行布局真正跑出来
            val lastLine = layout.lineCount - 1
            if (lastLine >= 0) {
                layout.getLineTop(lastLine)
            }
        }
    }

    /**
     * 构造一段带可变字号与对话色的样本。
     *
     * 句首放大在排版层表现为「同一行里出现字号不同的 run」，会触发行内拆分与字体度量重算，
     * 是冷启动排版里最贵的一类路径，样本必须把 span 带上，否则预热覆盖不到。
     */
    private fun buildSample(textSizePx: Float): CharSequence {
        val builder = StringBuilder()
        repeat(24) { index ->
            when (index % 3) {
                0 -> builder.append("他抬头看了一眼天色，风从巷口灌进来，吹得檐上的灯笼晃了又晃。\n")
                1 -> builder.append("“你终于来了。”她没有回头，声音轻得像怕惊动什么。“我等了很久。”\n")
                else -> builder.append("远处的钟声敲过三下，街上的影子已经稀了，只剩雨水顺着瓦楞往下淌。\n")
            }
        }
        val text = builder.toString()
        val spannable = SpannableString(text)
        // 句首放大：每段第一个字换大字号
        var lineStart = 0
        while (lineStart < text.length) {
            if (text[lineStart] != '\n') {
                spannable.setSpan(
                    AbsoluteSizeSpan((textSizePx * LEAD_SCALE).toInt()),
                    lineStart,
                    lineStart + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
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
