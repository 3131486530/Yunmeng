package com.Yunmeng.love.core.translate

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong

/**
 * 译文热层：读不加锁，按字符预算淘汰。
 *
 * 旧实现是 accessOrder 的 LinkedHashMap，外面再套 synchronized：每读一次命中都要在锁里
 * 改双向链表，列表页几十张卡片同帧重组时全抢同一把锁；容量又按「条」写死，正文只留 12 条、
 * 短文本只留 256 条，滚两屏就把前面挤掉，回来还得重新回灌甚至重翻。
 *
 * 现在热层只负责「最近看过的一批译文」：读走 ConcurrentHashMap，无锁无链表写；
 * 淘汰按放入顺序（FIFO），不追求精确 LRU——全量译文在库里按 cache_key 与原文指纹都能命中，
 * 热层没命中只是多一次合并后的批量查询，没必要为此付链表的代价。
 */
internal class TranslateHotCache(
    private val maxChars: Long,
    private val maxEntries: Int,
) {

    private val map = ConcurrentHashMap<String, String>(256)

    private val order = ConcurrentLinkedQueue<String>()

    private val chars = AtomicLong(0L)

    private val entries = AtomicLong(0L)

    fun get(key: String): String? = map[key]

    fun put(key: String, value: String) {
        if (key.isEmpty() || value.isEmpty()) return
        val previous = map.put(key, value)
        if (previous != null) {
            // 同一键换了译文：只调字符数，不动淘汰顺序
            if (previous.length != value.length) {
                chars.addAndGet((value.length - previous.length).toLong())
            }
            return
        }
        chars.addAndGet((key.length + value.length).toLong())
        entries.incrementAndGet()
        order.add(key)
        trim()
    }

    fun clear() {
        map.clear()
        order.clear()
        chars.set(0L)
        entries.set(0L)
    }

    /** 只做近似淘汰：并发写时以最后跑完的那次为准，热层丢几条不影响正确性。 */
    private fun trim() {
        while (chars.get() > maxChars || entries.get() > maxEntries) {
            val eldest = order.poll() ?: return
            val removed = map.remove(eldest) ?: continue
            chars.addAndGet(-((eldest.length + removed.length).toLong()))
            entries.decrementAndGet()
        }
    }
}
