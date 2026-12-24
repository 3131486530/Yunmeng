package com.Yunmeng.love.core.sync

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 极简 WebDAV 客户端，只覆盖同步需要的三个动作：读文件、写文件、探活。
 *
 * 坚果云等服务的应用密码走 Basic 认证，地址形如 https://dav.jianguoyun.com/dav/yunmeng/。
 */
class WebDavClient(
    private val client: OkHttpClient = defaultClient(),
) {

    /** 一份连接配置。[fileName] 是同步文件在远端目录下的名字。 */
    data class Config(
        val baseUrl: String,
        val username: String,
        val password: String,
        val fileName: String = DEFAULT_FILE_NAME,
    ) {
        val normalizedBaseUrl: String
            get() {
                val trimmed = baseUrl.trim()
                return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
            }

        val fileUrl: String get() = normalizedBaseUrl + fileName.trim().trimStart('/')

        companion object {
            const val DEFAULT_FILE_NAME = "yunmeng-sync.json"
        }
    }

    /** 读取远端快照文本；文件不存在返回 null。 */
    suspend fun download(config: Config): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = authorized(config)
                .url(config.fileUrl)
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> response.body.string()
                    response.code == 404 -> null
                    response.code == 401 || response.code == 403 -> throw SyncException("认证失败，请检查账号与应用密码")
                    else -> throw SyncException("读取远端文件失败：HTTP ${response.code}")
                }
            }
        }
    }

    /** 写入远端快照文本，目录不存在时先建目录。 */
    suspend fun upload(config: Config, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCollection(config)
            val body = content.toRequestBody(JSON_MEDIA_TYPE)
            val request = authorized(config)
                .url(config.fileUrl)
                .put(body)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw SyncException("上传失败：HTTP ${response.code}")
                }
            }
        }
    }

    /** 探活：对目录发一次 PROPFIND Depth: 0。 */
    suspend fun testConnection(config: Config): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val request = authorized(config)
                .url(config.normalizedBaseUrl)
                .header("Depth", "0")
                .method("PROPFIND", null)
                .build()
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful || response.code == 207 -> Unit
                    response.code == 401 || response.code == 403 -> throw SyncException("认证失败，请检查账号与应用密码")
                    response.code == 404 -> throw SyncException("远端目录不存在：${config.normalizedBaseUrl}")
                    else -> throw SyncException("连接失败：HTTP ${response.code}")
                }
            }
        }
    }

    private fun ensureCollection(config: Config) {
        val request = authorized(config)
            .url(config.normalizedBaseUrl)
            .method("MKCOL", null)
            .build()
        client.newCall(request).execute().close()
    }

    private fun authorized(config: Config): Request.Builder = Request.Builder()
        .header("Authorization", Credentials.basic(config.username, config.password))

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}

/** 同步过程中的可读失败原因，直接展示给用户。 */
class SyncException(message: String) : Exception(message)
