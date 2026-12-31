package com.Yunmeng.love.core.translate

import android.os.SystemClock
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
     * 正在飞、还没写进记录的那几条。
     *
     * 顶栏写「已用=3」而日志只有两条时，只报一个数字仍然要人猜：是谁在飞、飞了多久、算在哪个窗口。
     * 5.13.87 那份日志里「另有在飞1条」就是这样——知道有一条没回来，却不知道是话正文还是评论，
     * 也不知道它是刚发出去还是已经挂了半分钟。这里按条存下来，日志里连身份与已飞时长一起写出去。
     */
    private val flights = LinkedHashMap<Long, Flight>()

    private var flightSeq = 0L

    /**
     * 同时在飞的最高条数：这一窗到底把几个名额压在了同时在线上。
     *
     * 逐条记录只写每条自己的耗时，一屏四块是不是真并发发出去，得拿发起与完成时刻两两比才看得出来；
     * 峰值一行就能回答「九个名额的窗口里，最多有几条在飞」。
     */
    private var peakFlights = 0

    /** 一条还在飞的请求：过闸门那一刻记下，落账时撤掉。 */
    private data class Flight(
        val id: Long,
        val label: String,
        val page: String,
        val sections: Int,
        val chars: Int,
        val priority: Boolean,
        val windowSerial: Int,
        val requestedAtMillis: Long,
        val used: Int,
        val limit: Int,
    )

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

    /**
     * 名额刚过闸门：把这条请求按身份挂到在飞表上，返回它的记号。
     *
     * 只加一个计数的话，日志只能写「另有在飞1条」；带上标签、页面、段数、字数、窗口与额度序号，
     * 请求还没回来时日志就能指认它是谁、飞了多久，不用等它落账再回头看。
     */
    fun beginInflight(
        label: String,
        page: String = TranslatePageTag.UNKNOWN,
        sections: Int = 0,
        chars: Int = 0,
        priority: Boolean = false,
        windowSerial: Int = -1,
        requestedAtMillis: Long = System.currentTimeMillis(),
        used: Int = 0,
        limit: Int = 0,
    ): Long = synchronized(lock) {
        flightSeq += 1
        val id = flightSeq
        flights[id] = Flight(
            id = id,
            label = label,
            page = page,
            sections = sections,
            chars = chars,
            priority = priority,
            windowSerial = windowSerial,
            requestedAtMillis = requestedAtMillis,
            used = used,
            limit = limit,
        )
        if (flights.size > peakFlights) peakFlights = flights.size
        id
    }

    /** 落账了：把记号撤掉。成也罢败也罢取消也罢，只要写了记录就不再算在飞。 */
    fun endInflight(id: Long) {
        synchronized(lock) { flights.remove(id) }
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
            // 峰值跟着一份日志走：清空了还留着上一份的数字，下一份日志头会写着不属于它的峰值
            peakFlights = 0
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
        val flying = synchronized(lock) { flights.values.toList() }
        val format = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val builder = StringBuilder()
        if (header.isNotBlank()) {
            builder.append(header).append('\n')
        }
        val quota = TranslateQuotaMonitor.state.value
        if (quota.enabled && quota.limit > 0) {
            // 「已用」不再取 dump 这一刻现算：窗口过了六十一秒后 [TranslateQuota.usedAt] 会返回 0，
            // 而窗口号还停在最后一次落账的那一窗上，两个不同时刻的口径相减就成了负缺口
            // （5.13.91 实机「窗=8 已用=0 本窗落账=4 缺口=-4」，账没丢，是这一行自己算错了）。
            // 改成按本窗起点记账：已用取快照里的 used，窗口过期就明写「窗已过期」，缺口始终算得对。
            val nowElapsed = SystemClock.elapsedRealtime()
            val expired = quota.windowStartMillis > 0L &&
                nowElapsed >= quota.penaltyUntilMillis &&
                nowElapsed - quota.windowStartMillis >= TRANSLATE_WINDOW_MILLIS
            val usedNow = quota.used.coerceIn(0, quota.limit)
            val remain = quota.windowRemainMillis()
            builder.append("闸门 窗=").append(quota.windowSerial)
                .append(" 已用=").append(usedNow).append('/').append(quota.limit)
                .append(" 剩余=").append(quota.remainingAt())
            if (quota.throttledAt()) {
                builder.append(" 限流恢复=").append(secondsOf(remain)).append('s')
            } else if (expired) {
                // 窗口已经过去：这一窗的名额全部作废，下一次过闸门才开新窗
                builder.append(" 窗已过期")
            } else if (remain > 0) {
                builder.append(" 满额恢复=").append(secondsOf(remain)).append('s')
            }
            val inWindow = snapshot.count { it.windowSerial == quota.windowSerial }
            // 在飞只算属于本窗的那几条：上一次窗口遗留的在飞不该把本窗的缺口冲抵掉
            val flyingInWindow = flying.count { it.windowSerial == quota.windowSerial }
            builder.append("；本窗落账=").append(inWindow).append(" 在飞=").append(flying.size)
            if (flying.size != flyingInWindow) {
                builder.append("（其中本窗").append(flyingInWindow).append("）")
            }
            // 缺口恒显，0 也写出来：以前只有不为 0 时才写，读的人得自己拿已用减落账减在飞，
            // 减法做错一次就会把正常当异常、或者把异常当正常。
            val gap = usedNow - inWindow - flyingInWindow
            builder.append(" 缺口=").append(gap)
            if (expired) {
                // 过期时已用与落账同属一窗，缺口必然是 0；写明口径，免得以后又有人拿归零的已用去减
                builder.append("（窗已过期，已用按本窗起点记账）")
            } else if (gap > 0) {
                // 有余量却没有记录：名额花掉之后那一行丢了
                builder.append("（名额已花但没落账，属异常，请连同本日志回传）")
            } else if (gap < 0) {
                builder.append("（落账比已用多，窗口号串了或重复记账，请连同本日志回传）")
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
                .append(" 其中补救").append(snapshot.count { it.label.contains("补救") }).append(" 条")
                .append(" 在飞峰值=").append(peakFlights)
            if (flying.isNotEmpty()) {
                builder.append(" 另有在飞").append(flying.size).append("条（还没跑完，未计入上面的记录）")
            }
        }
        builder.append('\n')
        // 在飞明细：只报条数等于让人猜「是谁在飞」。身份、装了多少、算在哪个窗口、已经飞了多久
        // 一并写出来——顶栏写「已用 7」而日志只有 6 条时，一眼就能指认第 7 条是谁。
        val now = System.currentTimeMillis()
        flying.sortedBy { it.requestedAtMillis }.forEach { flight ->
            builder.append("[在飞] ")
                .append(format.format(Date(flight.requestedAtMillis)))
                .append("发起 已飞").append(tenthsOf(now - flight.requestedAtMillis)).append("s ")
                .append('[').append(flight.page).append("] ")
                .append(flight.label)
                .append(" 段=").append(flight.sections)
                .append(" 字=").append(flight.chars)
                .append(if (flight.priority) " 首屏" else " 普通")
                .append(" 窗=").append(if (flight.windowSerial > 0) flight.windowSerial.toString() else "-")
                .append(" 额度=").append(flight.used).append('/').append(flight.limit)
                .append('\n')
        }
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
        // 按窗汇总：这一窗花了几个名额、回来多少字，不用再对着逐条记录数
        val perWindow = snapshot.filter { it.windowSerial > 0 }.groupBy { it.windowSerial }
        if (perWindow.isNotEmpty()) {
            builder.append("按窗汇总")
            perWindow.toSortedMap().forEach { (serial, list) ->
                val start = list.firstOrNull { it.windowStartAtMillis > 0L }?.windowStartAtMillis
                val cancelCount = list.count { it.cancelled }
                val failCount = list.count { !it.ok && !it.cancelled }
                builder.append(" ｜ 窗=").append(serial)
                if (start != null) builder.append(" 起").append(format.format(Date(start)))
                builder.append(" 落账").append(list.size)
                    .append(" 成功").append(list.size - failCount - cancelCount)
                    .append(" 失败").append(failCount)
                    .append(" 取消").append(cancelCount)
                    .append(" 耗时合计=").append(tenthsOf(list.sumOf { it.costMillis })).append('s')
                    .append(" 字数合计=").append(list.sumOf { it.chars })
                    // 补救条数单列：这一窗有几个名额是花在「补救·话评论」这类第二次尝试上
                    .append(" 补救").append(list.count { it.label.contains("补救") })
                    // 空转席：这一窗的上限减去落账条数，就是作废没用的名额。
                    // 整窗突发的固有代价是常有人问「为什么只用了七次」——直接把空转席写出来
                    .append(" 空转席=").append((list.first().limit - list.size).coerceAtLeast(0))
            }
            builder.append('\n')
        }
        // 按页面汇总：进一屏到底花了几个名额、各自回来多快，是复盘「这一屏贵不贵」的第一眼账
        val perPage = snapshot.groupBy { it.page }
        if (perPage.isNotEmpty()) {
            builder.append("按页面汇总")
            perPage.entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, List<TranslateUsageEntry>>> { it.value.size }
                        .thenByDescending { it.value.sumOf { entry -> entry.chars } },
                )
                .forEach { (page, list) ->
                    builder.append(" ｜ ").append(page).append(' ').append(list.size).append("次")
                    val stillFlying = flying.count { it.page == page }
                    if (stillFlying > 0) builder.append("(另在飞").append(stillFlying).append(')')
                    builder.append(' ').append(tenthsOf(list.sumOf { it.costMillis })).append('s')
                        .append(' ').append(list.sumOf { it.chars }).append('字')
                }
            builder.append('\n')
        }
        return builder.toString().trimEnd()
    }

    /** 毫秒换成向上取整的秒：倒计时写「还剩 0 秒」看着像已经好了，实际还差几百毫秒。 */
    private fun secondsOf(millis: Long): Long = (millis + 999L) / 1000L

    /** 毫秒换成一位小数的秒：耗时、已飞时长要能看出"五十几秒"和"五十八秒"的差别。 */
    private fun tenthsOf(millis: Long): String =
        String.format(Locale.US, "%.1f", millis / 1000.0)
}
