package com.Yunmeng.love.core.reader

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 阅读位置的 append-only 日志。
 *
 * 为什么不再用 SharedPreferences：SP 是整份 XML 一次性序列化，改一个页码就要把同一份文件里
 * 所有话的页码重新拼一遍。一本书记了几十话之后，每轮落盘都在重复写几千字节里的一小部分，
 * 写放大随阅读量线性增长，后台线程虽然不卡帧，但闪存写入与 IO 抢占是实打实的。
 *
 * 现在每轮落盘只追加若干行「键 制表符 页码」，写多少算多少，不再重写历史。行数涨到存活键数
 * 两倍以上时，在落盘线程上把当前全量重写一次并原子替换，日志不会无限增长。
 *
 * 读路径仍然同步：进程首次读某话页码时把日志整体读进内存（只有几百行），之后全部命中内存，
 * 不依赖异步任务是否被系统掐掉。
 */
internal object ReaderPositionLog {

    private const val FILE_NAME = "reader_position.log"

    /** 5.13.5 及更早版本的存放位置，只在升级后首次加载时读一次。 */
    private const val PREFS_NAME = "reader_position_v2"
    private const val LEGACY_PREFS_NAME = "kakuyomu_episode_page"
    private const val LEGACY_KEY_PREFIX = "p_"
    private const val KEY_PREFIX = "pos2_"

    /** 压缩阈值：多余行超过存活键数两倍再加这个余量时才重写。 */
    private const val COMPACT_SLACK = 256

    private const val MAX_KEY_LENGTH = 160

    @Volatile
    private var logFile: File? = null

    /** 日志文件当前行数，只在落盘线程与首次加载时维护。 */
    @Volatile
    private var appendedRows = 0

    fun logFileOf(context: Context): File {
        logFile?.let { return it }
        return synchronized(this) {
            logFile ?: File(context.applicationContext.filesDir, FILE_NAME).also { logFile = it }
        }
    }

    /**
     * 读出磁盘上的全部页码。
     *
     * 日志文件不存在时视为升级后的首次启动，从旧的 SharedPreferences 全量搬一次：
     * 章节编辑器页码（ch3_）与轻小说页码（pos2_）原样搬，更早版本的 p_ 键映射成 pos2_ 键。
     * 搬完立刻落成日志文件，下次启动就不必再碰 SP。
     */
    fun loadAll(context: Context): Map<String, Int> {
        val target = logFileOf(context)
        if (target.isFile) {
            val parsed = parse(target)
            appendedRows = parsed.second
            return parsed.first
        }
        val migrated = migrateFromPrefs(context)
        val written = runCatching {
            target.parentFile?.mkdirs()
            if (migrated.isEmpty()) {
                target.createNewFile()
            } else {
                FileOutputStream(target).use { out ->
                    writeLines(out, migrated.map { it.key to it.value })
                }
            }
        }.isSuccess
        appendedRows = if (written) migrated.size else 0
        return migrated
    }

    /**
     * 追加一轮页码。
     *
     * [live] 是当前进程内的全部页码，用于判断日志是否需要压缩，也是压缩时重写的内容。
     * 只允许落盘线程调用，行计数与压缩都按单线程前提维护。
     */
    fun append(context: Context, batch: List<Pair<String, Int>>, live: Map<String, Int>) {
        if (batch.isEmpty()) return
        val usable = batch.filter { (key, page) -> isKeySafe(key) && page >= 0 }
        if (usable.isEmpty()) return
        val target = logFileOf(context)
        val ok = runCatching {
            target.parentFile?.mkdirs()
            FileOutputStream(target, true).use { out ->
                writeLines(out, usable)
                out.flush()
                out.fd.sync()
            }
        }.isSuccess
        if (!ok) return
        appendedRows += usable.size
        if (appendedRows > live.size * 2 + COMPACT_SLACK) compact(target, live)
    }

    /** 把当前全量写成一份新文件再原子替换，让日志回到「一话一行」。 */
    private fun compact(target: File, live: Map<String, Int>) {
        val entries = live.entries.filter { (key, page) -> isKeySafe(key) && page >= 0 }
        if (entries.isEmpty()) return
        val temp = File(target.parentFile, target.name + ".compact")
        val ok = runCatching {
            FileOutputStream(temp).use { out ->
                writeLines(out, entries.map { it.key to it.value })
                out.flush()
                out.fd.sync()
            }
            moveAtomically(temp, target)
        }.isSuccess
        if (ok) {
            appendedRows = entries.size
        } else {
            runCatching { temp.delete() }
        }
    }

    private fun moveAtomically(source: File, target: File) {
        val moved = runCatching {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        }.isSuccess
        if (moved) return
        runCatching {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun writeLines(out: FileOutputStream, entries: List<Pair<String, Int>>) {
        val builder = StringBuilder(entries.size * 24)
        entries.forEach { (key, page) ->
            builder.append(key).append('\t').append(page).append('\n')
        }
        out.write(builder.toString().toByteArray(Charsets.UTF_8))
    }

    /**
     * 解析日志，同一键后写的行覆盖先写的行。
     *
     * 末尾没有换行的残行一律丢弃：进程被杀时最后一条可能只写了一半，
     * 半行里截断出来的页码比丢失这一行更糟，宁可少记一页也不能记成另一个页码。
     */
    private fun parse(file: File): Pair<Map<String, Int>, Int> {
        val bytes = runCatching { file.readBytes() }.getOrNull()
        if (bytes == null || bytes.isEmpty()) return emptyMap<String, Int>() to 0
        val segments = String(bytes, Charsets.UTF_8).split('\n').dropLast(1)
        val result = HashMap<String, Int>(segments.size.coerceAtLeast(4))
        var rows = 0
        segments.forEach { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0 || tab > MAX_KEY_LENGTH) return@forEach
            val key = line.substring(0, tab)
            if (!isKeySafe(key)) return@forEach
            val page = line.substring(tab + 1).trim().toIntOrNull() ?: return@forEach
            if (page < 0) return@forEach
            result[key] = page
            rows++
        }
        return result to rows
    }

    private fun migrateFromPrefs(context: Context): Map<String, Int> {
        val migrated = HashMap<String, Int>()
        val appContext = context.applicationContext
        runCatching {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .all
                .forEach { (key, value) ->
                    if (value is Int && value >= 0 && isKeySafe(key)) migrated[key] = value
                }
        }
        runCatching {
            appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                .all
                .forEach { (key, value) ->
                    if (value !is Int || value < 0) return@forEach
                    if (!key.startsWith(LEGACY_KEY_PREFIX)) return@forEach
                    val mapped = KEY_PREFIX + key.substring(LEGACY_KEY_PREFIX.length)
                    if (isKeySafe(mapped)) migrated.putIfAbsent(mapped, value)
                }
        }
        return migrated
    }

    private fun isKeySafe(key: String): Boolean = key.isNotEmpty() &&
        key.length <= MAX_KEY_LENGTH &&
        key.none { it == '\t' || it == '\n' || it == '\r' }
}
