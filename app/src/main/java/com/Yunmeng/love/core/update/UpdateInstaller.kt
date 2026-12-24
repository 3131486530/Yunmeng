package com.Yunmeng.love.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 自测包下载与应用内安装。下载到 cache/apk 后交由系统安装器处理。
 */
class UpdateInstaller(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient(),
) {

    private val apkDir: File
        get() = File(context.cacheDir, "apk").apply { if (!exists()) mkdirs() }

    suspend fun download(
        url: String,
        fileName: String,
        onProgress: (Int) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Yunmeng-Android")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${response.code}"))
                }
                val body = response.body
                val total = body.contentLength()
                val target = File(apkDir, fileName)
                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var written = 0L
                        var lastPercent = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            written += read
                            if (total > 0) {
                                val percent = ((written * 100) / total).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                }
                Result.success(target)
            }
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /** 已下载完成的同名安装包；空文件视为无效，需要重新下载。 */
    fun cachedApk(fileName: String): File? =
        File(apkDir, fileName).takeIf { it.isFile && it.length() > 0L }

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

    fun install(apk: File): Result<Unit> = runCatching {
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
}
