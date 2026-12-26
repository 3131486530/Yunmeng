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
            // 段落缩进完全由显示层渲染，正文里不写任何空白字符，
            // 回车后自然就是缩进后的段落，缩进也删不掉、不计入字数
            return
        }
        // 输入法不用"插入字符"的方式提交换行时，再走一次后置判定
        if (settings.bracketEnterExitEnabled && retryBracketExit()) return
        // 段首退格：光标停在段落开头时，一次退格并到上一段末尾
        if (settings.paragraphStartBackspaceEnabled && mergeIntoPreviousParagraph()) return
    }

    /**
     * 段首退格并段。
     *
     * 段首缩进是显示层插入的，不占正文坐标，光标停在段首按退格时框架删不到任何字符
     * （缩进删不掉，字也没少），表现成「退格没反应」。这里补一条编辑规则：
     * 光标位于段落开头、上一段存在时，删掉上一段末尾的换行，光标落到上一段末尾，
     * 与常见写作软件里删段落标记的直觉一致。
     */
    private fun TextFieldBuffer.mergeIntoPreviousParagraph(): Boolean {
        // 只有「这次编辑没改动正文」才是退格被缩进吞掉的情形；正常输入与替换都会改变内容
        if (length != originalText.length) return false
        if (!asCharSequence().contentEquals(originalText)) return false
        if (!selection.collapsed) return false
        val caret = selection.start
        if (caret <= 0 || caret > length) return false
        // 光标左侧是换行，说明这段就是段落开头；左边还有上一段，才做并段
        if (originalText[caret - 1] != NEWLINE_CHAR) return false
        replace(caret - 1, caret, "")
        selection = TextRange(caret - 1)
        return true
    }

    /** 本次编辑末尾若是新插入的换行，返回该换行的下标。 */
    private fun EditorInputDelta.newlineInsertStart(): Int {
        if (removedLength != 0 || inserted.isEmpty()) return -1
        if (inserted.last() != NEWLINE_CHAR) return -1
        return start + inserted.lastIndex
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
