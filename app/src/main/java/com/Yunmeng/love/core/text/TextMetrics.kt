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

    private fun isCjk(char: Char): Boolean {
        val code = char.code
        return (code in 0x3040..0x30FF) ||
            (code in 0x3400..0x4DBF) ||
            (code in 0x4E00..0x9FFF) ||
            (code in 0xF900..0xFAFF) ||
            (code in 0xAC00..0xD7AF)
    }
}

