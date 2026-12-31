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
 *
 * 快照只在过闸门时发布，窗口却是自己按时间走的，所以所有「还剩几次」「还要等多久」都必须带 [now]
 * 现算，不能直接拿 [used] 和 [windowStartMillis] 当现状：窗口过去之后 [used] 应该算作 0。
 */
data class TranslateQuota(
    val enabled: Boolean = false,
    val limit: Int = 0,
    val used: Int = 0,
    val windowStartMillis: Long = 0L,
    val penaltyUntilMillis: Long = 0L,
    /**
     * 第几个额度窗口，从 1 起，窗口整窗恢复或被服务端限流退窗时加一。
     *
     * 以前日志里只有「已用 N/9」，两个窗口的记录混在一份日志里，核对哪几条属于哪一窗
     * 得拿每条完成时刻减耗时再按 61 秒切段回推。带上窗口号之后，日志一行就能归窗。
     */
    val windowSerial: Int = 0,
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

    /**
     * 本窗口已经发出去几次：窗口已经过去就当作 0 次。
     *
     * 长按复制出来的日志头要用这个数，否则窗口回满之后还写着「已用=7 剩余=9」，两句话自己打架。
     */
    fun usedAt(now: Long = SystemClock.elapsedRealtime()): Int {
        if (!enabled || limit <= 0) return 0
        if (windowStartMillis == 0L) return 0
        if (now - windowStartMillis >= TRANSLATE_WINDOW_MILLIS) return 0
        return used.coerceIn(0, limit)
    }

    /**
     * 距离整窗恢复满额还有多久。
     *
     * 这是顶栏倒计时的唯一来源：只要窗口在跑就一直有值，不管名额还剩几个——
     * 还剩两个名额时也该让用户看见「再过二十几秒就回满」，不用自己数秒。
     * 被服务端限流时返回解禁剩余时间；窗口还没开或已经过去时为 0。
     */
    fun windowRemainMillis(now: Long = SystemClock.elapsedRealtime()): Long {
        if (!enabled || limit <= 0) return 0L
        if (now < penaltyUntilMillis) return penaltyUntilMillis - now
        if (windowStartMillis == 0L) return 0L
        val windowEnd = windowStartMillis + TRANSLATE_WINDOW_MILLIS
        return if (now >= windowEnd) 0L else windowEnd - now
    }

    /** 还要多久恢复满额：额度没用完时为 0。 */
    fun recoverInMillis(now: Long = SystemClock.elapsedRealtime()): Long {
        if (!enabled || limit <= 0) return 0L
        if (remainingAt(now) > 0) return 0L
        return windowRemainMillis(now)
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
