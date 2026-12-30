package com.Yunmeng.love.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 自测包下载与应用内安装。下载到 cache/apk 后交由系统安装器处理。
 *
 * 下载这条路两头都不一定完整：加速代理丢包、连接中途断掉时，文件照样会落地。
 * 拿半个包去调系统安装器，用户看到的就是「解析软件包时出现问题」，还不给出原因。
 * 所以这里先下到 `.part`，按字节数与 ZIP 结尾记录核对，再让 PackageManager 真正解析一次，
 * 全过了才改名成正式文件名；任何一步不过就删掉重下，坏包永远进不了安装环节。
 */
class UpdateInstaller(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient(),
) {

    private val apkDir: File
        get() = File(context.cacheDir, "apk").apply { if (!exists()) mkdirs() }

    /**
     * 下载安装包。
     *
     * @param expectedSize 发布页上的资产字节数，0 表示未知；代理不回 Content-Length 时靠它判断是否下全。
     */
    suspend fun download(
        url: String,
        fileName: String,
        expectedSize: Long = 0L,
        onProgress: (Int) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        val target = File(apkDir, fileName)
        val part = File(apkDir, "$fileName.part")
        runCatching { part.delete() }
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Yunmeng-Android")
                .build()
            var written = 0L
            var total = 0L
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${response.code}"))
                }
                val body = response.body
                // 代理出错时常年 200 + 一页 HTML，长度对得上也装不了，先按 Content-Type 挡一次
                val type = body.contentType()?.toString().orEmpty().lowercase()
                if (type.contains("text/html") || type.contains("application/json")) {
                    return@withContext Result.failure(
                        IllegalStateException("下载地址返回的是网页而不是安装包，可能被下载代理拦截"),
                    )
                }
                total = body.contentLength().takeIf { it > 0L } ?: expectedSize
                body.byteStream().use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var lastPercent = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            written += read
                            if (total > 0L) {
                                val percent = ((written * 100) / total).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }
            // 长度核对：有期望值就按期望值，没有就按响应头，两个都没有则只靠后面的结构校验
            if (total > 0L && written != total) {
                part.delete()
                return@withContext Result.failure(
                    IllegalStateException("安装包没下完整（$written/$total 字节），请重试"),
                )
            }
            if (total > 0L) onProgress(100)
            val breakage = inspect(part)
            if (breakage != null) {
                part.delete()
                return@withContext Result.failure(IllegalStateException(breakage))
            }
            // 校验通过再落到正式文件名：中途失败的半成品不会顶替上一份能装的包
            runCatching { target.delete() }
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            Result.success(target)
        } catch (error: Exception) {
            runCatching { part.delete() }
            Result.failure(error)
        }
    }

    /** 已下载完成的同名安装包；空文件、坏包都视为无效，删掉让下次重下。 */
    fun cachedApk(fileName: String): File? {
        val file = File(apkDir, fileName)
        if (!file.isFile) return null
        if (inspect(file) != null) {
            runCatching { file.delete() }
            return null
        }
        return file
    }

    /** 丢掉某个安装包（含下载中的半成品），下次点下载会重新拉一遍。 */
    fun discard(fileName: String) {
        runCatching { File(apkDir, fileName).delete() }
        runCatching { File(apkDir, "$fileName.part").delete() }
    }

    /**
     * 检查一个文件能不能当 APK 用，返回 null 表示没问题，否则是可读的失败原因。
     *
     * 三层：字节数够不够 → ZIP 结尾有没有中央目录记录 → PackageManager 能不能解析出本应用包名。
     * 只判断「文件非空」是不够的，代理截断出来的半个包同样非空。
     */
    fun inspect(file: File): String? {
        val length = file.length()
        if (!file.isFile || length <= 0L) return "安装包是空文件"
        if (length < MIN_APK_BYTES) return "安装包只有 $length 字节，明显没下完整"
        if (!hasZipEndRecord(file)) return "安装包结尾的目录记录缺失，文件被截断了"
        val info = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        }.getOrNull() ?: return "安装包解析失败，文件已损坏"
        if (info.packageName != context.packageName) {
            return "下载到的是另一个应用的安装包（${info.packageName}）"
        }
        return null
    }

    /** ZIP 的中央目录记录（EOCD）在文件尾部，缺了它系统一定解析不了。 */
    private fun hasZipEndRecord(file: File): Boolean = runCatching {
        val length = file.length()
        if (length < EOCD_MIN_BYTES) return false
        val tailSize = minOf(EOCD_SCAN_BYTES, length).toInt()
        val tail = ByteArray(tailSize)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(length - tailSize)
            raf.readFully(tail)
        }
        var index = tail.size - EOCD_MIN_BYTES
        while (index >= 0) {
            if (tail[index] == 0x50.toByte() &&
                tail[index + 1] == 0x4B.toByte() &&
                tail[index + 2] == 0x05.toByte() &&
                tail[index + 3] == 0x06.toByte()
            ) {
                return true
            }
            index--
        }
        false
    }.getOrDefault(false)

    /** 清理安装包目录里除 keep 以外的历史安装包，返回清理数量。 */
    fun clearStaleApks(keep: File? = null): Int {
        val files = apkDir.listFiles() ?: return 0
        var removed = 0
        files.forEach { file ->
            if (file.isFile && file.name != keep?.name && file.delete()) {
                removed++
            }
        }
        return removed
    }

    fun canInstallPackages(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                .setData(Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                // 部分机型没有这个设置页，点不到就算了
            }
        }
    }

    /** 调起系统安装器；包里解析不出本应用时直接报错，不让用户对着「解析软件包出现问题」猜。 */
    fun install(apk: File): Result<Unit> = runCatching {
        inspect(apk)?.let { reason ->
            apk.delete()
            throw IllegalStateException(reason)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private companion object {
        /** 正常自测包 6MB 上下，低于 1MB 的一律当没下完。 */
        const val MIN_APK_BYTES = 1L * 1024L * 1024L

        /** ZIP 注释最长 65535 字节，EOCD 就在这最后一段里。 */
        const val EOCD_SCAN_BYTES = 65_557L

        const val EOCD_MIN_BYTES = 22
    }
}
