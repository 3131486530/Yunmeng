package com.Yunmeng.love.core.reader

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 阅读位置的唯一真值来源。
 *
 * 设计要点（针对「退出再进回第一页」这类反复出现的故障）：
 * 1. 内存里的值就是真值。写入先更新内存再 apply()，同一进程内后续任何一次读取都立刻拿到新值，
 *    不依赖异步任务是否被取消，也不需要主线程做同步 IO（commit 会在翻页时卡住渲染线程）。
 * 2. 每话一个键，只记「读到第几页」。没有从下一话进入的末页推断、没有优先级、没有占位值，
 *    盘上是几就是几，读到的值可以直接拿去定位，不需要再猜。
 * 3. 老版本写在 kakuyomu_episode_page 里的页码会在首次读取时迁移到新键，升级后不丢阅读位置。
 */
object ReaderPositionStore {

    private const val PREFS_NAME = "reader_position_v2"
    private const val LEGACY_PREFS_NAME = "kakuyomu_episode_page"
    private const val KEY_PREFIX = "pos2_"
    private const val LEGACY_KEY_PREFIX = "p_"

    /** 进程内缓存：键是 pos2_<workId>_<episodeId>，值是页码。 */
    private val memory = ConcurrentHashMap<String, Int>()

    /**
     * 落盘单独一条线程：翻页发生在渲染线程上，写盘不该跟它抢。
     *
     * 以前每翻一页就 apply() 一次，每次都要新开一个 Editor 并把整份 XML 序列化一遍，
     * 一本书记了几十话之后翻页会周期性地出现一次长帧。现在只把页码塞进待写表，
     * 由一条线程把攒下的值合并成一次 commit。
     */
    private val diskExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "reader-position-io").apply { isDaemon = true }
    }

    /** 待落盘的页码，和内存缓存同一套键；同一个键反复写只保留最后一次。 */
    private val pending = ConcurrentHashMap<String, Int>()

    /** 同一时刻只排一个落盘任务，多次写入自动并成一轮。 */
    private val flushQueued = AtomicBoolean(false)

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var legacyPrefs: SharedPreferences? = null

    private fun prefsOf(context: Context): SharedPreferences {
        prefs?.let { return it }
        return synchronized(this) {
            prefs ?: context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .also { prefs = it }
        }
    }

    private fun legacyPrefsOf(context: Context): SharedPreferences {
        legacyPrefs?.let { return it }
        return synchronized(this) {
            legacyPrefs ?: context.applicationContext
                .getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                .also { legacyPrefs = it }
        }
    }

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
        readWith(context, KEY_PREFIX, workId, episodeId, migrateLegacy = true)

    private fun readWith(
        context: Context,
        prefix: String,
        workId: String,
        episodeId: String,
        migrateLegacy: Boolean,
    ): Int? {
        if (workId.isBlank() || episodeId.isBlank()) return null
        val key = keyOf(prefix, workId, episodeId)
        memory[key]?.let { return it }
        val stored = runCatching { prefsOf(context).getInt(key, -1) }.getOrDefault(-1)
        if (stored >= 0) {
            memory[key] = stored
            return stored
        }
        if (!migrateLegacy) return null
        val legacy = runCatching {
            legacyPrefsOf(context).getInt(LEGACY_KEY_PREFIX + workId + "_" + episodeId, -1)
        }.getOrDefault(-1)
        if (legacy >= 0) {
            save(context, workId, episodeId, legacy)
            return legacy
        }
        return null
    }

    /** 记下这一话读到第几页。先改内存再 apply()，不阻塞渲染线程。 */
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

    /** 把此刻攒下的页码合并成一次写盘。 */
    private fun drainToDisk(context: Context) {
        if (pending.isEmpty()) return
        val editor = runCatching { prefsOf(context).edit() }.getOrNull() ?: return
        pending.forEach { (key, page) ->
            editor.putInt(key, page)
            // 写盘期间又被改过的键：留着下一轮再写最新值，别用这一轮的旧页码盖回去
            pending.remove(key, page)
        }
        runCatching { editor.commit() }
    }

    /** 章节编辑器阅读页用整型键（小说 id + 章节 id），与轻小说的字符串键落在同一套存储里。 */
    fun read(context: Context, workId: Long, chapterId: Long): Int? =
        readWith(context, CHAPTER_KEY_PREFIX, workId.toString(), chapterId.toString(), migrateLegacy = false)

    /** 记下这一章读到第几页。 */
    fun save(context: Context, workId: Long, chapterId: Long, page: Int): Boolean =
        saveWith(context, CHAPTER_KEY_PREFIX, workId.toString(), chapterId.toString(), page)

    /** 把攒下的页码立即刷到盘上；退到后台时调用一次即可。写盘在后台线程，不阻塞调用方。 */
    fun flush(context: Context) {
        if (pending.isEmpty()) return
        val appContext = context.applicationContext
        runCatching { diskExecutor.execute { drainToDisk(appContext) } }
    }

    /** 只给诊断与测试用：清掉某一话的内存记录，下次读取重新走盘。 */
    fun forget(workId: String, episodeId: String) {
        memory.remove(keyOf(workId, episodeId))
    }
}
