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
    ) {
        synchronized(lock) {
            seq += 1
            entries.addLast(
                TranslateUsageEntry(
                    seq = seq,
                    atMillis = System.currentTimeMillis(),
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
     */
    fun annotate(label: String, sections: Int, extra: String) {
        if (extra.isBlank()) return
        synchronized(lock) {
            for (index in entries.indices.reversed()) {
                val entry = entries[index]
                if (entry.label != label || entry.sections != sections) continue
                val merged = if (entry.detail.isBlank()) extra else entry.detail + "；" + extra
                entries[index] = entry.copy(detail = merged)
                return
            }
        }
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
     * 一行一条请求，字段固定顺序，越靠后的越新；最前面几行写清窗口与剩余额度，
     * 只看这几行就能判断用户反馈时是「额度用满」还是「模型慢」。
     */
    fun dump(header: String = ""): String {
        val snapshot = synchronized(lock) { entries.toList() }
        val format = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val builder = StringBuilder()
        if (header.isNotBlank()) {
            builder.append(header).append('\n')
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
            val refilled = snapshot.count { it.label.contains("补漏") }
            builder.append(" 成功").append(snapshot.size - failed)
                .append(" 失败").append(failed)
                .append(" 其中补漏").append(refilled).append(" 条")
            val flying = synchronized(lock) { inflight }
            if (flying > 0) {
                builder.append(" 另有在飞").append(flying).append("条（还没跑完，未计入上面的记录）")
            }
        }
        builder.append('\n')
        snapshot.forEach { entry ->
            builder.append('#').append(entry.seq).append(' ')
                .append(format.format(Date(entry.atMillis))).append(' ')
                .append('[').append(entry.page).append("] ")
                .append(entry.label)
                .append(" 段=").append(entry.sections)
                .append(" 字=").append(entry.chars)
                .append(if (entry.priority) " 首屏" else " 普通")
                .append(" 等=").append(entry.waitMillis).append("ms")
                .append(" 耗时=").append(entry.costMillis).append("ms")
                .append(" 第").append(entry.attempt).append("次")
                .append(" 额度=").append(entry.used).append('/').append(entry.limit)
                .append(' ').append(if (entry.ok) "成功" else "失败")
            if (entry.detail.isNotBlank()) {
                builder.append("（").append(entry.detail).append('）')
            }
            builder.append('\n')
        }
        return builder.toString().trimEnd()
    }
}
