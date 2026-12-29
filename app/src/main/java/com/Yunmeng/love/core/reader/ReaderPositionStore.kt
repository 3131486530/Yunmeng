package com.Yunmeng.love.core.reader

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 阅读位置的唯一真值来源。
 *
 * 设计要点（针对「退出再进回第一页」这类反复出现的故障）：
 * 1. 内存里的值就是真值。写入先更新内存再排落盘，同一进程内后续任何一次读取都立刻拿到新值，
 *    不依赖异步任务是否被取消，也不需要主线程做同步 IO（整份写盘会卡住渲染线程）。
 * 2. 每话一个键，只记「读到第几页」。没有从下一话进入的末页推断、没有优先级、没有占位值，
 *    盘上是几就是几，读到的值可以直接拿去定位，不需要再猜。
 * 3. 落盘交给 [ReaderPositionLog] 的 append-only 日志：一轮只追加几行，不再像
 *    SharedPreferences 那样每次把同一份 XML 里所有话的页码重新序列化一遍。
 * 4. 老版本写在 kakuyomu_episode_page 里的页码在升级后首次加载时一次性搬到日志里，不丢阅读位置。
 */
object ReaderPositionStore {

    private const val KEY_PREFIX = "pos2_"

    /** 进程内缓存：键是 pos2_<workId>_<episodeId>，值是页码。 */
    private val memory = ConcurrentHashMap<String, Int>()

    /** 日志文件里当前已记下的页码，只用于诊断接口 forget 把值放回内存。 */
    private val onDisk = ConcurrentHashMap<String, Int>()

    /** 日志是否已经读进内存；只在首次访问时同步读一次。 */
    private val diskLoaded = AtomicBoolean(false)

    /**
     * 落盘单独一条线程：翻页发生在渲染线程上，写盘不该跟它抢。
     *
     * 只把页码塞进待写表，由这条线程把攒下的值合并成一轮追加。
     */
    private val diskExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "reader-position-io").apply { isDaemon = true }
    }

    /** 待落盘的页码，和内存缓存同一套键；同一个键反复写只保留最后一次。 */
    private val pending = ConcurrentHashMap<String, Int>()

    /** 同一时刻只排一个落盘任务，多次写入自动并成一轮。 */
    private val flushQueued = AtomicBoolean(false)

    /**
     * 章节编辑器阅读页的页码键前缀，与轻小说的字符串键分开放。
     *
     * 为什么不复用 pos2_：5.12.9 及更早的版本在换章瞬间会用上一章的分页去算这一章的页码，
     * 盘上早就存着被写坏的值（第一章 27 页被记成第 13 页）。这个值是自我固化的——
     * 打开这一章 → 按这个错误页写盘 → 下次再读还是它，所以继续读同一个键永远修不回来。
     * 换一个命名空间等于把章节页码清一次，从这一版起重新记，轻小说的位置不受影响。
     */
    private const val CHAPTER_KEY_PREFIX = "ch3_"

    private fun keyOf(workId: String, episodeId: String): String =
        KEY_PREFIX + workId + "_" + episodeId

    private fun keyOf(prefix: String, workId: String, episodeId: String): String =
        prefix + workId + "_" + episodeId

    /** 读这一话上次读到第几页；从没读过返回 null。同步返回，进入页面那一刻取到的就是准的。 */
    fun read(context: Context, workId: String, episodeId: String): Int? =
        readWith(context, KEY_PREFIX, workId, episodeId)

    private fun readWith(
        context: Context,
        prefix: String,
        workId: String,
        episodeId: String,
    ): Int? {
        if (workId.isBlank() || episodeId.isBlank()) return null
        val key = keyOf(prefix, workId, episodeId)
        memory[key]?.let { return it }
        ensureLoaded(context)
        return memory[key]
    }

    /**
     * 把日志整体读进内存。只在进程内第一次读盘时执行一次。
     *
     * 用 putIfAbsent 落进内存：本进程已经写过的页码是真值，不能被盘上的旧值改回去。
     */
    private fun ensureLoaded(context: Context) {
        if (diskLoaded.get()) return
        synchronized(this) {
            if (diskLoaded.get()) return
            val loaded = runCatching { ReaderPositionLog.loadAll(context) }.getOrDefault(emptyMap())
            loaded.forEach { (key, page) ->
                onDisk[key] = page
                memory.putIfAbsent(key, page)
            }
            diskLoaded.set(true)
        }
    }

    /** 记下这一话读到第几页。先改内存再排落盘，不阻塞渲染线程。 */
    fun save(context: Context, workId: String, episodeId: String, page: Int): Boolean =
        saveWith(context, KEY_PREFIX, workId, episodeId, page)

    private fun saveWith(
        context: Context,
        prefix: String,
        workId: String,
        episodeId: String,
        page: Int,
    ): Boolean {
        if (workId.isBlank() || episodeId.isBlank()) return false
        val safe = page.coerceAtLeast(0)
        val key = keyOf(prefix, workId, episodeId)
        // 内存先落地就是真值：写完这一刻起，本进程任何一次读取都拿到这个页码，
        // 不等磁盘、也不受落盘任务是否被系统掐掉影响。
        memory[key] = safe
        pending[key] = safe
        scheduleFlush(context)
        return true
    }

    /** 排一轮落盘；已有排队中的任务就并进去，不再多排。 */
    private fun scheduleFlush(context: Context) {
        if (!flushQueued.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        runCatching {
            diskExecutor.execute {
                flushQueued.set(false)
                drainToDisk(appContext)
            }
        }.onFailure { flushQueued.set(false) }
    }

    /** 把此刻攒下的页码合并成一轮追加写入。 */
    private fun drainToDisk(context: Context) {
        if (pending.isEmpty()) return
        // 追加与压缩都按内存里的全量来判断，没读过盘就先读一次，免得把别的键挤掉
        ensureLoaded(context)
        val batch = pending.entries.map { it.key to it.value }
        val written = runCatching { ReaderPositionLog.append(context, batch, memory) }.isSuccess
        if (!written) return
        batch.forEach { (key, page) ->
            // 写盘期间又被改过的键：留着下一轮再写最新值，别用这一轮的旧页码盖回去
            pending.remove(key, page)
            onDisk[key] = page
        }
    }

    /** 章节编辑器阅读页用整型键（小说 id + 章节 id），与轻小说的字符串键落在同一份日志里。 */
    fun read(context: Context, workId: Long, chapterId: Long): Int? =
        readWith(context, CHAPTER_KEY_PREFIX, workId.toString(), chapterId.toString())

    /** 记下这一章读到第几页。 */
    fun save(context: Context, workId: Long, chapterId: Long, page: Int): Boolean =
        saveWith(context, CHAPTER_KEY_PREFIX, workId.toString(), chapterId.toString(), page)

    /** 把攒下的页码立即刷到盘上；退到后台时调用一次即可。写盘在后台线程，不阻塞调用方。 */
    fun flush(context: Context) {
        if (pending.isEmpty()) return
        val appContext = context.applicationContext
        runCatching { diskExecutor.execute { drainToDisk(appContext) } }
    }

    /** 只给诊断与测试用：清掉某一话的内存记录，下次读取重新回到盘上的值。 */
    fun forget(workId: String, episodeId: String) {
        val key = keyOf(workId, episodeId)
        memory.remove(key)
        onDisk[key]?.let { memory[key] = it }
    }
}
