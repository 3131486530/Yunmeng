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
                    // 文件不存在时服务端同样报 404，必须再探一次目录才能分辨
                    // 「第一次同步还没文件」与「目录没授权 / 填错地址」。
                    response.code == 404 -> {
                        if (collectionReadable(config)) null else throw SyncException(describe(404, config.normalizedBaseUrl))
                    }
                    response.code == 401 || response.code == 403 -> throw SyncException(describe(response.code, config.normalizedBaseUrl))
                    else -> throw SyncException("读取远端文件失败：HTTP ${response.code}（${config.fileUrl}）")
                }
            }
        }
    }

    /** 写入远端快照文本，目录不存在时先建目录。 */
    suspend fun upload(config: Config, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val collectionCode = ensureCollection(config)
            if (!collectionAcceptable(collectionCode)) {
                throw SyncException(describe(collectionCode, config.normalizedBaseUrl))
            }
            val body = content.toRequestBody(JSON_MEDIA_TYPE)
            val request = authorized(config)
                .url(config.fileUrl)
                .put(body)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw SyncException(
                        if (response.code == 404 || response.code == 401 || response.code == 403) {
                            describe(response.code, config.normalizedBaseUrl)
                        } else {
                            "上传失败：HTTP ${response.code}（${config.fileUrl}）"
                        },
                    )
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
                    else -> throw SyncException(describe(response.code, config.normalizedBaseUrl))
                }
            }
        }
    }

    /** 建目录：已存在（405/409）或已建好（201）都算通过，返回原始状态码交给调用方判定。 */
    private fun ensureCollection(config: Config): Int {
        val request = authorized(config)
            .url(config.normalizedBaseUrl)
            .method("MKCOL", null)
            .build()
        return client.newCall(request).execute().use { response -> response.code }
    }

    /** 目录可读则说明文件确实还不存在，可安全视为「首次同步」。 */
    private fun collectionReadable(config: Config): Boolean {
        val request = authorized(config)
            .url(config.normalizedBaseUrl)
            .header("Depth", "0")
            .method("PROPFIND", null)
            .build()
        return client.newCall(request).execute().use { response ->
            response.isSuccessful || response.code == 207
        }
    }

    private fun collectionAcceptable(code: Int): Boolean =
        code in 200..299 || code == 301 || code == 302 || code == 405 || code == 409

    /** 把 WebDAV 状态码翻成能直接照做的中文原因。 */
    private fun describe(code: Int, url: String): String = when (code) {
        401, 403 -> "认证失败或没有写入权限：坚果云的应用密码需要勾选「读写」权限，普通登录密码不可用"
        404 -> "远端目录不存在或应用密码无权访问：$url \n坚果云请在网页端新建该文件夹，并把应用密码的授权范围设为该文件夹"
        405 -> "远端拒绝建目录（通常表示目录已存在），请检查地址末尾的目录名"
        409 -> "远端父目录不存在：$url"
        else -> "远端返回异常：HTTP $code（$url）"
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
