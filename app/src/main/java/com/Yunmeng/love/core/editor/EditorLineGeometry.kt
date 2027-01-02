package com.Yunmeng.love.core.editor

import androidx.compose.ui.text.TextLayoutResult

/**
 * 行间线条需要的行几何：每一行的上沿与下沿，单位像素。
 *
 * 行线原来直接读排版结果来画，而排版结果每按一个键都会整个换一份新的：落下一个字，
 * 这一层的输入引用就变了，于是整层重画一遍——明明行数、行高、行距一个字都没动，
 * 一屏十几块只读块每块都要把可见的几十条虚线各走一遍 Path。这笔开销全压在打字帧上。
 *
 * 这里把行几何单独摘出来：新的一份排版结果进来时逐行比对上下沿，一模一样就把旧实例原样
 * 交回去。画线那一层的输入引用没变，Compose 就不会重绘；真的多了一行、行高变了才换实例。
 * 换行、改字号、改行距时线条照样跟着走，只是不再为「行没动」的按键白画一遍。
 */
class EditorLineGeometry private constructor(
    /** 每行上沿（像素，取整）。长度即行数。 */
    val tops: IntArray,
    /** 每行下沿（像素，取整）。 */
    val bottoms: IntArray,
) {

    /** 行数。 */
    val lineCount: Int get() = tops.size

    /** 与另一份排版结果逐行比对：行数与每行上下沿取整后都一致，算没变。 */
    private fun matches(layout: TextLayoutResult): Boolean {
        if (layout.lineCount != tops.size) return false
        var index = 0
        while (index < tops.size) {
            if (layout.getLineTop(index).toInt() != tops[index]) return false
            if (layout.getLineBottom(index).toInt() != bottoms[index]) return false
            index++
        }
        return true
    }

    companion object {

        /**
         * 取这一帧的行几何：与 [previous] 逐行一致就把 [previous] 原样交回，否则拍一份新的。
         *
         * 行数先比一次：多打一个字就多折出一行时立刻重建，不必逐行比到最后才发现。
         */
        fun of(previous: EditorLineGeometry?, layout: TextLayoutResult): EditorLineGeometry {
            if (previous != null && previous.matches(layout)) return previous
            val lineCount = layout.lineCount
            val tops = IntArray(lineCount)
            val bottoms = IntArray(lineCount)
            var index = 0
            while (index < lineCount) {
                tops[index] = layout.getLineTop(index).toInt()
                bottoms[index] = layout.getLineBottom(index).toInt()
                index++
            }
            return EditorLineGeometry(tops, bottoms)
        }
    }
}