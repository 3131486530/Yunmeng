package com.Yunmeng.love.core.update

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
    private val client: OkHttpClient = OkHttpClient(),
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun checkLatest(currentVersionName: String): UpdateResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Yunmeng-Android")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateResult.Failed("HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext UpdateResult.Failed("empty response")
                }
                val release = json.decodeFromString(ReleaseDto.serializer(), body)
                val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    ?: return@withContext UpdateResult.Failed("no apk asset")

                val remoteVersion = apkAsset.name.extractVersion()
                    ?: release.tagName.ifBlank { release.name }

                if (remoteVersion != null && compareVersions(remoteVersion, currentVersionName) > 0) {
                    UpdateResult.Available(
                        versionName = remoteVersion,
                        downloadUrl = apkAsset.downloadUrl,
                        releaseNotes = release.body,
                    )
                } else {
                    UpdateResult.UpToDate(remoteVersion ?: currentVersionName)
                }
            }
        } catch (error: Exception) {
            UpdateResult.Failed(error.message ?: error::class.java.simpleName)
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
    ) : UpdateResult

    data class UpToDate(val versionName: String) : UpdateResult

    data class Failed(val reason: String) : UpdateResult
}

@Serializable
private data class ReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    val assets: List<AssetDto> = emptyList(),
)

@Serializable
private data class AssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
)