package com.Yunmeng.love.core.reader

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.ConcurrentHashMap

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

    private fun keyOf(workId: String, episodeId: String): String =
        KEY_PREFIX + workId + "_" + episodeId

    /** 读这一话上次读到第几页；从没读过返回 null。同步返回，进入页面那一刻取到的就是准的。 */
    fun read(context: Context, workId: String, episodeId: String): Int? {
        if (workId.isBlank() || episodeId.isBlank()) return null
        val key = keyOf(workId, episodeId)
        memory[key]?.let { return it }
        val stored = runCatching { prefsOf(context).getInt(key, -1) }.getOrDefault(-1)
        if (stored >= 0) {
            memory[key] = stored
            return stored
        }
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
    fun save(context: Context, workId: String, episodeId: String, page: Int): Boolean {
        if (workId.isBlank() || episodeId.isBlank()) return false
        val safe = page.coerceAtLeast(0)
        val key = keyOf(workId, episodeId)
        memory[key] = safe
        return runCatching {
            prefsOf(context).edit().putInt(key, safe).apply()
            true
        }.getOrDefault(false)
    }

    /** 章节编辑器阅读页用整型键（小说 id + 章节 id），与轻小说的字符串键落在同一套存储里。 */
    fun read(context: Context, workId: Long, chapterId: Long): Int? =
        read(context, workId.toString(), chapterId.toString())

    /** 记下这一章读到第几页。 */
    fun save(context: Context, workId: Long, chapterId: Long, page: Int): Boolean =
        save(context, workId.toString(), chapterId.toString(), page)

    /** 把内存里攒下的页码立即刷到盘上；进程退到后台时调用一次即可。 */
    fun flush(context: Context) {
        runCatching { prefsOf(context).edit().commit() }
    }

    /** 只给诊断与测试用：清掉某一话的内存记录，下次读取重新走盘。 */
    fun forget(workId: String, episodeId: String) {
        memory.remove(keyOf(workId, episodeId))
    }
}
