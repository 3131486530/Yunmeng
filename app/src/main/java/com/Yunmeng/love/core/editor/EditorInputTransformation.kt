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
    /** 被替换掉的原文，逐键路径上通常是空串或一两个字，用来记交接票据。 */
    val removedText: String,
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
    /**
     * 本次编辑的交接票据：块模型提交时按它直接定位改动区间。
     *
     * 这里本来就把框架记录的变更区间读出来了，块模型那一侧没必要再把整块正文
     * 做一遍最长公共前后缀去重新找同一个位置。
     */
    private val tickets: EditorEditTicket = EditorEditTicket(),
) : InputTransformation {

    override fun TextFieldBuffer.transformInput() {
        val lengthDelta = length - originalText.length
        // 小幅编辑才需要定位改动区间；整段粘贴这类大改动不做任何比对
        val smallEdit = lengthDelta in -SMALL_EDIT_LIMIT..SMALL_EDIT_LIMIT
        val current = if (smallEdit) asCharSequence() else originalText
        // 先读框架记录的变更区间，拿不到单段结果（组合区替换、一次换入多段）才退回整块前后缀比对
        val delta = if (smallEdit) singleChangeDelta() ?: deltaOf(originalText, current) else null
        // 票据先作废、算出来就补记：下面几条分支里有的是「只挪光标」（票据仍然有效），
        // 有的是「同一次输入里又改了一遍缓冲」（票据必须作废），逐条走下来才不会交错
        tickets.invalidate()
        noteTicket(delta)
        // 输入法自动补全成对符号时，光标收回两符号中间（这里只动选区，正文没变，票据照旧可用）
        if (delta != null && delta.removedLength == 0 && centerCaretInPair(delta)) return
        // 本次编辑以换行结尾（含输入法替换组合区后提交的换行，inserted 可能不止一个字符）
        val newlineIndex = delta?.newlineInsertStart() ?: -1
        if (newlineIndex >= 0) {
            val caret = newlineIndex + 1
            if (settings.bracketEnterExitEnabled) {
                // 括号跳出会在缓冲里再改一次（撤掉刚插入的换行），真跳出了这次编辑就不止一段
                tickets.invalidate()
                if (exitBracketOnEnter(current, newlineIndex, caret)) return
                noteTicket(delta)
            }
            // 段落缩进完全由显示层渲染，正文里不写任何空白字符，
            // 回车后自然就是缩进后的段落，缩进也删不掉、不计入字数
            return
        }
        // 输入法不用"插入字符"的方式提交换行时，再走一次后置判定。
        //
        // 这一步只在「这次编辑可能刚落了一个换行」时才有意义：兜底判定看的是「光标左侧那位
        // 在原文里不是换行、在缓冲里是换行」，而拿得到单段改动区间时，光标左侧刚落的那个字
        // 就是本次 inserted 里的字——只要这次 inserted 不以换行结尾，那里就不可能是新换行，
        // 兜底必然空手而归。逐键写作里九成以上的按键都是「插入一个普通字」，原来每个字都要
        // 先作废票据、再进一次兜底函数：函数里还要读光标、比原文，命中之后还要向右找闭符号、
        // 向左找配对的开符号（整行扫描）。5.13.171 起先判这一道，纯插入与纯删除的按键
        // 一步都不往兜底里走；票据保持开头那次记录，正文没有被改过，票据仍然有效。
        //
        // 仍要兜底的两种形态：拿不到单段区间（组合区替换、一次换入多段），以及
        // 「替换掉了组合区、末尾是换行」（`removedLength != 0` 时 newlineInsertStart 不认它）。
        val newlineMayHaveLanded = delta == null ||
            (delta.removedLength != 0 &&
                delta.inserted.isNotEmpty() &&
                delta.inserted.last() == NEWLINE_CHAR)
        if (newlineMayHaveLanded && settings.bracketEnterExitEnabled) {
            tickets.invalidate()
            if (retryBracketExit()) return
            noteTicket(delta)
        }
        // 段首退格：把这一段并回上一段末尾，光标落到上一段正文末尾。
        // 只认「正文净少一个字符且原文被删位是换行」这一种形态，即框架真的删到了正文换行。
        if (delta != null) {
            tickets.invalidate()
            if (mergeIntoPreviousParagraph(delta, lengthDelta)) return
            noteTicket(delta)
        }
    }

    /** 把这次编辑的区间记成票据；改动量大到不进按键路径时只作废，不留文本。 */
    private fun TextFieldBuffer.noteTicket(delta: EditorInputDelta?) {
        if (delta == null) {
            tickets.invalidate()
            return
        }
        tickets.record(
            start = delta.start,
            removedText = delta.removedText,
            insertedText = delta.inserted,
            bufferLength = length,
        )
    }

    /**
     * 段首退格：把这一段并回上一段末尾，光标落到上一段正文末尾，不要停在空行上。
     *
     * 判据用「净少一个字符 + 原文被删位是换行」，不能用「delta 恰好删掉一个字符」：
     * 删掉换行后，前后缀比对会把剩下的相邻字符算成「删两个、插一个」
     * （例如「第一段\n第二段」删掉换行，delta 变成 removedLength=2、insertedLength=1）。
     * 5.5.60 起不再有「正文零变化」的兜底分支：缩进是显示层插入的字符，删它正文零变化，
     * 与「点击把光标移到段落起点」在缓冲区里完全同形。5.5.57 用光标记录、5.5.58/5.5.59
     * 用触摸时间窗去区分，都只是把「点击误并段」换成了「点完句首第一次退格被吞」，
     * 且时间窗本身就是不可靠的旁证，因此整体删除。代价是：在段首缩进区按退格要按几次
     * （每次只删掉一个显示层缩进字符）才会走到真正的换行并触发并段，这一段保留为已知行为。
     *
     * 落点不依赖「光标停在删除点」：把中间那一段整个删空后，正文里会留下两个相邻换行，
     * deltaOf 的公共前缀会落到后一个换行上，而框架给出的光标可能停在删除点前一位。
     *
     * 并段必须真的把中间那些换行一起删掉：这次退格框架只删掉了其中**一个**换行，
     * 剩下的换行还留在正文里，段落就仍然是两段。5.5.53 只把光标挪到换行左侧，
     * 正文里那个换行没删，看起来就是「删不到上一段的末尾」——段落还是分开的，
     * 光标也回不到上一段正文后面。这里改成把删除点附近残留的换行清理掉、只留一个分隔换行，
     * 段与段真正并起来，光标落在上一段正文末尾；留下的那一个换行保证上一段之后还有下一段，
     * 不会把上一段与下一段直接连成一段。
     */
    private fun TextFieldBuffer.mergeIntoPreviousParagraph(
        delta: EditorInputDelta,
        lengthDelta: Int,
    ): Boolean {
        if (!settings.paragraphStartBackspaceEnabled) return false
        if (!selection.collapsed) return false
        // 只认真实删到正文换行的退格；正文零变化（删的是显示层缩进，或只是点击移动光标）
        // 一律放过，不做任何补偿，以免把点击段首当成退格
        if (lengthDelta != -1) return false
        if (delta.start <= 0 || delta.start >= originalText.length) return false
        // 被删掉的那一位在原文里必须是换行，否则只是段中的普通删字，不许并段
        if (originalText[delta.start] != NEWLINE_CHAR) return false
        mergeToPreviousParagraphEnd(delta.start, alreadyRemovedOne = true)
        return true
    }

    /**
     * 段首退格的正文收尾：删掉段落之间的多余换行，让段与段真正并起来，光标落到上一段正文末尾。
     *
     * 只删换行、不删正文，并段不会吞掉任何一个字。但**不能把左侧连续换行全删光**：
     * 段与段之间至少要留一个换行当分隔。三个段落「1」「2」「3」各自上方都显示空一行时，
     * 把中间那段删空会得到正文 `1\n\n3`；此时在段 2 的段落起点退格，框架已经吃掉一个换行，
     * 若再把剩下的那个也删掉就变成 `13`——段落 1 与段落 3 直接连成一段，段落 3 上方的
     * 空一行跟着消失。正确结果是 `1\n3`：段落 1 与段落 3 仍是两段，显示层继续给段落 3
     * 补上自动空一行，光标停在段落 1 正文末尾（`段落1 + 光标 + 空一行 + 段落3`）。
     *
     * @param position 段落起点，光标应落在它左侧那串换行的更左侧（即上一段正文末尾）。
     * @param alreadyRemovedOne 这次编辑框架是否已经删掉了其中一个换行：已经删掉时只清理
     *   多余的残留换行（保留一个分隔），否则按「留一个分隔、末尾空段落整段消失」处理。
     */
    private fun TextFieldBuffer.mergeToPreviousParagraphEnd(position: Int, alreadyRemovedOne: Boolean) {
        val text = asCharSequence()
        // 光标所在段落是否为空段：空段的两个换行把这一串换行连成一条
        val paragraphEmpty = position >= length || text[position] == NEWLINE_CHAR
        var start = position
        while (start > 0 && text[start - 1] == NEWLINE_CHAR) start--
        var end = position
        if (paragraphEmpty) {
            while (end < length && text[end] == NEWLINE_CHAR) end++
        }
        val runLength = end - start
        if (runLength <= 0) {
            // 左侧没有换行：框架已经把两段并成一段，光标落在删除点即可
            selection = TextRange(position)
            return
        }
        val removeCount = when {
            // 框架已吃掉一个换行：只清理多余残留，始终保留一个分隔换行
            alreadyRemovedOne -> runLength - 1
            // 光标在正文末尾的空段落里：这个空段落整段消失，后面的换行一并删掉
            paragraphEmpty && end >= length -> runLength
            // 段落起点退格：删掉多余的换行，保留一个分隔换行
            else -> maxOf(1, runLength - 1)
        }
        if (removeCount > 0) replace(end - removeCount, end, "")
        selection = TextRange(start)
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

    /**
     * 直接读框架记下的这一次变更区间，不再比对正文。
     *
     * 原来每按一个键都要把整块正文做一遍最长公共前后缀：块长 128 时一次按键就是上百次
     * 字符比较，块越长越慢；而这一次编辑究竟改了哪一段，输入内核本来就记在
     * [TextFieldBuffer.changes] 里。只有一段变更时直接取它的新旧区间，逐键就剩几次整数运算。
     * 多段变更（输入法替换组合区、剪贴板一次换入多段）仍走 [deltaOf] 兜底，
     * 那条路本来只在少数按键上出现。
     *
     * 起点用框架记录的真实编辑位置：等长替换、相邻重复字符处插入时，前后缀比对给出的
     * 起点会偏向右边的等价位置，两者产出的正文完全一致，框架这个更贴近实际按键位置。
     */
    private fun TextFieldBuffer.singleChangeDelta(): EditorInputDelta? {
        val changeList = changes
        if (changeList.changeCount != 1) return null
        val replaced = changeList.getOriginalRange(0)
        val insertedRange = changeList.getRange(0)
        val removedLength = replaced.end - replaced.start
        val insertedLength = insertedRange.end - insertedRange.start
        if (removedLength < 0 || insertedLength < 0) return null
        if (removedLength == 0 && insertedLength == 0) return null
        val source = asCharSequence()
        val inserted = if (insertedLength <= 0) {
            ""
        } else {
            // 逐键插入常常只有一个字：定长数组一次拷完，不走 buildString 那层可变缓冲
            val chars = CharArray(insertedLength)
            var copied = 0
            while (copied < insertedLength) {
                chars[copied] = source[insertedRange.start + copied]
                copied++
            }
            String(chars)
        }
        // 换成同样的字（正文没变）不算一次编辑，与前后缀比对的结论保持一致
        if (removedLength > 0 && removedLength == insertedLength) {
            val before = originalText
            var same = true
            var index = 0
            while (index < removedLength) {
                if (before[replaced.start + index] != inserted[index]) {
                    same = false
                    break
                }
                index++
            }
            if (same) return null
        }
        return EditorInputDelta(
            start = replaced.start,
            removedLength = removedLength,
            inserted = inserted,
            // 删字与选字替换才需要这段原文；纯插入时留空串，逐键主路径不为它分配
            removedText = if (removedLength <= 0) "" else textOf(originalText, replaced.start, removedLength),
        )
    }

    /** 取出原文里的一小段（票据只覆盖几个字符），定长数组一次拷完。 */
    private fun textOf(source: CharSequence, offset: Int, length: Int): String {
        val chars = CharArray(length)
        var copied = 0
        while (copied < length) {
            chars[copied] = source[offset + copied]
            copied++
        }
        return String(chars)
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
            // 兜底路径本来就少走，这段原文直接截取，票据那边超长会自己作废
            removedText = if (removed <= 0) "" else textOf(original, prefix, removed),
        )
    }

    private companion object {
        const val NEWLINE_CHAR = '\n'

        /** 允许做前后缀比对的最大字符增量，超出视为整段粘贴。 */
        const val SMALL_EDIT_LIMIT = 4
    }
}
