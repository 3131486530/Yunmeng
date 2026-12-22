package com.Yunmeng.love.core.kakuyomu

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

/** 轻小说榜单条目。 */
data class KakuyomuWork(
    val id: String,
    val rank: Int,
    val title: String,
    val author: String,
    val genre: String,
)

/**
 * kakuyomu 榜单抓取。
 *
 * 榜单页是服务端渲染的 HTML，名次写在带有 RankingWorkBox_rank 的容器里，
 * 作品卡片是名次容器的兄弟节点，因此按「名次容器 → 同条目内的作品卡片」成对取值，
 * 避免把推荐位上的作品错配到榜单名次。
 */
object KakuyomuClient {

    private const val BASE_URL = "https://kakuyomu.jp"
    private const val RANKING_PATH = "/rankings/all/weekly"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Mobile Safari/537.36"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val workIdPattern = Regex("/works/(\\d+)")

    suspend fun fetchWeeklyRanking(): List<KakuyomuWork> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(BASE_URL + RANKING_PATH)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ja,en;q=0.8")
            .header("Referer", "$BASE_URL/")
            .build()
        val html = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.string().orEmpty()
        }
        if (html.isBlank()) error("empty response")
        parseRanking(html)
    }

    private fun parseRanking(html: String): List<KakuyomuWork> {
        val document = Jsoup.parse(html, BASE_URL)
        val ranks = parseRanks(document)

        val collected = linkedMapOf<String, KakuyomuWork>()
        document.select("[class*=RankingWorkBox_workCard]").forEach { card ->
            val link = card.selectFirst("a[href^='/works/']") ?: return@forEach
            val workId = workIdPattern.find(link.attr("href"))?.groupValues?.get(1) ?: return@forEach
            val title = link.text().trim().ifEmpty { card.selectFirst("h3")?.text()?.trim().orEmpty() }
            if (title.isEmpty()) return@forEach
            val author = card.selectFirst("a[href^='/users/']")?.text()?.trim().orEmpty()
            val genre = card.select("[class*=genre], [class*=Genre]")
                .firstOrNull()?.text()?.trim().orEmpty()
            val rank = ranks[workId] ?: 0
            if (collected.containsKey(workId)) return@forEach
            collected[workId] = KakuyomuWork(
                id = workId,
                rank = rank,
                title = title,
                author = author,
                genre = genre,
            )
        }

        val ordered = collected.values.sortedWith(
            compareBy({ if (it.rank == 0) Int.MAX_VALUE else it.rank }, { it.title }),
        )
        return ordered.mapIndexed { index, work ->
            if (work.rank == 0) work.copy(rank = index + 1) else work
        }
    }

    /** 名次容器 → 同条目作品卡片的作品 ID 映射。 */
    private fun parseRanks(document: org.jsoup.nodes.Document): Map<String, Int> {
        val ranks = linkedMapOf<String, Int>()
        document.select("[class*=RankingWorkBox_rank]").forEach { mark ->
            val rank = mark.text().trim().toIntOrNull() ?: return@forEach
            var node: org.jsoup.nodes.Element? = mark.parent()
            var depth = 0
            while (depth < 4) {
                val current: org.jsoup.nodes.Element = node ?: break
                val cards = current.select("[class*=RankingWorkBox_workCard]")
                if (cards.size == 1) {
                    val href = cards.firstOrNull()?.selectFirst("a[href^='/works/']")?.attr("href").orEmpty()
                    val workId = workIdPattern.find(href)?.groupValues?.get(1)
                    if (workId != null) {
                        ranks.putIfAbsent(workId, rank)
                        return@forEach
                    }
                }
                node = current.parent()
                depth++
            }
        }
        return ranks
    }
}