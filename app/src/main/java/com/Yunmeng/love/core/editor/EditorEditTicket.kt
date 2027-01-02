package com.Yunmeng.love.core.editor

/**
 * 一次按键编辑的交接票据：输入内核算出的改动区间，直接交给块模型那一侧使用。
 *
 * 输入内核在 [EditorInputTransformation.transformInput] 里本来就把这次编辑的
 * 新旧区间读出来了（框架的变更列表），但块模型的提交是另一条链路（快照流）。
 * 两条链路各自为这一次按键再定位一遍改动点：块模型那边是把整块正文做一次
 * 最长公共前后缀，块长 128 就是一个键上百次字符比较，块越长越贵。
 *
 * 这里把输入内核已经知道的区间记下来，块模型提交时先核对再直接用：
 * 核对只比这一小段新旧文本加两侧各一个接缝字符，与块长无关。
 * 任何一条核对不过（连续两键被合并成一次快照、输入法替换组合区、括号跳出、
 * 段首退格这类同一次输入里又改了缓冲的路径）就当作没有票据，退回原来的
 * 整块前后缀比对，正确性不依赖票据命中。
 */
class EditorEditTicket {

    /** 记下的这次编辑改完之后，输入框缓冲的总长度。 */
    var bufferLength: Int = -1
        private set

    /** 改动起点，输入框缓冲坐标，同时也是块内局部坐标。 */
    var start: Int = -1
        private set

    /** 这次编辑在原文里删掉的字符数。 */
    var removedLength: Int = 0
        private set

    /** 这次编辑插入的字符数。 */
    var insertedLength: Int = 0
        private set

    /** 被删掉的那一小段原文，逐键路径上通常为空串或一两个字。 */
    var removedText: String = ""
        private set

    /** 新插入的那一小段文本，逐键路径上通常就一个字。 */
    var insertedText: String = ""
        private set

    /** 票据序号：每记一次、每作废一次都加一，消费过的不再重复使用。 */
    var seq: Long = 0L
        private set

    private var consumedSeq: Long = 0L

    /**
     * 记下一次编辑。
     *
     * 只在改动量落在 [TICKET_MAX_CHARS] 以内时记账：再长的改动本来就不在按键路径上，
     * 记下来也没有意义，还会为它多留一份文本。
     */
    fun record(
        start: Int,
        removedText: String,
        insertedText: String,
        bufferLength: Int,
    ) {
        seq += 1
        if (removedText.length > TICKET_MAX_CHARS || insertedText.length > TICKET_MAX_CHARS) {
            invalidate()
            return
        }
        this.start = start
        this.removedLength = removedText.length
        this.removedText = removedText
        this.insertedLength = insertedText.length
        this.insertedText = insertedText
        this.bufferLength = bufferLength
    }

    /**
     * 作废当前票据。
     *
     * 同一次输入里输入内核又改了一次缓冲（括号跳出撤掉换行、段首退格清理换行残留），
     * 或者这次改动大到不进按键路径时都要调一次：票据描述的那一段已经不是
     * 缓冲里真实的那一段了，留着只会让核对白跑几轮。
     */
    fun invalidate() {
        seq += 1
        start = -1
        removedLength = 0
        insertedLength = 0
        removedText = ""
        insertedText = ""
        bufferLength = -1
    }

    /**
     * 核对票据是否正好描述了 [old] 到 [buffer] 这一次改动，命中就消费掉并返回 true。
     *
     * 核对项依次是：改动后的缓冲长度、两边的长度差、区间是否落在两侧正文内、
     * 被删的那几个字与插入的那几个字是否逐字相符、窗口左右两条接缝是否仍然相同。
     * 接缝那一条是关键：只要窗口之外还有任何一处不同，这里必然对不上，
     * 于是这次提交退回整块比对，不会把正文写错。
     */
    fun consumeIfMatches(
        old: CharSequence,
        oldLength: Int,
        buffer: CharSequence,
        newLength: Int,
    ): Boolean {
        if (seq <= consumedSeq) return false
        if (start < 0) return false
        if (bufferLength != newLength) return false
        // 长度差必须与票据一致：连续两键被合并成一次快照时，这一条立刻就对不上
        if (newLength - oldLength != insertedLength - removedLength) return false
        if (start + removedLength > oldLength) return false
        if (start + insertedLength > newLength) return false
        var index = 0
        while (index < removedLength) {
            if (old[start + index] != removedText[index]) return false
            index++
        }
        index = 0
        while (index < insertedLength) {
            if (buffer[start + index] != insertedText[index]) return false
            index++
        }
        if (start > 0 && old[start - 1] != buffer[start - 1]) return false
        val oldAfter = start + removedLength
        if (oldAfter < oldLength && old[oldAfter] != buffer[start + insertedLength]) return false
        consumedSeq = seq
        return true
    }

    private companion object {
        /** 票据只覆盖按键量级的改动：一个键最多替换掉输入法组合区的一小段。 */
        const val TICKET_MAX_CHARS = 4
    }
}