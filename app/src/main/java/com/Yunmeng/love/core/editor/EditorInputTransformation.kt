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
     * 正文区的触摸信号，由编辑器视图在指针事件到来时上报。
     *
     * 用来区分「光标被移到段落起点」和「在段落起点按了退格」：这两种编辑对正文的改动完全一样
     * （缩进是显示层插入的字符，删掉它正文零变化），只看缓冲区分不出来。
     * 点击、长按、拖动选词都先有手指按在正文上，退格没有——靠这一点区分，
     * 点击段首才不会把这一段并到上一段去，而点完句首第一次按退格就能照常并段。
     */
    val touchSignal: EditorTouchSignal = EditorTouchSignal()

    /**
     * 段首退格判定的临时观测口：每命中一次零变化编辑就报一行「光标、时间差、是否判成落位」。
     *
     * 5.5.57、5.5.58 两次都靠推测时间窗，真机仍要按两次，直接量一次真实时间差比再猜一次快。
     * 只写文件、不改任何行为，确认手感后即摘掉。
     */
    var mergeProbe: ((String) -> Unit)? = null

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
        // 段首退格：把这一段并回上一段末尾，光标落到上一段正文末尾。
        // 两种形态分别处理：正文净少一个字符且原文被删位是换行（框架删到了正文）；
        // 正文零变化但光标停在段落起点（框架删掉的是显示层缩进）。
        // 点击正文移动光标时正文长度不变、且手指刚碰过正文，与退格不同形，
        // 所以点缩进区/点段首不会再误删上一段。
        if (delta != null && mergeIntoPreviousParagraph(delta, lengthDelta)) return
    }

    /**
     * 段首退格：把这一段并回上一段末尾，光标落到上一段正文末尾，不要停在空行上。
     *
     * 判据用「净少一个字符 + 原文被删位是换行」，不能用「delta 恰好删掉一个字符」：
     * 删掉换行后，前后缀比对会把剩下的相邻字符算成「删两个、插一个」
     * （例如「第一段\n第二段」删掉换行，delta 变成 removedLength=2、insertedLength=1）。
     * 正文零变化（删掉的是显示层缩进）时不算 delta，改走「正文零变化 + 光标停在段落起点
     * + 手指刚没碰过正文」兜底。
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
     *
     * 点击段首与段首退格对正文的改动一样，只能靠手指有没有碰过正文来区分：
     * 点击、长按、拖动选词都先有触摸，退格没有。见 [EditorTouchSignal]。
     */
    private fun TextFieldBuffer.mergeIntoPreviousParagraph(
        delta: EditorInputDelta,
        lengthDelta: Int,
    ): Boolean {
        if (!settings.paragraphStartBackspaceEnabled) return false
        if (!selection.collapsed) return false
        if (lengthDelta == -1) {
            if (delta.start <= 0 || delta.start >= originalText.length) return false
            // 被删掉的那一位在原文里必须是换行，否则只是段中的普通删字，不许并段
            if (originalText[delta.start] != NEWLINE_CHAR) return false
            mergeToPreviousParagraphEnd(delta.start, alreadyRemovedOne = true)
            return true
        }
        // 缩进与空行都只是显示层插入的字符，正文里并不存在。光标停在段落起点时，
        // 退格删掉的是插入出来的缩进，换算回正文是「删掉零个字符」，结果按了退格什么也没发生。
        // 这里补一条兜底：这次编辑对正文没有任何改动（delta 为空）、光标停在段落起点
        // （左侧是换行），才按段首退格处理，把左侧换行删掉、光标落到上一段正文末尾。
        // 只有一种零变化编辑要放过：手指刚碰过正文（点击、长按、拖动选词），
        // 那是光标落位而不是退格。少了这一条，点一下别的段落句首就会把这一段并到上一段末尾
        // （5.5.56 用户实测报的），而且同一句首连点两次也照样并段（5.5.57 的已知边界）。
        // 判据用触摸信号而不是「光标是否原地未动」：点击触发几次编辑、带哪个光标由框架与输入法
        // 决定，同一位置连点两次时光标本就没动，光标记录分不出来；手指碰没碰过正文则是确定事实。
        // 不再要求「左侧换行不止一个」：中间段落只留一个换行时同样要并段，
        // 原来那条限制正是「只有最后一段能并、其他段落并不过去」的原因之一。
        // 段中普通删字、选中删除、输入法组合替换都不会得到空 delta，因此不会被误判成并段。
        if (lengthDelta != 0) return false
        if (delta.removedLength != 0 || delta.inserted.isNotEmpty()) return false
        val caret = selection.start
        val current = asCharSequence()
        if (caret <= 0) return false
        // 段落起点可以在正文末尾（回车后还没输入的段落），因此不要求 caret 小于正文长度
        if (current[caret - 1] != NEWLINE_CHAR) return false
        val elapsedSinceTouch = touchSignal.elapsedSinceTouchMillis()
        val caretPlacement = elapsedSinceTouch in 0L..TOUCH_GUARD_MILLIS
        mergeProbe?.invoke(
            "caret=$caret len=$length elapsedMs=$elapsedSinceTouch caretPlacement=$caretPlacement",
        )
        if (caretPlacement) return false
        mergeToPreviousParagraphEnd(caret, alreadyRemovedOne = false)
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

        /**
         * 手指离开正文后多久内的零变化编辑仍算「光标落位」而不是退格。
         *
         * 点击带来的光标落位编辑由框架在抬手那一帧同步发出，离开触摸只有几毫秒；
         * 人抬手后再去按键盘退格，中间隔着一次按键行程，一百毫秒起步。
         * 5.5.58 取 150ms，等于把用户紧接着按下的第一次退格也划进「刚碰过正文」，
         * 真机上表现为点完句首要按两次删除才并段——窗口必须贴着抬手那几帧取。
         */
        const val TOUCH_GUARD_MILLIS = 60L
    }
}
