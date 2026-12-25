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

    /**
     * 记住的段落缩进：用户在哪一段写下的缩进，后面连续回车都沿用，
     * 不再依赖上一物理行是否还留着前导空白。
     */
    private var rememberedIndent: String = settings.indentUnit

    override fun TextFieldBuffer.transformInput() {
        val lengthDelta = length - originalText.length
        // 小幅编辑才做前后缀比对，长文本下避免每次按键都全量比较
        val current = if (lengthDelta in -SMALL_EDIT_LIMIT..SMALL_EDIT_LIMIT) asCharSequence() else originalText
        val delta = if (lengthDelta in -SMALL_EDIT_LIMIT..SMALL_EDIT_LIMIT) deltaOf(originalText, current) else null
        // 输入法自动补全成对符号时，光标收回两符号中间
        if (delta != null && delta.removedLength == 0 && centerCaretInPair(delta)) return
        // 本次编辑以换行结尾（含输入法替换组合区后提交的换行，inserted 可能不止一个字符）
        val newlineIndex = delta?.newlineInsertStart() ?: -1
        if (newlineIndex >= 0) {
            val caret = newlineIndex + 1
            if (settings.bracketEnterExitEnabled && exitBracketOnEnter(current, newlineIndex, caret)) return
            if (settings.smartIndentEnabled) applySmartIndent(current, newlineIndex)
            return
        }
        // 输入法不用"插入字符"的方式提交换行时，再走一次后置判定
        if (settings.bracketEnterExitEnabled && retryBracketExit()) return
        if (settings.smartIndentEnabled) retrySmartIndent()
    }

    /** 本次编辑末尾若是新插入的换行，返回该换行的下标。 */
    private fun EditorInputDelta.newlineInsertStart(): Int {
        if (removedLength != 0 || inserted.isEmpty()) return -1
        if (inserted.last() != NEWLINE_CHAR) return -1
        return start + inserted.lastIndex
    }

    /**
     * 兜底路径：部分输入法提交换行时长度变化不止一，或走了替换组合区的写法，
     * 上面按 delta 判定的分支会放过。这里以光标左侧是否出现新换行判定。
     */
    private fun TextFieldBuffer.retrySmartIndent(): Boolean {
        if (length <= originalText.length) return false
        val caret = selection.end
        if (caret <= 0 || caret > length) return false
        val newlineIndex = caret - 1
        val content = asCharSequence()
        if (content[newlineIndex] != NEWLINE_CHAR) return false
        // 换行在编辑前就存在（撤销、重做、光标移动）时不再补缩进
        if (newlineIndex < originalText.length && originalText[newlineIndex] == NEWLINE_CHAR) return false
        applySmartIndent(content, newlineIndex)
        return true
    }

    /**
     * 兜底路径：部分输入法提交换行时走的是「替换组合区」而不是「插入一个字符」，
     * 长度变化不止一，前面那条按 delta 判定的分支会直接放过。
     * 这里直接看光标左侧是不是新出现的换行，命中的同样撤掉换行并跳到闭符号右边。
     */
    private fun TextFieldBuffer.retryBracketExit(): Boolean {
        if (length < 3) return false
        val caretEnd = selection.end
        if (caretEnd < 2 || caretEnd >= length) return false
        val insertStart = caretEnd - 1
        // 换行在编辑前就存在（撤销、普通文本替换）时不动，避免把用户原有的换行吞掉
        if (insertStart < originalText.length && originalText[insertStart] == NEWLINE_CHAR) return false
        return exitBracketOnEnter(asCharSequence(), insertStart, caretEnd)
    }

    /**
     * 输入法直接打出成对符号（不是从符号栏插入）时，系统默认把光标停在闭符号右侧。
     * 这里把它收回开闭符号之间，和符号栏插入成对符号的结果保持一致。
     */
    private fun TextFieldBuffer.centerCaretInPair(delta: EditorInputDelta): Boolean {
        if (delta.inserted.length != 2) return false
        val open = delta.inserted[0]
        val close = EditorInputSettings.BRACKET_PAIRS[open] ?: return false
        if (delta.inserted[1] != close) return false
        if (!selection.collapsed) return false
        if (selection.start != delta.start + 2) return false
        selection = TextRange(delta.start + 1)
        return true
    }

    /**
     * 光标停在成对符号内部时按回车即「跳出」：把输入法刚插入的换行撤掉，
     * 光标落到闭合符号右侧，可以直接接着往下写，括号里不会留下空行。
     * 只要光标在符号内部就算命中，光标右侧隔着正文也无所谓，例如
     * 「（|）」「（正文|）」「（正文|后面还有内容）」回车后都跳到闭符号右侧。
     */
    private fun TextFieldBuffer.exitBracketOnEnter(current: CharSequence, insertStart: Int, caret: Int): Boolean {
        // 输入法已经把换行写进缓冲区，这里以缓冲区真实内容判定：
        // 光标右侧同一行内有闭符号、左侧有对应开符号即命中
        val closeIndex = EditorBracketRule.exitCloseIndex(current, insertStart)
        if (closeIndex < caret) return false
        // 撤掉这次换行，闭符号随之前移一位，光标停在它右边（即原下标处）
        replace(insertStart, caret, "")
        selection = TextRange(closeIndex)
        return true
    }

    /**
     * 换行后延续上一行缩进；上一行没有缩进时补默认缩进单位。
     *
     * 上一行有缩进就一定延续，行尾回车也照做（正文里的缩进必须落在新行行首，
     * 否则新行顶格，看起来就像缩进没生效）。
     */
    private fun TextFieldBuffer.applySmartIndent(current: CharSequence, newlineIndex: Int) {
        val caret = newlineIndex + 1
        // 上一段落（跳过段间空行）的前导空白；上一段落存在缩进时以它为准
        val paragraphIndent = paragraphIndentBefore(current, newlineIndex)
        if (paragraphIndent.isNotEmpty()) rememberedIndent = paragraphIndent
        val nextChar = current.getOrNull(caret)
        val indent = when {
            paragraphIndent.isNotEmpty() -> paragraphIndent
            // 上一段落顶格时用记住的段落缩进，保证连续回车后仍延续同一缩进
            rememberedIndent.isNotEmpty() -> rememberedIndent
            // 首行缩进已在显示层生效时不再写入空白，避免一段两份缩进
            settings.displayFirstLineIndent -> return
            // 光标后面没有内容（行尾新建段落）时也不留尾随空白
            nextChar == null || nextChar == NEWLINE_CHAR -> return
            else -> settings.indentUnit
        }
        if (indent.isEmpty()) return
        // 下一行已经带相同缩进时不重复叠加
        if (startsWithAt(current, caret, indent)) {
            rememberedIndent = indent
            return
        }
        replace(caret, caret, indent)
        selection = TextRange(caret + indent.length)
        rememberedIndent = indent
    }

    /**
     * 取 [newlineIndex] 处换行所在行（即上一行）的前导空白。
     *
     * 返回 null 表示上一行是空行；返回空串表示上一行顶格。
     */
    private fun paragraphIndentBefore(current: CharSequence, newlineIndex: Int): String {
        var end = newlineIndex
        while (end > 0) {
            var lineStart = end - 1
            while (lineStart >= 0 && current[lineStart] != NEWLINE_CHAR) lineStart--
            lineStart++
            val builder = StringBuilder()
            var index = lineStart
            while (index < end && current[index] in EditorInputSettings.INDENT_CHARS) {
                builder.append(current[index])
                index++
            }
            // 找到有实际内容的上一行，直接返回它的前导空白
            if (index < end) return builder.toString()
            // 空行没有缩进可言，继续向上找上一段落
            end = lineStart - 1
        }
        return ""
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
        const val NEWLINE_CHAR = '\n'

        /** 允许做前后缀比对的最大字符增量，超出视为整段粘贴。 */
        const val SMALL_EDIT_LIMIT = 4
    }
}
