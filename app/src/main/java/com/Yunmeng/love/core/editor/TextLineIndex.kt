package com.Yunmeng.love.core.editor

/**
 * 一次扫描建立的行索引，专注模式段落扩展与行级编辑共用。
 *
 * 行号从 0 开始；[endOf] 返回行尾位置（不含换行符），[boundsEnd] 返回整行边界（含换行符）。
 * 行号与偏移越界时自动收敛，调用方不必重复做范围判断。
 */
class TextLineIndex(private val source: CharSequence) {

    private val starts: IntArray

    /** 每行是否没有任何可见字符，构造时一次算清。 */
    private val blanks: BooleanArray

    /** 除首行以外是否出现过段首标志，专注模式据此决定要不要退化。 */
    private val boundaryFound: Boolean

    /** 最后一个非空行行号。 */
    private val lastContent: Int

    /** 行数，至少为 1（空文本视为一个空行）。 */
    val count: Int

    init {
        var lines = 1
        for (index in source.indices) {
            if (source[index] == '\n') lines++
        }
        count = lines
        starts = IntArray(lines)
        var cursor = 1
        for (index in source.indices) {
            if (source[index] == '\n') {
                starts[cursor] = index + 1
                cursor++
            }
        }
        // 行属性与建索引在一次构造里算完。专注模式每按一次键都要问「全文有没有段首标志」
        // 和「最后一个正文行是哪行」，原来这两问各自再扫一遍全文，加上建索引一共三遍；
        // 现在一次扫清，之后全部是 O(1) 查询，长篇章节里省下的就是每键的固定开销。
        blanks = BooleanArray(lines)
        var foundBoundary = false
        var contentLine = 0
        for (line in 0 until lines) {
            val start = starts[line]
            val end = if (line + 1 < lines) starts[line + 1] - 1 else source.length
            var blank = true
            for (index in start until end) {
                if (!isBlankChar(source[index])) {
                    blank = false
                    break
                }
            }
            blanks[line] = blank
            val indented = start < end && (source[start] == '\u3000' || source[start] == ' ')
            if (line >= 1 && (blank || indented)) foundBoundary = true
            if (!blank) contentLine = line
        }
        boundaryFound = foundBoundary
        lastContent = contentLine
    }

    fun startOf(line: Int): Int = starts[line.coerceIn(0, count - 1)]

    /** 行尾位置，不含换行符。 */
    fun endOf(line: Int): Int {
        val clamped = line.coerceIn(0, count - 1)
        return if (clamped + 1 < count) starts[clamped + 1] - 1 else source.length
    }

    /** 整行边界，含行尾换行符。 */
    fun boundsEnd(line: Int): Int {
        val clamped = line.coerceIn(0, count - 1)
        return if (clamped + 1 < count) starts[clamped + 1] else source.length
    }

    /** 字符偏移所在的行号，二分查找。 */
    fun lineIndexOf(offset: Int): Int {
        val target = offset.coerceIn(0, source.length)
        var low = 0
        var high = count - 1
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (starts[middle] <= target) {
                low = middle
            } else {
                high = middle - 1
            }
        }
        return low
    }

    /** 该行是否没有任何可见字符。 */
    fun isBlank(line: Int): Boolean = blanks[line.coerceIn(0, count - 1)]

    /** 该行是否以全角或半角空格缩进开头，缩进即视为新段起点。 */
    fun hasIndent(line: Int): Boolean {
        val start = startOf(line)
        val end = endOf(line)
        return start < end && (source[start] == '\u3000' || source[start] == ' ')
    }

    /** 段首标志：空行，或以缩进开头的行。 */
    fun isParagraphBoundary(line: Int): Boolean = isBlank(line) || hasIndent(line)

    /** 除首行以外是否存在段首标志，O(1) 查询，结果在构造时算好。 */
    fun hasParagraphBoundary(): Boolean = boundaryFound

    /** 最后一个有正文的行号，整章尾部只有空行时向前回退。O(1) 查询。 */
    fun lastContentLine(): Int = lastContent

    private fun isBlankChar(c: Char): Boolean = when (c) {
        ' ', '\t', '\r', '\u00A0', '\u3000', '\uFEFF' -> true
        else -> false
    }
}

