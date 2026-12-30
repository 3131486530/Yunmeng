package com.Yunmeng.love.core.translate

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 限流窗口长度：与 [TranslateClient] 的每分钟窗口一致，满 61 秒整窗恢复。 */
internal const val TRANSLATE_WINDOW_MILLIS = 61_000L

/**
 * 翻译额度的当前快照，只描述一次请求窗口的状态，供顶栏显示。
 *
 * [used] 是本窗口已经发出去的请求数，[windowStartMillis] 是本窗口起点（第一个请求发出的时刻），
 * [penaltyUntilMillis] 是服务端说过「太频繁」后的解禁时刻。时间基准都是 [SystemClock.elapsedRealtime]。
 */
data class TranslateQuota(
    val enabled: Boolean = false,
    val limit: Int = 0,
    val used: Int = 0,
    val windowStartMillis: Long = 0L,
    val penaltyUntilMillis: Long = 0L,
) {
    /**
     * 还剩几次可用。
     *
     * 窗口是「满 61 秒整窗恢复」而不是按秒补，所以这里要按 [now] 自己算：
     * 窗口已经过去就当作满额，不必等下一次请求把窗口重置掉。
     */
    fun remainingAt(now: Long = SystemClock.elapsedRealtime()): Int {
        if (!enabled || limit <= 0) return 0
        if (now < penaltyUntilMillis) return 0
        if (windowStartMillis == 0L || now - windowStartMillis >= TRANSLATE_WINDOW_MILLIS) return limit
        return (limit - used).coerceAtLeast(0)
    }

    /** 还要多久恢复满额：额度没用完时为 0。 */
    fun recoverInMillis(now: Long = SystemClock.elapsedRealtime()): Long {
        if (!enabled || limit <= 0) return 0L
        if (remainingAt(now) > 0) return 0L
        val windowEnd = if (windowStartMillis == 0L) 0L else windowStartMillis + TRANSLATE_WINDOW_MILLIS
        return (maxOf(windowEnd, penaltyUntilMillis) - now).coerceAtLeast(0L)
    }

    /** 服务端限流（不是自己把额度用完）导致的等待。 */
    fun throttledAt(now: Long = SystemClock.elapsedRealtime()): Boolean =
        enabled && now < penaltyUntilMillis
}

/**
 * 额度快照的发布口：[TranslateClient] 每次过闸门时把最新状态写进来，界面只读。
 *
 * 同一个对象全站共用，所以翻到别的页面、切到后台回来看到的都是同一份额度。
 */
object TranslateQuotaMonitor {
    private val _state = MutableStateFlow(TranslateQuota())

    val state: StateFlow<TranslateQuota> = _state.asStateFlow()

    fun publish(value: TranslateQuota) {
        if (_state.value != value) _state.value = value
    }
}
