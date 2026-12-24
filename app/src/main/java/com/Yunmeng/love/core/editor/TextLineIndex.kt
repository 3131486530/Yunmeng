package com.Yunmeng.love.core.editor

/**
 * 一次扫描建立的行索引，专注模式段落扩展与行级编辑共用。
 *
 * 行号从 0 开始；[endOf] 返回行尾位置（不含换行符），[boundsEnd] 返回整行边界（含换行符）。
 * 行号与偏移越界时自动收敛，调用方不必重复做范围判断。
 */
class TextLineIndex(private val source: CharSequence) {

    private val starts: IntArray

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
    fun isBlank(line: Int): Boolean {
        val start = startOf(line)
        val end = endOf(line)
        for (index in start until end) {
            if (!isBlankChar(source[index])) return false
        }
        return true
    }

    /** 该行是否以全角或半角空格缩进开头，缩进即视为新段起点。 */
    fun hasIndent(line: Int): Boolean {
        val start = startOf(line)
        val end = endOf(line)
        return start < end && (source[start] == '\u3000' || source[start] == ' ')
    }

    /** 段首标志：空行，或以缩进开头的行。 */
    fun isParagraphBoundary(line: Int): Boolean = isBlank(line) || hasIndent(line)

    /** 最后一个有正文的行号，整章尾部只有空行时向前回退。 */
    fun lastContentLine(): Int {
        for (line in count - 1 downTo 0) {
            if (!isBlank(line)) return line
        }
        return 0
    }

    private fun isBlankChar(c: Char): Boolean = when (c) {
        ' ', '\t', '\r', '\u00A0', '\u3000', '\uFEFF' -> true
        else -> false
    }
}

