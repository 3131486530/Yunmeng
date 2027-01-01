package com.Yunmeng.love.core.text

/**
 * 字数统计：中日韩表意文字按字计，拉丁字母与数字按连续词计，标点与空白不计。
 * 与旧版 Flutter 项目的字数口径保持一致，避免迁移后统计跳变。
 */
object TextMetrics {

    fun countWords(text: String): Int {
        if (text.isEmpty()) return 0
        var count = 0
        var insideToken = false
        for (char in text) {
            when {
                isCjk(char) -> {
                    count += 1
                    insideToken = false
                }
                char.isLetterOrDigit() -> {
                    if (!insideToken) {
                        count += 1
                        insideToken = true
                    }
                }
                else -> insideToken = false
            }
        }
        return count
    }

    /**
     * 两个字符连在一起是否仍算同一个词。
     *
     * 正文按块存放后，一个拉丁词可能正好被块边界切开；整章字数用块字数累加时，
     * 用这个判断把跨块重复计入的词扣掉，口径与整篇扫描保持一致。
     */
    fun continuesToken(left: Char, right: Char): Boolean =
        !isCjk(left) && !isCjk(right) && left.isLetterOrDigit() && right.isLetterOrDigit()

    /**
     * 改动窗口对字数的净影响。
     *
     * 逐键路径原来每敲一个字就把整块正文重扫一遍数词。改动窗口以外的正文没变，
     * 跨出窗口的词只要各借一个上下文字符就够，因此净增量恰好是
     * 「左邻字 + 新内容 + 右邻字」与「左邻字 + 旧内容 + 右邻字」两组计数的差，
     * 每键只数改动的那一两个字。
     */
    fun wordDelta(before: CharSequence, start: Int, removedLength: Int, inserted: CharSequence): Int {
        val left = if (start > 0) before[start - 1] else EMPTY_CONTEXT
        val rightIndex = start + removedLength
        val right = if (rightIndex < before.length) before[rightIndex] else EMPTY_CONTEXT
        val oldPart = countWithContext(left, before, start, removedLength, right)
        val newPart = countWithContext(left, inserted, 0, inserted.length, right)
        return newPart - oldPart
    }

    /** 计数窗口：左邻字 + [from, from + length) 这一段 + 右邻字。 */
    private fun countWithContext(
        left: Char,
        segment: CharSequence,
        from: Int,
        length: Int,
        right: Char,
    ): Int {
        var count = 0
        var insideToken = false

        fun feed(char: Char) {
            when {
                isCjk(char) -> {
                    count += 1
                    insideToken = false
                }

                char.isLetterOrDigit() -> {
                    if (!insideToken) {
                        count += 1
                        insideToken = true
                    }
                }

                else -> insideToken = false
            }
        }

        feed(left)
        for (index in from until from + length) feed(segment[index])
        feed(right)
        return count
    }

    private fun isCjk(char: Char): Boolean {
        val code = char.code
        return (code in 0x3040..0x30FF) ||
            (code in 0x3400..0x4DBF) ||
            (code in 0x4E00..0x9FFF) ||
            (code in 0xF900..0xFAFF) ||
            (code in 0xAC00..0xD7AF)
    }

    /** 计数窗口两侧没有字符时用的占位：既不是字母数字也不是 CJK，等于「没有上下文」。 */
    private const val EMPTY_CONTEXT = '\u0000'
}

