package com.Yunmeng.love.core.editor

/**
 * 正文区的触摸信号：记录最近一次手指在正文上操作的时刻。
 *
 * 存在的理由只有一个——把「点一下段落句首」和「在段落句首按退格」分开。
 * 段首缩进与段间空行都是显示层插入的字符，正文里并不存在：点击句首只是移动光标，
 * 在句首退格则是「删掉一个插入出来的缩进字符」，两件事换算回正文都是「零改动」，
 * 光标也都停在段落起点、左侧都是换行，只看输入缓冲区这两者分不出来。
 *
 * 光标记录也靠不住：点击会触发几次编辑、分别带哪个光标，由框架与输入法决定；
 * 同一位置连点两次时第二次点击本来就没挪动光标，照样会被判成退格。
 * 手指有没有按在正文上是手势层的确定事实——点击、长按、拖动选词都先有触摸，
 * 键盘退格、物理键盘退格、输入法自己同步选区都没有，用它当判据不会随框架时序漂移。
 */
class EditorTouchSignal {

    /** 最近一次触摸的时刻（单调时钟纳秒），[NONE] 表示还没记录过。 */
    @Volatile
    private var lastTouchNanos: Long = NONE

    /** 正文上发生了一次指针事件（按下、抬起、移动都算）。 */
    fun onTouch() {
        lastTouchNanos = System.nanoTime()
    }

    /**
     * 最近 [windowMillis] 毫秒内正文上是否有过触摸。
     *
     * 只往前看一个很短的时间窗：点击引起的光标落位与输入法随后的选区同步都发生在
     * 手指抬起后的几帧之内，而人要按退格总得先看见光标停在该段句首，几十上百毫秒起步。
     */
    fun touchedWithin(windowMillis: Long): Boolean {
        val last = lastTouchNanos
        if (last == NONE) return false
        val elapsedMillis = (System.nanoTime() - last) / NANOS_PER_MILLI
        return elapsedMillis in 0..windowMillis
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
