package com.Yunmeng.love.core.editor

/**
 * 成对符号的书写规则：闭符号匹配与「回车跳出」判定。
 *
 * 输入变换层与 ViewModel 的文本落地兜底需要同一套判定，放在这里共用，
 * 避免两条路径各写一份前缀判断后出现行为分叉。
 */
object EditorBracketRule {

    /** 该字符是否是某个成对符号的闭符号。 */
    fun isCloseSymbol(char: Char): Boolean =
        EditorInputSettings.BRACKET_PAIRS.containsValue(char)

    /**
     * 找出 [closeIndex] 处闭符号对应的开符号下标。
     *
     * 从右往左扫描并跳过内部已经配对的嵌套符号，因此
     * 「『「（」」」这类层层嵌套也能拿到最外层对应的那个开符号。
     */
    fun matchingOpenIndex(text: CharSequence, closeIndex: Int): Int {
        if (closeIndex !in text.indices) return -1
        val close = text[closeIndex]
        val open = EditorInputSettings.BRACKET_PAIRS.entries
            .firstOrNull { it.value == close }
            ?.key
            ?: return -1
        var depth = 0
        var index = closeIndex - 1
        while (index >= 0) {
            val char = text[index]
            if (char == close) {
                depth++
            } else if (char == open) {
                if (depth == 0) return index
                depth--
            }
            index--
        }
        return -1
    }

    /**
     * 判断 [newlineIndex] 处刚插入的换行是否该被撤掉并跳出括号。
     *
     * 命中条件：换行右侧紧挨着闭符号，左侧能找到对应开符号，且开符号到换行之间
     * 没有别的换行（同一行内）。括号里有没有内容都算命中——「（正文|）」回车
     * 一样跳到闭符号右侧；括号内容已经写成多行时不再跳出，回车仍然正常换行。
     *
     * @return 可以跳出的闭符号下标，未命中返回 -1。
     */
    fun exitCloseIndex(text: CharSequence, newlineIndex: Int): Int {
        if (newlineIndex !in text.indices) return -1
        if (text[newlineIndex] != '\n') return -1
        val closeIndex = newlineIndex + 1
        if (closeIndex >= text.length) return -1
        if (!isCloseSymbol(text[closeIndex])) return -1
        val openIndex = matchingOpenIndex(text, closeIndex)
        if (openIndex < 0) return -1
        for (index in openIndex + 1 until newlineIndex) {
            if (text[index] == '\n') return -1
        }
        return closeIndex
    }
}
