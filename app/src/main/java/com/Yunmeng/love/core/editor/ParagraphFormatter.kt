package com.Yunmeng.love.core.editor

/** 段落整理的产物：整理后的正文与整理后光标应落到的位置。 */
data class ParagraphFormatOutput(
    val text: String,
    val cursor: Int,
)

/**
 * 段落整理：把语音码字堆积成一整段的正文，按句末标点重新断成独立段落。
 *
 * 与旧版 Flutter 实现的取舍：
 * - 旧版把换行整体视作空白后重排，会打散已经用空行分好的段落；
 * 本实现保留空行作为硬段落边界，只丢弃行内的软换行，避免二次整理破坏既有排版。
 * - 旧版依赖字符索引估算光标，本实现为每个源字符记录输出位置，
 * 光标严格落在同一句话的同一位置。
 */
object ParagraphFormatter {

    /** 段首缩进使用的两个全角空格。 */
    const val INDENT = "\u3000\u3000"

    /** 默认断行标点：句末标点与成对符号的右半部分。 */
    val DEFAULT_BREAK_MARKS: List<Char> = listOf('。', '！', '？', '…', '；', '!', '?', ';')

    /** 断行后仍归入前一段的收尾符号。 */
    private val TRAILING_MARKS = charArrayOf(
        '”', '’', '"', '\'', '）', ')', '】', ']', '》', '」', '』', '〉',
    )

    private fun isTrailing(c: Char): Boolean = TRAILING_MARKS.any { it == c }

    private fun isBlank(c: Char): Boolean = c == ' ' || c == '\t' || c == '\u3000' || c == '\u00A0'

    private fun isSpace(c: Char): Boolean = c == '\n' || c == '\r' || isBlank(c)

    /**
     * 在 `[from, to)` 里找一个可以安全切开的位置，供分片整理使用。
     *
     * 切点必须落在「一段结束、下一段开始」的边界上：同一段被拆到两片、各自整理，
     * 拼接处就会凭空多出一次断行。这里取最后一个断行标点连同其后收尾符号（含跨空白
     * 桥接的那些）之后的位置，吞并规则与 [format] 完全一致。
     *
     * 找不到标点切点时返回 [to]：极长的无标点文本退化为硬切。
     */
    fun findSafeCut(
        source: CharSequence,
        from: Int,
        to: Int,
        breakMarks: Collection<Char> = DEFAULT_BREAK_MARKS,
    ): Int {
        val n = source.length
        val marks = breakMarks.ifEmpty { DEFAULT_BREAK_MARKS }
        val start = from.coerceIn(0, n)
        val limit = to.coerceIn(start, n)
        var cut = -1
        var index = start
        while (index < limit) {
            if (!marks.contains(source[index])) {
                index++
                continue
            }
            // 标点后紧跟的重复标点、收尾引号、跨空白桥接的标点都归入本段，切点必须在它们之后
            var next = index + 1
            while (true) {
                var probe = next
                while (probe < n && isSpace(source[probe])) probe++
                if (probe < n && (marks.contains(source[probe]) || isTrailing(source[probe]))) {
                    next = probe + 1
                    continue
                }
                break
            }
            cut = next
            index = next
        }
        return if (cut > start && cut <= n) cut else limit
    }

    /**
     * 整理正文。
     *
     * @param source 正文原文
     * @param caret 整理前的光标位置（0..source.length）
     * @param breakMarks 触发断行的标点集合，为空时回退到默认集合
     * @param indent 是否在段首缩进两个字符
     * @param blankLine 是否在段与段之间留一个空行
     */
    fun format(
        source: String,
        caret: Int,
        breakMarks: Collection<Char> = DEFAULT_BREAK_MARKS,
        indent: Boolean = true,
        blankLine: Boolean = false,
    ): ParagraphFormatOutput {
        if (source.isEmpty()) return ParagraphFormatOutput(source, 0)
        val marks: Set<Char> = breakMarks.ifEmpty { DEFAULT_BREAK_MARKS }.toSet()
        val n = source.length
        val caretAt = caret.coerceIn(0, n)

        // 第一遍：切分出段落区间，同时清洗段内软换行与多余空白
        val segments = ArrayList<IntArray>(n / 16 + 1)
        val builder = StringBuilder(n)
        // sourceIndex -> builder 内位置（相对当前段），-1 表示该字符被丢弃
        val localMap = IntArray(n + 1) { -1 }
        var segStartOffset = 0
        var pendingSegmentStart = -1
        var lastContentIndex = -1
        var i = 0

        fun closeSegment() {
            if (pendingSegmentStart >= 0 && lastContentIndex >= pendingSegmentStart) {
                segments += intArrayOf(pendingSegmentStart, lastContentIndex + 1, segStartOffset, builder.length)
            }
            pendingSegmentStart = -1
            lastContentIndex = -1
        }

        while (i < n) {
            val c = source[i]
            if (c == '\r') {
                i++
                continue
            }
            if (c == '\n') {
                // 连续空行（含只含空白的行）视为硬段落边界
                var j = i + 1
                var sawBlankLine = false
                while (j < n) {
                    val next = source[j]
                    if (next == '\r' || isBlank(next)) {
                        j++
                        continue
                    }
                    if (next == '\n') {
                        sawBlankLine = true
                        j++
                        continue
                    }
                    break
                }
                if (sawBlankLine) {
                    closeSegment()
                    segStartOffset = builder.length
                }
                i = j
                continue
            }
            if (isBlank(c)) {
                // 段内空白折叠为单个空格，段首段尾空白稍后统一裁剪
                if (builder.isNotEmpty() && builder.last() != ' ') {
                    localMap[i] = builder.length
                    builder.append(' ')
                }
                i++
                continue
            }
            if (pendingSegmentStart < 0) pendingSegmentStart = i
            localMap[i] = builder.length
            lastContentIndex = i
            builder.append(c)
            if (marks.contains(c)) {
                // 吞掉并排的重复标点与收尾引号，避免出现「。」单独成段
                var j = i + 1
                while (j < n) {
                    val next = source[j]
                    if (next == ' ' || next == '\n' || next == '\r' || isBlank(next)) {
                        // 跨软换行的收尾符号仍归入本段
                        var k = j
                        while (k < n && (source[k] == ' ' || source[k] == '\n' || source[k] == '\r' || isBlank(source[k]))) {
                            k++
                        }
                        if (k < n && (marks.contains(source[k]) || isTrailing(source[k]))) {
                            j = k
                            continue
                        }
                        break
                    }
                    if (marks.contains(next) || isTrailing(next)) {
                        localMap[j] = builder.length
                        lastContentIndex = j
                        builder.append(next)
                        j++
                        continue
                    }
                    break
                }
                i = j
                closeSegment()
                segStartOffset = builder.length
                continue
            }
            i++
        }
        closeSegment()

        if (segments.isEmpty()) {
            return ParagraphFormatOutput(source, caretAt)
        }

        // 第二遍：按整理设置拼接最终正文，并建立源索引到输出索引的映射
        val out = StringBuilder(builder.length + segments.size * 4)
        val map = IntArray(n + 1) { -1 }
        for (index in segments.indices) {
            val seg = segments[index]
            val sourceStart = seg[0]
            val sourceEnd = seg[1]
            val localStart = seg[2]
            val localEndExclusive = seg[3]

            if (index > 0) {
                out.append('\n')
                if (blankLine) out.append('\n')
            }
            if (indent) out.append(INDENT)
            val contentStart = out.length
            var localPos = localStart
            for (sourceIndex in sourceStart until sourceEnd) {
                val pos = localMap[sourceIndex]
                if (pos in localPos until localEndExclusive) {
                    localPos = pos + 1
                    map[sourceIndex] = contentStart + (pos - localStart)
                }
            }
            for (sourceIndex in sourceStart until sourceEnd) {
                val pos = localMap[sourceIndex]
                if (pos in localStart until localEndExclusive) {
                    out.append(builder[pos])
                }
            }
            map[sourceEnd] = out.length
        }

        // 未命中映射的位置按前一个有效位置向后补齐
        var previous = -1
        for (index in 0..n) {
            if (map[index] >= 0) {
                previous = map[index]
            } else if (previous >= 0) {
                map[index] = previous
            } else {
                map[0] = 0
            }
        }
        if (map[0] < 0) map[0] = 0

        val cursor = map[caretAt].coerceIn(0, out.length)
        return ParagraphFormatOutput(out.toString(), cursor)
    }

    /** 判断整理结果是否与原文一致，供界面提示「无需整理」。 */
    fun isUnchanged(source: String, output: ParagraphFormatOutput): Boolean = source == output.text
}

