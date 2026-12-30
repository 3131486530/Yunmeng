package com.Yunmeng.love.core.update

import com.Yunmeng.love.core.net.YunmengHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 应用内更新检测。与旧版保持一致：走 GitHub Releases 的固定 tag 查询最新自测包。
 */
class UpdateChecker(
    private val client: OkHttpClient = YunmengHttp.clientBuilder().build(),
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun checkLatest(currentVersionName: String): UpdateResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$LATEST_API?t=${System.currentTimeMillis()}")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Yunmeng-Android")
            .header("Cache-Control", "no-cache")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val reason = when (response.code) {
                        403, 429 -> "请求过于频繁，请稍后再试（HTTP ${response.code}）"
                        else -> "HTTP ${response.code}"
                    }
                    return@withContext UpdateResult.Failed(reason)
                }
                val body = response.body.string()
                if (body.isBlank()) {
                    return@withContext UpdateResult.Failed("empty response")
                }
                val release = json.decodeFromString(ReleaseDto.serializer(), body)
                val assets = loadAllAssets(release)
                val candidates = assets.mapNotNull { asset ->
                    asset.name.extractVersion()?.let { version -> asset to version }
                }
                if (candidates.isEmpty()) {
                    return@withContext UpdateResult.Failed("no apk asset")
                }
                val latest = candidates.maxWithOrNull { left, right -> compareVersions(left.second, right.second) }!!
                val remoteVersion = latest.second
                val apkAsset = latest.first

                if (compareVersions(remoteVersion, currentVersionName) > 0) {
                    UpdateResult.Available(
                        versionName = remoteVersion,
                        downloadUrl = proxyDownloadUrl(apkAsset.downloadUrl),
                        releaseNotes = release.body,
                        size = apkAsset.size,
                    )
                } else {
                    UpdateResult.UpToDate(remoteVersion)
                }
            }
        } catch (error: Exception) {
            UpdateResult.Failed(error.message ?: error::class.java.simpleName)
        }
    }

    /** 同一个 release 会不断追加新资产，必须拉全量列表再按版本号取最大，不能用列表首个 apk。 */
    private fun loadAllAssets(release: ReleaseDto): List<AssetDto> {
        if (release.id <= 0L) return release.assets
        val request = Request.Builder()
            .url(ASSETS_API.format(release.id))
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Yunmeng-Android")
            .header("Cache-Control", "no-cache")
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    release.assets
                } else {
                    val text = response.body.string()
                    if (text.isBlank()) {
                        release.assets
                    } else {
                        val list = json.decodeFromString(ASSETS_LIST, text)
                        list.ifEmpty { release.assets }
                    }
                }
            }
        } catch (error: Exception) {
            release.assets
        }
    }

    private fun String.extractVersion(): String? {
        // 期望形如 Yunmeng-5.4.0-android-arm64.apk
        val match = VERSION_IN_ASSET.find(this)
        return match?.groupValues?.getOrNull(1)
    }

    companion object {
        const val OWNER = "3131486530"
        const val REPO = "Yunmeng"
        const val RELEASE_TAG = "android-debug"

        val LATEST_API: String = "https://api.github.com/repos/$OWNER/$REPO/releases/tags/$RELEASE_TAG"

        private val ASSETS_API: String = "https://api.github.com/repos/$OWNER/$REPO/releases/%d/assets?per_page=100"

        private val ASSETS_LIST = kotlinx.serialization.builtins.ListSerializer(AssetDto.serializer())

        /** 下载走 gh-proxy 加速，避免国内直连 github release 下载失败。 */
        const val GH_PROXY: String = "https://gh-proxy.org"

        fun proxyDownloadUrl(url: String): String = when {
            url.isBlank() -> url
            url.startsWith("$GH_PROXY/") -> url
            else -> "$GH_PROXY/$url"
        }

        /** 代理失败时退回直连地址：代理丢包、限速时直连往往还能把整包拿下来。 */
        fun directDownloadUrl(url: String): String = when {
            url.isBlank() -> ""
            url.startsWith("$GH_PROXY/") -> url.removePrefix("$GH_PROXY/")
            else -> ""
        }

        private val VERSION_IN_ASSET = Regex("""(\d+(?:\.\d+){1,3})""")

        fun compareVersions(left: String, right: String): Int {
            val leftParts = left.split('.').mapNotNull { it.toIntOrNull() }
            val rightParts = right.split('.').mapNotNull { it.toIntOrNull() }
            val size = maxOf(leftParts.size, rightParts.size)
            for (index in 0 until size) {
                val l = leftParts.getOrElse(index) { 0 }
                val r = rightParts.getOrElse(index) { 0 }
                if (l != r) return l.compareTo(r)
            }
            return 0
        }
    }
}

sealed interface UpdateResult {
    data class Available(
        val versionName: String,
        val downloadUrl: String,
        val releaseNotes: String,
        /** 发布页上的资产字节数：代理不回 Content-Length 时用它核对下载是否完整，0 表示未知。 */
        val size: Long = 0L,
    ) : UpdateResult

    data class UpToDate(val versionName: String) : UpdateResult

    data class Failed(val reason: String) : UpdateResult
}

@Serializable
private data class ReleaseDto(
    val id: Long = 0L,
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    val assets: List<AssetDto> = emptyList(),
)

@Serializable
private data class AssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
    val size: Long = 0L,
)