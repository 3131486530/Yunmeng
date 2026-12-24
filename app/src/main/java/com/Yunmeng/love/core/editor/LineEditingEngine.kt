package com.Yunmeng.love.core.editor

/** 行级编辑结果：新正文与光标落点。 */
data class LineEditResult(val text: String, val cursor: Int)

/**
 * 行级操作：选中当前行、删除当前行、整行上移与下移。
 *
 * 所有方法都以字符偏移描述结果，不直接改动选区，由调用方在编辑事务里落地。
 * 首行与末行参与交换时自动处理换行符，保证交换后不粘连、不残留尾换行。
 */
object LineEditingEngine {

    /** 当前行的选区范围（不含换行符），当前行为空行时返回 null。 */
    fun currentLineSelection(source: CharSequence, caret: Int): IntRange? {
        if (source.isEmpty()) return null
        val index = TextLineIndex(source)
        val line = index.lineIndexOf(caret)
        val start = index.startOf(line)
        val end = index.endOf(line)
        return if (start >= end) null else start until end
    }

    /** 删除当前行，光标落到删除位置的行首。 */
    fun deleteLine(source: CharSequence, caret: Int): LineEditResult? {
        if (source.isEmpty()) return null
        val index = TextLineIndex(source)
        val line = index.lineIndexOf(caret)
        var removeStart = index.startOf(line)
        val removeEnd = index.boundsEnd(line)
        if (removeEnd >= source.length && removeStart > 0) {
            // 删的是末行且不带换行符时，连同上一行尾部换行一起去掉，避免留下空行。
            removeStart -= 1
        }
        val builder = StringBuilder(source.length)
        builder.append(source, 0, removeStart)
        builder.append(source, removeEnd, source.length)
        return LineEditResult(builder.toString(), removeStart.coerceAtMost(builder.length))
    }

    /** 当前行上移或下移一行，光标跟随原行的行内偏移。已在边界时返回 null。 */
    fun moveLine(source: CharSequence, caret: Int, up: Boolean): LineEditResult? {
        if (source.isEmpty()) return null
        val index = TextLineIndex(source)
        val line = index.lineIndexOf(caret)
        val target = if (up) line - 1 else line + 1
        if (target < 0 || target >= index.count) return null
        val first = if (line < target) line else target
        val second = if (line < target) target else line
        val blockStart = index.startOf(first)
        val caretOffset = caret - index.startOf(line)
        val secondStart = index.startOf(second)
        val secondEnd = index.endOf(second)
        val firstStart = index.startOf(first)
        val firstEnd = index.endOf(first)
        // 从 second 行尾接续，该行自身的换行符留到被搬走的 first 内容之后。
        val tailStart = index.endOf(second)
        val builder = StringBuilder(source.length)
        builder.append(source, 0, blockStart)
        builder.append(source, secondStart, secondEnd)
        // 原 first 行尾的换行串原样搬到两块之间，CRLF 也不会被改写。
        builder.append(source, firstEnd, secondStart)
        builder.append(source, firstStart, firstEnd)
        builder.append(source, tailStart, source.length)
        val moved = builder.toString()
        val movedIndex = TextLineIndex(moved)
        val cursor = (movedIndex.startOf(target) + caretOffset).coerceAtMost(moved.length)
        return LineEditResult(moved, cursor)
    }
}

