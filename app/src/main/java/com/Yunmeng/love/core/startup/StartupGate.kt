package com.Yunmeng.love.core.startup

/**
 * 冷启动首屏就绪标记。
 *
 * 启动遮罩（splash）靠它判断什么时候可以退场：书架第一批数据到位、正文真的画得出内容时才算
 * “可交互”，撤早了会先闪一屏留白，撤晚了用户会以为卡死。标记单向，进程内不需要复位。
 */
object StartupGate {

    @Volatile
    private var ready = false

    /** 首屏是否已经可以交互（数据到位或已超过兜底时限）。 */
    val contentReady: Boolean
        get() = ready

    /** 幂等：书架加载完成或兜底超时时调用。 */
    fun markContentReady() {
        ready = true
    }
}