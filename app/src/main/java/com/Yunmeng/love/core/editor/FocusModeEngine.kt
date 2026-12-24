package com.Yunmeng.love.core.editor

/** 专注模式高亮的段落范围，坐标为源文本偏移，[endExclusive] 不含末尾换行符。 */
data class ParagraphRange(val start: Int, val endExclusive: Int) {

    val isEmpty: Boolean get() = endExclusive <= start

    fun contains(offset: Int): Boolean = offset >= start && offset < endExclusive
}

/**
 * 专注模式段落计算：以光标所在段落为高亮范围，段与段之间用空行或首行缩进分界。
 *
 * 全部逻辑只产出源文本坐标，不涉及显示层的空行标记，淡化由显示层按颜色完成。
 */
object FocusModeEngine {

    /** 非当前段落的文字透明度，越低淡化越强。 */
    const val DIM_ALPHA = 0.3f

    /**
     * 计算光标所在段落范围。
     *
     * 约束与退化规则：
     * - 未开启专注模式或正文为空时返回 null，显示层不做任何淡化；
     * - 光标停在段间空行时，先向下锚定到下一段正文，到底则向上回退；
     * - 全文识别不到任何段首标志时退化为只高亮光标所在行；
     * - 段落从首行一直覆盖到末尾正文行时同样退化为只高亮光标行，避免整章无淡化。
     */
    fun computeParagraphRange(source: CharSequence, caret: Int, enabled: Boolean): ParagraphRange? {
        if (!enabled || source.isEmpty()) return null
        val index = TextLineIndex(source)
        val anchor = anchorLine(index, index.lineIndexOf(caret))
        if (!hasParagraphBoundary(index)) return lineRange(index, anchor)
        var start = anchor
        // 向上扩展到段首即止：上一行是空行或缩进行时，当前行本来就是段首，
        // 不能把作为分界的空行算进高亮范围。
        while (start > 0 && !index.isParagraphBoundary(start - 1)) {
            start--
        }
        var end = anchor
        while (end + 1 < index.count && !index.isParagraphBoundary(end + 1)) {
            end++
        }
        val lastContent = index.lastContentLine()
        if (start == 0 && end >= lastContent && end > start) {
            return lineRange(index, anchor)
        }
        return ParagraphRange(index.startOf(start), index.endOf(end))
    }

    private fun lineRange(index: TextLineIndex, line: Int): ParagraphRange =
        ParagraphRange(index.startOf(line), index.endOf(line))

    private fun hasParagraphBoundary(index: TextLineIndex): Boolean {
        for (line in 1 until index.count) {
            if (index.isParagraphBoundary(line)) return true
        }
        return false
    }

    /** 光标停在空行时向下锚定到相邻正文段，已经到末尾则向上回退。 */
    private fun anchorLine(index: TextLineIndex, line: Int): Int {
        if (!index.isBlank(line)) return line
        var probe = line
        while (probe + 1 < index.count && index.isBlank(probe + 1)) {
            probe++
        }
        if (probe + 1 < index.count) return probe + 1
        var back = line
        while (back > 0 && index.isBlank(back)) {
            back--
        }
        return back
    }
}

