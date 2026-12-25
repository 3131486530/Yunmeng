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
     * 只要光标落在成对符号内部就算命中，不要求光标紧贴闭符号：从换行右侧同一行内
     * 往后找最近的闭符号，光标与它之间隔着正文也不影响；再从该闭符号向左按嵌套
     * 深度找到对应开符号，开符号位于光标左侧即可。因此「（|）」「（正文|）」
     * 「（正文|后面还有内容）」回车都跳到闭符号右侧，而括号内容已经写成多行
     * （闭符号落在下一行）时不再跳出，回车仍然正常换行。
     *
     * @return 可以跳出的闭符号下标，未命中返回 -1。
     */
    fun exitCloseIndex(text: CharSequence, newlineIndex: Int): Int {
        if (newlineIndex !in text.indices) return -1
        if (text[newlineIndex] != '\n') return -1
        var closeIndex = newlineIndex + 1
        while (closeIndex < text.length) {
            val char = text[closeIndex]
            if (char == '\n') return -1
            if (isCloseSymbol(char)) break
            closeIndex++
        }
        if (closeIndex >= text.length) return -1
        val openIndex = matchingOpenIndex(text, closeIndex)
        if (openIndex < 0 || openIndex >= newlineIndex) return -1
        return closeIndex
    }
}
