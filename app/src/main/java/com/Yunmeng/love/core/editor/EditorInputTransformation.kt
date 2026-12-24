package com.Yunmeng.love.core.editor

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.text.TextRange

/** 一次编辑造成的文本差异，只在插入单个字符（换行）时才会构造。 */
private data class EditorInputDelta(
    /** 变更起点，即插入位置。 */
    val start: Int,
    /** 被替换掉的字符数。 */
    val removedLength: Int,
    /** 新插入的文本。 */
    val inserted: String,
)

/**
 * 写作台输入内核：把智能缩进与成对符号回车跳出合并成一条 InputTransformation 链。
 *
 * 之所以放在 InputTransformation 而不是监听文本变化后重建字符串，是因为这一层
 * 可以直接操作 TextFieldBuffer 与选区，宿主 TextFieldState 的撤销栈、光标、
 * 输入法组合状态都由框架继续托管，不会出现二次写入导致的撤销断层。
 */
class EditorInputTransformation(
    private val settings: EditorInputSettings = EditorInputSettings(),
) : InputTransformation {

    override fun TextFieldBuffer.transformInput() {
        // 只处理"插入一个字符"的编辑，粘贴与删除交给框架原生逻辑
        if (length != originalText.length + 1) return
        val current = asCharSequence()
        val delta = deltaOf(originalText, current) ?: return
        if (delta.removedLength != 0 || delta.inserted != NEWLINE) return

        val caret = delta.start + 1
        if (settings.bracketEnterExitEnabled && exitBracketOnEnter(current, delta.start, caret)) return
        if (settings.smartIndentEnabled) applySmartIndent(current, caret)
    }

    /**
     * 光标夹在成对符号之间时按换行，不再插入空行，而是把闭合符号留在下一行。
     * 例如「（|）」变成「（」换行「空行」换行「）」，光标停在空行。
     */
    private fun TextFieldBuffer.exitBracketOnEnter(current: CharSequence, insertStart: Int, caret: Int): Boolean {
        // 输入法已经写入换行，这里以缓冲区真实内容为准：光标前一字符是换行，
        // 再前一个字符是成对符号的开符号，且光标处正是它的闭符号，才算「双符号之间回车」。
        if (caret <= 1 || caret > length) return false
        if (charAt(caret - 1) != NEWLINE_CHAR) return false
        val openChar = charAt(caret - 2)
        val expected = EditorInputSettings.BRACKET_PAIRS[openChar] ?: return false
        if (caret >= length) return false
        if (charAt(caret) != expected) return false
        // 已经在空行里再次回车时不再重复处理，避免连续插入空行
        if (caret >= 3 && charAt(caret - 3) == NEWLINE_CHAR) return false
        replace(caret, caret, NEWLINE)
        selection = TextRange(caret + 1)
        return true
    }

    /**
     * 换行后延续上一行缩进；上一行没有缩进时补默认缩进单位。
     * 新建空行（光标后就是行尾）保持干净，不写入尾随空白。
     */
    private fun TextFieldBuffer.applySmartIndent(current: CharSequence, caret: Int) {
        val nextChar = current.getOrNull(caret)
        if (nextChar == null || nextChar == NEWLINE_CHAR) return
        val previousIndent = indentBefore(current, caret) ?: return
        val indent = previousIndent.ifEmpty { settings.indentUnit }
        if (indent.isEmpty()) return
        // 下一行已经带相同缩进时不重复叠加
        if (startsWithAt(current, caret, indent)) return
        replace(caret, caret, indent)
        selection = TextRange(caret + indent.length)
    }

    /** 取插入位置所在行之前那一行的前导空白，返回 null 表示上一行是空行。 */
    private fun indentBefore(current: CharSequence, caret: Int): String? {
        var lineStart = caret - 1
        while (lineStart >= 0 && current[lineStart] != NEWLINE_CHAR) lineStart--
        lineStart++
        val builder = StringBuilder()
        var index = lineStart
        while (index < caret && current[index] in EditorInputSettings.INDENT_CHARS) {
            builder.append(current[index])
            index++
        }
        if (index >= caret) return null
        return builder.toString()
    }

    /** 判断 [start] 起是否正好是 [target]。 */
    private fun startsWithAt(current: CharSequence, start: Int, target: String): Boolean {
        if (start + target.length > current.length) return false
        for (offset in target.indices) {
            if (current[start + offset] != target[offset]) return false
        }
        return true
    }

    /** 用公共前后缀定位本次编辑区间，只在长度相差一时调用。 */
    private fun deltaOf(original: CharSequence, current: CharSequence): EditorInputDelta? {
        val limit = minOf(original.length, current.length)
        var prefix = 0
        while (prefix < limit && original[prefix] == current[prefix]) prefix++
        var suffix = 0
        val maxSuffix = limit - prefix
        while (suffix < maxSuffix &&
            original[original.length - 1 - suffix] == current[current.length - 1 - suffix]
        ) {
            suffix++
        }
        val removed = original.length - prefix - suffix
        val insertedLength = current.length - prefix - suffix
        if (insertedLength < 0 || removed < 0) return null
        return EditorInputDelta(
            start = prefix,
            removedLength = removed,
            inserted = current.substring(prefix, prefix + insertedLength),
        )
    }

    private companion object {
        const val NEWLINE = "\n"
        const val NEWLINE_CHAR = '\n'
    }
}
