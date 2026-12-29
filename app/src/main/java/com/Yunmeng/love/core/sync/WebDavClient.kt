package com.Yunmeng.love.core.sync

import com.Yunmeng.love.core.net.YunmengHttp
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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

        val parsedBaseUrl: HttpUrl? get() = normalizedBaseUrl.toHttpUrlOrNull()

        /**
         * 实际使用的同步目录。
         *
         * 用户只填到服务根（例如坚果云的 https://dav.jianguoyun.com/dav/）时，
         * 自动落到子目录 [AUTO_FOLDER]，目录由上传流程自己建，不需要用户先去网页端建文件夹；
         * 用户已经指定了子目录（例如 .../dav/yunmeng/）时按用户给的来。
         */
        val folderUrl: String
            get() {
                val parsed = parsedBaseUrl ?: return normalizedBaseUrl
                val segments = parsed.pathSegments.filter { it.isNotEmpty() }
                if (segments.size > SERVICE_ROOT_DEPTH) return parsed.toString()
                val target = segments + AUTO_FOLDER
                return parsed.newBuilder()
                    .encodedPath("/" + target.joinToString("/") + "/")
                    .build()
                    .toString()
            }

        val fileUrl: String get() = folderUrl + fileName.trim().trimStart('/')

        companion object {
            const val DEFAULT_FILE_NAME = "yunmeng-sync.json"
            const val AUTO_FOLDER = "Yunmeng"

            /** 路径段数不超过它时认定为「只填了服务根」，需要补子目录。 */
            private const val SERVICE_ROOT_DEPTH = 1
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
                        if (collectionReadable(config)) {
                            null
                        } else {
                            val collectionCode = ensureCollection(config)
                            if (collectionAcceptable(collectionCode)) {
                                // 目录刚由这里建出来，远端还没有同步文件，按首次同步处理。
                                null
                            } else {
                                throw SyncException(describe(collectionCode, config.folderUrl))
                            }
                        }
                    }
                    response.code == 401 || response.code == 403 -> throw SyncException(describe(response.code, config.folderUrl))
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
                throw SyncException(describe(collectionCode, config.folderUrl))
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
                            describe(response.code, config.folderUrl)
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
                .url(config.folderUrl)
                .header("Depth", "0")
                .method("PROPFIND", null)
                .build()
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful || response.code == 207 -> Unit
                    // 目录还不存在时直接建出来，建成功同样说明地址与凭据可用。
                    response.code == 404 -> {
                        val collectionCode = ensureCollection(config)
                        if (!collectionAcceptable(collectionCode)) {
                            throw SyncException(describe(collectionCode, config.folderUrl))
                        }
                    }
                    else -> throw SyncException(describe(response.code, config.folderUrl))
                }
            }
        }
    }

    /**
     * 逐级创建同步目录，已存在的层级直接跳过。
     *
     * 服务根（例如 /dav/）本来就在，MKCOL 会返回 405，按已存在处理；
     * 目标子目录不存在时由这里建出来，用户不需要手动去网页端建文件夹。
     */
    private fun ensureCollection(config: Config): Int {
        val folder = config.folderUrl.toHttpUrlOrNull() ?: return -1
        val segments = folder.pathSegments.filter { it.isNotEmpty() }
        var lastCode = 0
        // 第一段是服务根（坚果云的 dav），它必然已存在，对它 MKCOL 会被拒；
        // 从第二段起逐级创建，避免因根目录被拒而中断真正的建目录动作。
        val startIndex = if (segments.size > 1) 1 else 0
        segments.forEachIndexed { index, _ ->
            if (index < startIndex) return@forEachIndexed
            val partial = segments.subList(0, index + 1)
            val url = folder.newBuilder()
                .encodedPath("/" + partial.joinToString("/") + "/")
                .build()
            val request = authorized(config)
                .url(url)
                .method("MKCOL", null)
                .build()
            lastCode = client.newCall(request).execute().use { response -> response.code }
            val acceptable = lastCode in 200..299 || lastCode == 301 || lastCode == 302 ||
                lastCode == 405 || lastCode == 409
            if (!acceptable) return lastCode
        }
        return lastCode
    }

    /** 目录可读则说明文件确实还不存在，可安全视为「首次同步」。 */
    private fun collectionReadable(config: Config): Boolean {
        val request = authorized(config)
            .url(config.folderUrl)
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
        404 -> "远端拒绝访问：$url 不存在且无法自动创建，通常是应用密码的授权范围不包含它。请把应用密码的访问范围设为「全部」，应用会自动在远端建好 Yunmeng 文件夹"
        405 -> "远端拒绝建目录（通常表示目录已存在）"
        409 -> "远端父目录不存在：$url"
        else -> "远端返回异常：HTTP $code（$url）"
    }

    private fun authorized(config: Config): Request.Builder = Request.Builder()
        .header("Authorization", Credentials.basic(config.username, config.password))

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = YunmengHttp.clientBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}

/** 同步过程中的可读失败原因，直接展示给用户。 */
class SyncException(message: String) : Exception(message)
