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
     * 距离最近一次正文触摸过去了多少毫秒；没有触摸记录时返回 [NO_TOUCH]（负数）。
     *
     * 点击带来的光标落位编辑由框架在手指抬起的那一帧里同步发出，离开触摸只有几毫秒；
     * 而人抬手之后再去按键盘上的退格，中间至少要隔一次点击的行程，一百毫秒起步。
     * 所以判定窗口必须贴着「抬手那一帧」取，取长了就会把用户跟随其后的第一次退格一起吞掉。
     */
    fun elapsedSinceTouchMillis(): Long {
        val last = lastTouchNanos
        if (last == NONE) return NO_TOUCH
        val elapsed = (System.nanoTime() - last) / NANOS_PER_MILLI
        return if (elapsed < 0) NO_TOUCH else elapsed
    }

    companion object {
        /** 没有触摸记录。 */
        const val NO_TOUCH = -1L

        private const val NONE = Long.MIN_VALUE
        private const val NANOS_PER_MILLI = 1_000_000L
    }
}
