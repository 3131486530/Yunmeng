package com.Yunmeng.love.core.translate

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 一次真实翻译请求的记账。
 *
 * 额度只有每分钟九次，一屏却可能被好几个入口各花掉一次（页面批次、首屏块、单卡兜底、失败重试、
 * 限流惩罚后的重来）。光看顶栏的「还剩几次」看不出是谁吃掉的，所以每次过闸门发出去的请求都留一行：
 * 谁发起的、装了几段多少字、等了多久名额、模型生成了多久、花掉之后窗口里还剩几次。
 */
data class TranslateUsageEntry(
    /** 自增序号：同一秒里发几条也能按顺序看。 */
    val seq: Int,
    /** 墙钟时刻，复制出来能直接对上用户当时看到的现象。 */
    val atMillis: Long,
    /** 这条请求真正发出去的墙钟时刻（完成时刻减耗时之前）。 */
    val requestedAtMillis: Long,
    /** 谁发起的这次请求。 */
    val label: String,
    /** 这次请求发出时用户在哪一页：排行榜、作品详情、单话正文……复盘时按页面对账。 */
    val page: String,
    /** 这次请求装了几段内容。 */
    val sections: Int,
    val chars: Int,
    /** 是不是首屏内容（有抢名额的资格）。 */
    val priority: Boolean,
    /** 等名额花掉的毫秒数：大说明是被额度卡住，不是模型慢。 */
    val waitMillis: Long,
    /** 请求本身花掉的毫秒数：大说明模型生成慢或网络慢。 */
    val costMillis: Long,
    /** 第几次尝试：2 表示这次请求是失败重试，重试同样吃一个名额。 */
    val attempt: Int,
    val ok: Boolean,
    /** 失败原因，或「译文分段没有对齐」这类需要人看懂的说明。 */
    val detail: String,
    /** 这次请求花掉之后，当前窗口已用次数。 */
    val used: Int,
    val limit: Int,
    /** 这个名额落在第几个窗口：-1 表示没过成闸门（没配置接口或没开限流）。 */
    val windowSerial: Int = -1,
    /** 窗口起点的墙钟时刻：日志按它归窗，不用再拿完成时刻减耗时回推。 */
    val windowStartAtMillis: Long = 0L,
    /** 是不是页面被划走、协程被取消才没拿到结果（名额已经花了）。 */
    val cancelled: Boolean = false,
)

/**
 * 额度使用日志：内存里的环形记录，只存最近 [LIMIT] 条，退出应用就没了。
 *
 * 不落盘是有意的：日志只用来回答「刚才这一屏为什么花了五次」，用户长按顶栏复制出来的那一份
 * 就是全部证据，不需要在手机上留历史，也不用担心写库把额度问题搅成存储问题。
 */
object TranslateUsageLog {

    /** 只留最近这么多条：一屏三五条，两百多条够翻十几屏的前因后果。 */
    const val LIMIT = 240

    private val lock = Any()

    private val entries = ArrayDeque<TranslateUsageEntry>()

    private var seq = 0

    /**
     * 正在飞、还没写进记录的请求条数。
     *
     * 顶栏写「已用=3」而日志只有两条时，上一版只能让用户猜是不是复制漏了。
     * 5.13.83 那份日志里第 1 条跑了 33.7 秒，用户是在第 2 条刚落时复制的，第 3 条还在飞。
     * 这个数把「还没落账」和「复制遗漏」分开，不用再猜。
     */
    private var inflight = 0

    fun record(
        label: String,
        page: String = TranslatePageTag.UNKNOWN,
        sections: Int,
        chars: Int,
        priority: Boolean,
        waitMillis: Long,
        costMillis: Long,
        attempt: Int,
        ok: Boolean,
        detail: String,
        used: Int,
        limit: Int,
        /** 发起时刻的墙钟：以前日志只有完成时刻，核对并发得自己拿「完成−耗时」回推。 */
        requestedAtMillis: Long = System.currentTimeMillis(),
        /** 这个名额属于第几个窗口：跨窗口时日志按窗分组，一眼看出哪几条是 61 秒恢复后重来的。 */
        windowSerial: Int = -1,
        /** 窗口起点的墙钟时刻：0 表示没过成闸门。 */
        windowStartAtMillis: Long = 0L,
        /** 是不是页面被划走、协程被取消。 */
        cancelled: Boolean = false,
    ) {
        synchronized(lock) {
            seq += 1
            entries.addLast(
                TranslateUsageEntry(
                    seq = seq,
                    atMillis = System.currentTimeMillis(),
                    requestedAtMillis = requestedAtMillis,
                    label = label,
                    page = page,
                    sections = sections,
                    chars = chars,
                    priority = priority,
                    waitMillis = waitMillis,
                    costMillis = costMillis,
                    attempt = attempt,
                    ok = ok,
                    detail = detail,
                    used = used,
                    limit = limit,
                    windowSerial = windowSerial,
                    windowStartAtMillis = windowStartAtMillis,
                    cancelled = cancelled,
                ),
            )
            while (entries.size > LIMIT) {
                entries.removeFirst()
            }
        }
    }

    fun size(): Int = synchronized(lock) { entries.size }

    fun beginInflight() {
        synchronized(lock) { inflight += 1 }
    }

    fun endInflight() {
        synchronized(lock) { if (inflight > 0) inflight -= 1 }
    }

    /**
     * 给刚刚那条请求补一句备注，不新增记录、不占额度。
     *
     * 发送侧要拿到译文之后才能做内容校验（段数对上但整段是原文、或者干脆是空段），
     * 这个结论只能事后补到那一行上：日志里看到「成功（译文未生效 42/42）」，
     * 一眼就能分清是模型没干活，还是缓存写对了而界面没读出来。
     *
     * 精确匹配（标签和段数都相等）优先；匹配不到时按标签前缀退一步、再不行就挂到最近一条，
     * 并且一定在备注前加「↳」标出这是挂上去的。5.13.86 的补漏备注就是因为只认精确匹配、
     * 匹配不到就静默丢掉，日志里写着「·补漏」而补漏请求一条都没发，谁也看不出这笔账。
     */
    fun annotate(label: String, sections: Int, extra: String): Boolean {
        if (extra.isBlank()) return false
        synchronized(lock) {
            val exact = entries.indexOfLast { it.label == label && it.sections == sections }
            if (exact >= 0) {
                mergeAt(exact, extra)
                return true
            }
            val loose = entries.indexOfLast {
                it.sections == sections && (label.startsWith(it.label) || it.label.startsWith(label))
            }
            if (loose >= 0) {
                mergeAt(loose, "↳$extra")
                return true
            }
            val last = entries.indexOfLast { it.sections == sections }
            if (last >= 0) {
                mergeAt(last, "↳$extra")
                return true
            }
            return false
        }
    }

    private fun mergeAt(index: Int, extra: String) {
        val entry = entries[index]
        val merged = if (entry.detail.isBlank()) extra else entry.detail + "；" + extra
        entries[index] = entry.copy(detail = merged)
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            seq = 0
        }
    }

    /**
     * 把日志排成可以直接粘进聊天的纯文本。
     *
     * 一行一条请求，字段固定顺序，越靠后的越新。除了调用方给的窗口头，还会自己再写一行「闸门对账」：
     * 闸门记的已用数、这份日志里属于本窗口的条数、还在飞的条数、以及两者对不上的缺口。
     * 以前「顶栏已用=6、日志只有 5 条」只能靠人拿完成时刻减耗时一条条回推窗口，现在这一行直接给出结论。
     */
    fun dump(header: String = ""): String {
        val snapshot = synchronized(lock) { entries.toList() }
        val flying = synchronized(lock) { inflight }
        val format = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val builder = StringBuilder()
        if (header.isNotBlank()) {
            builder.append(header).append('\n')
        }
        val quota = TranslateQuotaMonitor.state.value
        if (quota.enabled && quota.limit > 0) {
            val usedNow = quota.usedAt()
            val remain = quota.windowRemainMillis()
            builder.append("闸门 窗=").append(quota.windowSerial)
                .append(" 已用=").append(usedNow).append('/').append(quota.limit)
                .append(" 剩余=").append(quota.remainingAt())
            if (quota.throttledAt()) {
                builder.append(" 限流恢复=").append(secondsOf(remain)).append('s')
            } else if (remain > 0) {
                builder.append(" 满额恢复=").append(secondsOf(remain)).append('s')
            }
            val inWindow = snapshot.count { it.windowSerial == quota.windowSerial }
            builder.append("；本窗落账=").append(inWindow).append(" 在飞=").append(flying)
            val gap = usedNow - inWindow - flying
            if (gap > 0) {
                // 有余量却没有记录：名额花掉之后那一行丢了。把缺口直接写出来，不用让人对着数字猜
                builder.append(" 缺口=").append(gap).append("（名额已花但没落账，属异常，请连同本日志回传）")
            }
            builder.append('\n')
        }
        builder.append("共 ").append(snapshot.size).append(" 条请求记录")
        if (snapshot.isEmpty()) {
            builder.append("（还没有请求过）")
        } else {
            // 带上序号区间：序号是全局自增的，区间完整说明这份日志没被复制截断；
            // 头尾对不上就是少了一段，也就不会再出现「顶栏显示已用 3、日志只有 2 条」时只能靠猜
            builder.append("（#").append(snapshot.first().seq)
                .append("~#").append(snapshot.last().seq).append('）')
            val failed = snapshot.count { !it.ok }
            val cancelled = snapshot.count { it.cancelled }
            val refilled = snapshot.count { it.label.contains("补漏") }
            builder.append(" 成功").append(snapshot.size - failed)
                .append(" 失败").append(failed)
                .append(" 其中取消").append(cancelled)
                .append(" 其中补漏").append(refilled).append(" 条")
            if (flying > 0) {
                builder.append(" 另有在飞").append(flying).append("条（还没跑完，未计入上面的记录）")
            }
        }
        builder.append('\n')
        snapshot.forEach { entry ->
            builder.append('#').append(entry.seq).append(' ')
                .append(format.format(Date(entry.requestedAtMillis)))
                .append("→").append(format.format(Date(entry.atMillis)))
                .append(" 窗=").append(if (entry.windowSerial > 0) entry.windowSerial.toString() else "-")
            if (entry.windowStartAtMillis > 0L) {
                builder.append("(起").append(format.format(Date(entry.windowStartAtMillis))).append(')')
            }
            builder.append(' ')
                .append('[').append(entry.page).append("] ")
                .append(entry.label)
                .append(" 段=").append(entry.sections)
                .append(" 字=").append(entry.chars)
                .append(if (entry.priority) " 首屏" else " 普通")
                .append(" 等=").append(entry.waitMillis).append("ms")
                .append(" 耗时=").append(entry.costMillis).append("ms")
                .append(" 第").append(entry.attempt).append("次")
                .append(" 额度=").append(entry.used).append('/').append(entry.limit)
                .append(' ')
                .append(
                    when {
                        entry.cancelled -> "取消"
                        entry.ok -> "成功"
                        else -> "失败"
                    },
                )
            if (entry.detail.isNotBlank()) {
                builder.append("（").append(entry.detail).append('）')
            }
            builder.append('\n')
        }
        return builder.toString().trimEnd()
    }

    /** 毫秒换成向上取整的秒：倒计时写「还剩 0 秒」看着像已经好了，实际还差几百毫秒。 */
    private fun secondsOf(millis: Long): Long = (millis + 999L) / 1000L
}
