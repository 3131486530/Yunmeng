package com.Yunmeng.love.core.crash

import android.content.Context
import android.os.Build
import android.util.Log
import com.Yunmeng.love.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃留证：开启 R8 之后堆栈是混淆名，真机闪退若不留痕就无法定位。
 * 这里只做最小动作——把最近若干条崩溃写入 filesDir/crash，然后交回原处理器，
 * 不改变系统既有的崩溃终止行为，也不吞异常。
 */
object CrashArchive {

    private const val DIR_NAME = "crash"
    private const val KEEP_FILES = 5
    private const val TAG = "CrashArchive"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { archive(app, thread, error) }
                .onFailure { Log.w(TAG, "archive failed", it) }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    /** 一条崩溃记录。 */
    data class Record(
        val name: String,
        val timeLabel: String,
        val content: String,
    )

    /** 返回最近一条崩溃记录，没有则返回 null。 */
    fun latest(context: Context): String? =
        crashDir(context).listFiles()
            ?.filter { it.isFile }
            ?.maxByOrNull { it.lastModified() }
            ?.let { runCatching { it.readText() }.getOrNull() }

    /** 按时间倒序返回全部崩溃记录，读取失败的文件直接跳过。 */
    fun records(context: Context): List<Record> {
        val files = crashDir(context).listFiles()?.filter { it.isFile } ?: return emptyList()
        val formatter = SimpleDateFormat("MM-dd HH:mm", Locale.US)
        return files
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                val content = runCatching { file.readText() }.getOrNull() ?: return@mapNotNull null
                Record(
                    name = file.name,
                    timeLabel = formatter.format(Date(file.lastModified())),
                    content = content,
                )
            }
    }

    /** 清空全部崩溃记录，返回删除的文件数量。 */
    fun clear(context: Context): Int {
        val files = crashDir(context).listFiles()?.filter { it.isFile } ?: return 0
        var removed = 0
        files.forEach { if (it.delete()) removed++ }
        return removed
    }

    private fun crashDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun archive(context: Context, thread: Thread, error: Throwable) {
        val dir = crashDir(context)
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val target = File(dir, "crash-$stamp-${thread.id}.txt")
        target.bufferedWriter().use { writer ->
            writer.write("version=${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE})")
            writer.newLine()
            writer.write("device=${Build.MANUFACTURER}/${Build.MODEL} sdk=${Build.VERSION.SDK_INT}")
            writer.newLine()
            writer.write("thread=${thread.name}")
            writer.newLine()
            writer.write("time=$stamp")
            writer.newLine()
            writer.newLine()
            writer.write(Log.getStackTraceString(error))
        }
        dir.listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.name }
            ?.drop(KEEP_FILES)
            ?.forEach { it.delete() }
    }
}
