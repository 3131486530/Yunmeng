package com.Yunmeng.love.core.kakuyomu

import com.Yunmeng.love.core.net.YunmengHttp
import java.util.LinkedHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup

/** 轻小说作品条目：榜单与搜索结果共用，[rank] 为 0 表示没有名次（搜索结果）。 */
data class KakuyomuWork(
    val id: String,
    val rank: Int,
    val title: String,
    val author: String,
    val genre: String,
    val introduction: String = "",
    val episodeCount: Int = 0,
    val characterCount: Int = 0,
    val serialStatusLabel: String = "",
    val updatedAt: String? = null,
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
    /** 榜单满页条数：站点一页给 100 条。 */
    private const val RANKING_PAGE_SIZE = 100
    /** 站点缓存里榜单查询的键名前缀，完整键还带着 first/period 这些查询参数。 */
    private const val RANKED_WORKS_KEY = "rankedWorks"
    /** 站点缓存里搜索查询的键名前缀，完整键还带着 query/order 这些查询参数。 */
    private const val SEARCH_WORKS_KEY = "searchWorks"
    /** 搜索满页条数：站点一页给 20 条。 */
    private const val SEARCH_PAGE_SIZE = 20
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Mobile Safari/537.36"

    private val client: OkHttpClient by lazy {
        YunmengHttp.clientBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /** 标签作品页满页条数：站点一页给 50 部，满页才认为可能还有下一页。 */
    private const val TAG_WORKS_PAGE_SIZE = 50
    private val workIdPattern = Regex("/works/(\\d+)")

    /**
     * 拉一页作品：关键词为空走排行榜，否则走搜索结果。
     *
     * 站点把题材与周期放在路径里（/rankings/{题材}/{周期}），篇幅走 work_variation；
     * 搜索走 /search，排序走 order，相关度是默认排序不传参数。
     */
    suspend fun fetchFeed(
        keyword: String = "",
        page: Int = 1,
        genre: KakuyomuRankingGenre = KakuyomuRankingGenre.All,
        period: KakuyomuRankingPeriod = KakuyomuRankingPeriod.Weekly,
        length: KakuyomuRankingLength = KakuyomuRankingLength.Long,
        order: KakuyomuSearchOrder = KakuyomuSearchOrder.Relevance,
    ): KakuyomuFeedPage = withContext(Dispatchers.IO) {
        val trimmed = keyword.trim()
        val ranked = trimmed.isEmpty()
        val url = if (ranked) {
            (BASE_URL + "/rankings/" + genre.value + "/" + period.value).toHttpUrl().newBuilder()
                .addQueryParameter("work_variation", length.value)
                .addQueryParameter("page", page.toString())
                .build()
        } else {
            (BASE_URL + "/search").toHttpUrl().newBuilder()
                .addQueryParameter("q", trimmed)
                .apply { if (order.value.isNotEmpty()) addQueryParameter("order", order.value) }
                .addQueryParameter("page", page.toString())
                .build()
        }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ja,en;q=0.8")
            .header("Referer", "$BASE_URL/")
            .build()
        val html = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body.string()
        }
        if (html.isBlank()) error("empty response")
        val cachedFeed = parseCachedFeed(
            html = html,
            queryKey = if (ranked) RANKED_WORKS_KEY else SEARCH_WORKS_KEY,
            page = page,
            ranked = ranked,
        )
        val works = cachedFeed?.first ?: parseFeed(html, ranked)
        KakuyomuFeedPage(
            works = works,
            page = page,
            hasNextPage = cachedFeed?.second
                ?: (works.size >= if (ranked) RANKING_PAGE_SIZE else SEARCH_PAGE_SIZE),
        )
    }

    /**
     * 解析一页作品：榜单与搜索页共用站点页面的 Apollo 缓存，扫 `Work:` 节点取作品。
     *
     * 榜单页额外从 DOM 上取名次，名次取不到的作品不算榜单条目；
     * 搜索结果没有名次，保持站点给的顺序。
     */
    private fun parseFeed(html: String, ranked: Boolean): List<KakuyomuWork> {
        val state = apolloStateOf(nextPageProps(html)) ?: return emptyList()
        val ranks = if (ranked) parseRanks(Jsoup.parse(html, BASE_URL)) else emptyMap()

        val collected = mutableListOf<KakuyomuWork>()
        val seen = mutableSetOf<String>()
        val keys = state.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (!key.startsWith("Work:")) continue
            val work = state.optJSONObject(key) ?: continue
            val workId = work.optString("id").ifEmpty { key.removePrefix("Work:") }
            if (workId.isEmpty() || !seen.add(workId)) continue
            val rank = ranks[workId]
            if (ranked && ranks.isNotEmpty() && rank == null) continue
            val title = work.optString("title")
            if (title.isEmpty()) continue
            collected.add(
                KakuyomuWork(
                    id = workId,
                    rank = rank ?: 0,
                    title = title,
                    author = authorOf(state, work),
                    genre = work.optString("genre"),
                    introduction = work.optString("introduction"),
                    episodeCount = work.optInt("publicEpisodeCount"),
                    characterCount = work.optInt("totalCharacterCount"),
                    serialStatusLabel = serialStatusLabelOf(work.optString("serialStatus")),
                    updatedAt = work.optString("lastEpisodePublishedAt").takeIf { it.isNotEmpty() },
                ),
            )
        }
        if (!ranked) return collected
        return collected.sortedBy { if (it.rank == 0) Int.MAX_VALUE else it.rank }
    }

    /**
     * 结果列表优先从页面内嵌的 Apollo 缓存里读。
     *
     * 站点把这一页的查询结果整段写进 `__APOLLO_STATE__`：榜单的 nodes 顺序就是名次，
     * `pageInfo.hasNextPage` 直接说有没有下一页。这比在 DOM 上按名次容器找兄弟节点稳
     * （站点改类名不影响名次，推荐位也不会混进来），也比「这页是否满 100 条」的猜测准，
     * 最后一页正好满页时不会再多请求一次空页。
     *
     * 缓存里没有对应查询时返回 null，由 [parseFeed] 的 DOM 方案兜底。
     */
    private fun parseCachedFeed(
        html: String,
        queryKey: String,
        page: Int,
        ranked: Boolean,
    ): Pair<List<KakuyomuWork>, Boolean>? {
        val state = apolloStateOf(nextPageProps(html)) ?: return null
        val root = state.optJSONObject("ROOT_QUERY") ?: return null
        val cachedKey = root.keys().asSequence().firstOrNull { it.startsWith(queryKey) } ?: return null
        val cached = root.optJSONObject(cachedKey) ?: return null
        val nodes = cached.optJSONArray("nodes") ?: return null
        if (nodes.length() == 0) return null

        val offset = if (ranked) (page - 1).coerceAtLeast(0) * RANKING_PAGE_SIZE else 0
        val collected = mutableListOf<KakuyomuWork>()
        val seen = mutableSetOf<String>()
        for (index in 0 until nodes.length()) {
            val work = deref(state, nodes.opt(index)) ?: continue
            val workId = work.optString("id")
            if (workId.isEmpty() || !seen.add(workId)) continue
            val title = work.optString("title")
            if (title.isEmpty()) continue
            collected.add(
                KakuyomuWork(
                    id = workId,
                    rank = if (ranked) offset + index + 1 else 0,
                    title = title,
                    author = authorOf(state, work),
                    genre = work.optString("genre"),
                    introduction = work.optString("introduction"),
                    episodeCount = work.optInt("publicEpisodeCount"),
                    characterCount = work.optInt("totalCharacterCount"),
                    serialStatusLabel = serialStatusLabelOf(work.optString("serialStatus")),
                    updatedAt = work.optString("lastEpisodePublishedAt").takeIf { it.isNotEmpty() },
                ),
            )
        }
        if (collected.isEmpty()) return null
        val pageInfo = cached.optJSONObject("pageInfo")
        val hasNext = pageInfo?.optBoolean("hasNextPage")
            ?: (collected.size >= if (ranked) RANKING_PAGE_SIZE else SEARCH_PAGE_SIZE)
        return collected to hasNext
    }

    private fun authorOf(state: JSONObject, work: JSONObject): String {
        val author = deref(state, work.opt("author"))
        val name = author?.optString("activityName").orEmpty()
            .ifEmpty { author?.optString("name").orEmpty() }
        if (name.isNotEmpty()) return name
        return work.optString("alternateAuthorName").ifEmpty { "作者不明" }
    }

    private fun serialStatusLabelOf(status: String): String = when (status) {
        "RUNNING" -> "连载中"
        "COMPLETED" -> "完结"
        "SUSPENDED" -> "休载中"
        "CLOSED" -> "公开结束"
        else -> status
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

    /**
     * 作品详情：详情字段与完整章节目录都走站点 GraphQL，一次往返同时拿到。
     *
     * 结果做了一次最近最少使用缓存：详情页打开某话再返回时不必重拉目录。
     */
    suspend fun fetchWorkDetail(workId: String): KakuyomuWorkDetail {
        detailCache[workId]?.let { return it }
        // 网络请求排在 IO，JSON 解析是纯计算，排到 Default，不占 IO 线程池。
        val data = withContext(Dispatchers.IO) {
            postGraphql(WORK_DETAIL_QUERY, JSONObject().put("id", workId))
        }
        val detail = withContext(Dispatchers.Default) {
            val work = data.optJSONObject("work")
                ?: throw KakuyomuException(MESSAGE_WORK_MISSING)
            parseWorkDetail(work)
        }
        detailCache[workId] = detail
        return detail
    }

    /** 章节正文：站点把正文按段落放在章节页的 .widget-episodeBody 里。 */
    suspend fun fetchEpisodeText(workId: String, episodeId: String): String {
        // 正文页 HTML 最大，Jsoup 解析开销集中在 Default 上，IO 线程只负责把字节拉回来。
        val html = withContext(Dispatchers.IO) { getText("/works/$workId/episodes/$episodeId") }
        val text = withContext(Dispatchers.Default) { parseEpisodeBody(html) }
        if (text.isBlank()) throw KakuyomuException(MESSAGE_EPISODE_EMPTY)
        return text
    }

    /** 目录里展平后的全部话，复用详情缓存，不再单独请求。 */
    suspend fun fetchAllEpisodes(workId: String): List<KakuyomuEpisode> =
        fetchWorkDetail(workId).episodes

    /**
     * 一话正文与相邻话：正文来自章节页，前后话从详情目录里定位。
     *
     * 目录取不到不影响正文展示，只是没有上下话按钮。
     */
    suspend fun fetchEpisodeContent(workId: String, episodeId: String): KakuyomuEpisodeContent {
        val text = fetchEpisodeText(workId, episodeId)
        val episodes = runCatching { fetchAllEpisodes(workId) }.getOrDefault(emptyList())
        val index = episodes.indexOfFirst { it.id == episodeId }
        return KakuyomuEpisodeContent(
            title = episodes.getOrNull(index)?.title.orEmpty(),
            text = text,
            previous = if (index > 0) episodes[index - 1] else null,
            next = if (index >= 0) episodes.getOrNull(index + 1) else null,
            index = index,
        )
    }

    /**
     * 本话的读者应援评论。
     *
     * 站点把评论放在章节页的 `episode_comments_panel` 片段里，单独请求这个片段即可，
     * 一次拿到第一页（最多 20 条）；作者关闭评论时片段里没有评论，返回空列表。
     */
    suspend fun fetchEpisodeComments(workId: String, episodeId: String): List<KakuyomuEpisodeComment> {
        if (workId.isBlank() || episodeId.isBlank()) return emptyList()
        val html = withContext(Dispatchers.IO) {
            getText("/works/$workId/episodes/$episodeId/episode_comments_panel")
        }
        return withContext(Dispatchers.Default) { parseEpisodeComments(html) }
    }

    private fun parseEpisodeComments(html: String): List<KakuyomuEpisodeComment> {
        if (html.isBlank()) return emptyList()
        val document = Jsoup.parse(html, BASE_URL)
        return document.select("div.widget-cheerComment").mapNotNull { node ->
            val authorLink = node.selectFirst("div.widget-cheerComment-signature a[href^='/users/']")
            val authorName = authorLink?.text()?.trim().orEmpty().trimStart('@')
            val body = node.selectFirst("div.widget-cheerComment-content div.widget-cheerComment-body")
            val text = commentTextOf(body)
            if (authorName.isEmpty() && text.isEmpty()) return@mapNotNull null
            KakuyomuEpisodeComment(
                id = node.id().ifBlank { authorName + text.take(8) },
                authorName = authorName.ifBlank { "読者" },
                authorScreenName = screenNameOf(authorLink?.attr("href")),
                dateText = node.selectFirst("div.widget-cheerComment-datePublished")?.text()
                    ?.replace(Regex("\\s+"), " ")?.trim().orEmpty(),
                text = text,
                reply = parseCommentReply(node.selectFirst("div.widget-cheerComment-reply")),
            )
        }
    }

    private fun parseCommentReply(node: org.jsoup.nodes.Element?): KakuyomuCommentReply? {
        if (node == null) return null
        val authorLink = node.selectFirst("a[href^='/users/']")
        val text = commentTextOf(node.selectFirst("div.widget-cheerComment-body"))
        if (text.isEmpty()) return null
        val authorName = authorLink?.text()?.trim().orEmpty().trimStart('@')
        val dateText = node.selectFirst("p.widget-cheerComment-buttons > span > span")?.text()
            ?.trim().orEmpty()
        return KakuyomuCommentReply(
            authorName = authorName.ifBlank { "作者" },
            authorScreenName = screenNameOf(authorLink?.attr("href")),
            dateText = dateText,
            text = text,
        )
    }

    /** 评论正文：一条 <p> 一行，<br> 也按换行算，空行保留作者的语气停顿但不留首尾空白。 */
    private fun commentTextOf(node: org.jsoup.nodes.Element?): String {
        if (node == null) return ""
        val paragraphs = node.select("p[itemprop=text]")
            .map { nodeText(it).replace('\u00a0', ' ').trim() }
            .filter { it.isNotEmpty() }
        return if (paragraphs.isEmpty()) nodeText(node).trim() else paragraphs.joinToString("\n")
    }

    /** `/users/hoge` 取出 `hoge`，取不到返回空串。 */
    private fun screenNameOf(href: String?): String {
        val path = href.orEmpty().trim()
        val mark = path.indexOf("/users/")
        if (mark < 0) return ""
        return path.substring(mark + "/users/".length).trimEnd('/').substringBefore('?')
    }

    private fun parseWorkDetail(work: JSONObject): KakuyomuWorkDetail {
        val author = work.optJSONObject("author")
        val screenName = author?.optString("name").orEmpty().trim()
        val authorName = author?.optString("activityName").orEmpty().trim().ifBlank {
            screenName.ifBlank { "作者不明" }
        }
        val tags = mutableListOf<String>()
        work.optJSONArray("tagLabels")?.let { array ->
            for (index in 0 until array.length()) {
                val tag = array.optString(index).trim()
                if (tag.isNotEmpty()) tags += tag
            }
        }
        val chapters = mutableListOf<KakuyomuChapterGroup>()
        val episodes = mutableListOf<KakuyomuEpisode>()
        work.optJSONArray("tableOfContents")?.let { tableOfContents ->
            for (index in 0 until tableOfContents.length()) {
                val group = tableOfContents.optJSONObject(index) ?: continue
                val groupTitle = group.optJSONObject("chapter")
                    ?.optString("title").orEmpty().trim().ifEmpty { null }
                val unions = group.optJSONArray("episodeUnions") ?: continue
                val groupEpisodes = mutableListOf<KakuyomuEpisode>()
                for (unionIndex in 0 until unions.length()) {
                    val node = unions.optJSONObject(unionIndex) ?: continue
                    // 联合类型里可能夹带非 Episode 的节点，只收 Episode
                    if (node.optString("__typename") != "Episode") continue
                    val episodeId = node.optString("id").trim()
                    if (episodeId.isEmpty()) continue
                    groupEpisodes += KakuyomuEpisode(
                        id = episodeId,
                        title = node.optString("title").trim(),
                        publishedAt = node.optString("publishedAt").trim().ifEmpty { null },
                    )
                }
                if (groupEpisodes.isEmpty()) continue
                chapters += KakuyomuChapterGroup(title = groupTitle, episodes = groupEpisodes)
                episodes += groupEpisodes
            }
        }
        return KakuyomuWorkDetail(
            id = work.optString("id").trim(),
            title = work.optString("title").trim(),
            catchphrase = work.optString("catchphrase").trim(),
            introduction = work.optString("introduction").trim(),
            authorName = authorName,
            authorScreenName = screenName,
            episodeCount = work.optInt("publicEpisodeCount"),
            characterCount = work.optInt("totalCharacterCount"),
            updatedAt = work.optString("lastEpisodePublishedAt").trim().ifEmpty { null },
            tags = tags,
            chapters = chapters,
            episodes = episodes,
        )
    }

    /** 正文解析：一段一行，中间的空段落是作者的分段意图，原样保留。 */
    private fun parseEpisodeBody(html: String): String {
        if (html.isBlank()) return ""
        val body = Jsoup.parse(html, BASE_URL).selectFirst(".widget-episodeBody") ?: return ""
        val paragraphs = body.select("p")
        if (paragraphs.isEmpty()) return nodeText(body).trim()
        val lines = paragraphs.map { nodeText(it).replace('\u00a0', ' ').trimEnd().trim() }
        return lines.dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }.joinToString("\n")
    }

    /** 拼纯文本：rt/rp 是注音，读起来会重复，直接丢掉；br 视为换行。 */
    private fun nodeText(node: org.jsoup.nodes.Node): String {
        if (node is org.jsoup.nodes.TextNode) return node.text()
        if (node !is org.jsoup.nodes.Element) {
            return node.childNodes().joinToString(separator = "") { child -> nodeText(child) }
        }
        val tag = node.normalName()
        if (tag == "rt" || tag == "rp") return ""
        if (tag == "br") return "\n"
        return node.childNodes().joinToString(separator = "") { child -> nodeText(child) }
    }

    /**
     * 作品页顶部的书籍化作品。
     *
     * 站点只把这份信息写在作品页 HTML 的缓存里，取不到就当这部没出过书，不打扰目录展示。
     */
    suspend fun fetchWorkPublications(workId: String): List<KakuyomuPublication> =
        withContext(Dispatchers.IO) {
            if (workId.isBlank()) return@withContext emptyList()
            publicationsCache[workId]?.let { return@withContext it }
            val result = runCatching {
                parseWorkPublications(html = getText("/works/$workId"), workId = workId)
            }.getOrDefault(emptyList())
            if (result.isNotEmpty()) publicationsCache[workId] = result
            result
        }

    /** 书籍化详情页：页面里带全出版信息、原作与相关书籍，不需要二次请求。 */
    suspend fun fetchPublicationDetail(slug: String): KakuyomuPublicationDetail =
        withContext(Dispatchers.IO) {
            if (slug.isBlank()) throw KakuyomuException(MESSAGE_PUBLICATION_MISSING)
            val html = getText("/publication/entry/$slug")
            parsePublicationDetail(html) ?: throw KakuyomuException(MESSAGE_PUBLICATION_MISSING)
        }

    /**
     * 书籍化作品列表：题材与介质都交给服务端筛，`totalCount` 才是该分类的真实件数。
     *
     * 分页沿用站点游标：`after` 是「已跳过件数」的 base64 串，翻第 N 页就传 (N-1)*40。
     */
    suspend fun fetchPublications(
        genre: KakuyomuPublicationGenre = KakuyomuPublicationGenre.All,
        kind: KakuyomuPublicationKind? = null,
        page: Int = 1,
    ): KakuyomuPublicationFeed = withContext(Dispatchers.IO) {
        val safePage = if (page < 1) 1 else page
        val cursor = ((safePage - 1) * PUBLICATION_PAGE_SIZE).toString()
        val after = java.util.Base64.getEncoder().encodeToString(cursor.toByteArray(Charsets.UTF_8))
        val args = mutableListOf<String>()
        args.add("first: $PUBLICATION_PAGE_SIZE")
        args.add("after: \"$after\"")
        genre.graphqlValue?.let { args.add("genre: $it") }
        // 介质筛也给服务端做，本地筛会把 totalCount 说成全部介质的件数
        kind?.let { args.add("kind: ${it.value}") }
        val query = "query { mediaFranchisedWorks(" + args.joinToString(", ") + ") {" +
            " totalCount pageInfo { hasNextPage }" +
            " nodes { slug kind title catchphrase releasedAt thumbnail { src } authors { name } }" +
            " } }"
        val data = postGraphql(query, JSONObject())
        val connection = data.optJSONObject("mediaFranchisedWorks")
            ?: throw KakuyomuException(MESSAGE_PUBLICATIONS_MISSING)
        val nodes = connection.optJSONArray("nodes")
        val list = mutableListOf<KakuyomuPublication>()
        if (nodes != null) {
            for (index in 0 until nodes.length()) {
                toPublicationSummary(nodes.optJSONObject(index))?.let { list.add(it) }
            }
        }
        val totalCount = connection.optInt("totalCount")
        val hasNextPage = connection.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true
        KakuyomuPublicationFeed(
            publications = list,
            page = safePage,
            // 站点没给总数就留 0 表示未知，不拿本页条数冒充：翻页后 feed.totalCount 会变成本页
            // 的 40，拿它比「已加载条数」会把还有下一页误判成已到底。展示时再按已加载条数兜底。
            totalCount = if (totalCount > 0) totalCount else 0,
            hasNextPage = hasNextPage && list.isNotEmpty(),
        )
    }

    /** 列表节点没有 id 字段，slug 本身就是详情页路径，直接当条目标识。 */
    private fun toPublicationSummary(node: JSONObject?): KakuyomuPublication? {
        if (node == null) return null
        val slug = node.text("slug")
        val title = node.text("title")
        if (slug.isEmpty() || title.isEmpty()) return null
        return KakuyomuPublication(
            id = slug,
            slug = slug,
            kind = KakuyomuPublicationKind.of(node.text("kind")),
            title = title,
            catchphrase = node.text("catchphrase"),
            coverUrl = node.optJSONObject("thumbnail")?.text("src").orEmpty(),
            authors = publicationAuthorsOf(node.optJSONArray("authors")),
            releasedAt = node.text("releasedAt"),
        )
    }

    private fun parseWorkPublications(html: String, workId: String): List<KakuyomuPublication> {
        val state = apolloStateOf(nextPageProps(html)) ?: return emptyList()
        val work = state.optJSONObject("Work:$workId") ?: run {
            var found: JSONObject? = null
            val keys = state.keys()
            while (keys.hasNext()) {
                val value = state.optJSONObject(keys.next()) ?: continue
                if (value.optBoolean("hasPublication", false)) {
                    found = value
                    break
                }
            }
            found
        } ?: return emptyList()
        val nodes = work.optJSONObject("publicMediaFranchisedWorks")?.optJSONArray("nodes")
            ?: return emptyList()
        val result = mutableListOf<KakuyomuPublication>()
        for (index in 0 until nodes.length()) {
            val publication = toPublication(deref(state = state, value = nodes.opt(index))) ?: continue
            if (result.any { it.slug == publication.slug }) continue
            result.add(publication)
        }
        return result
    }

    private fun parsePublicationDetail(html: String): KakuyomuPublicationDetail? {
        val pageProps = nextPageProps(html) ?: return null
        val work = pageProps.optJSONObject("query")?.optJSONObject("mediaFranchisedWorkV2")
            ?: pageProps.optJSONObject("mediaFranchisedWorkV2")
            ?: return null
        val id = work.text("id")
        val slug = work.text("slug")
        if (id.isEmpty() && slug.isEmpty()) return null

        var sourceWorkId = ""
        var sourceWorkTitle = ""
        var sourceWorkAuthorName = ""
        var sourceWorkEpisodeCount = 0
        work.optJSONArray("works")?.let { array ->
            for (index in 0 until array.length()) {
                val entry = array.optJSONObject(index) ?: continue
                val entryId = entry.text("id")
                val entryTitle = entry.text("title")
                // 站点把原作和同一世界的其他作品都放在 works 里，第一个有标题的才是原作
                if (entryId.isEmpty() || entryTitle.isEmpty()) continue
                sourceWorkId = entryId
                sourceWorkTitle = entryTitle
                sourceWorkAuthorName = entry.optJSONObject("author")
                    ?.text("activityName")
                    ?.ifEmpty { entry.optJSONObject("author")?.text("name").orEmpty() }
                    .orEmpty()
                sourceWorkEpisodeCount = entry.optInt("publicEpisodeCount")
                break
            }
        }

        val related = mutableListOf<KakuyomuPublication>()
        work.optJSONArray("relatedMediaFranchisedWorksV2")?.let { array ->
            for (index in 0 until array.length()) {
                val item = toPublication(array.optJSONObject(index)) ?: continue
                if (item.slug == slug) continue
                if (related.any { it.slug == item.slug }) continue
                if (related.size >= RELATED_LIMIT) break
                related.add(item)
            }
        }

        return KakuyomuPublicationDetail(
            id = id.ifEmpty { slug },
            slug = slug,
            kind = KakuyomuPublicationKind.of(work.text("kind")),
            title = work.text("title").ifEmpty { "無題" },
            catchphrase = work.text("catchphrase"),
            introduction = work.text("introduction"),
            coverUrl = work.optJSONObject("thumbnail")?.text("src").orEmpty(),
            coverBackgroundColor = work.text("coverBackgroundColor"),
            authors = publicationAuthorsOf(work.optJSONArray("authors")),
            sourceWorkId = sourceWorkId,
            sourceWorkTitle = sourceWorkTitle,
            sourceWorkAuthorName = sourceWorkAuthorName,
            sourceWorkEpisodeCount = sourceWorkEpisodeCount,
            publisher = work.text("publisher"),
            releasedAt = work.text("releasedAt"),
            labelName = work.optJSONObject("label")?.text("name").orEmpty(),
            bookFormat = work.text("bookFormat"),
            isbn = work.text("isbn"),
            priceTag = work.text("priceTag"),
            relatedPublications = related,
        )
    }

    private fun toPublication(entry: JSONObject?): KakuyomuPublication? {
        if (entry == null) return null
        val slug = entry.text("slug")
        val title = entry.text("title")
        if (slug.isEmpty() || title.isEmpty()) return null
        return KakuyomuPublication(
            id = entry.text("id").ifEmpty { slug },
            slug = slug,
            kind = KakuyomuPublicationKind.of(entry.text("kind")),
            title = title,
            catchphrase = entry.text("catchphrase"),
            coverUrl = entry.optJSONObject("thumbnail")?.text("src").orEmpty(),
            authors = publicationAuthorsOf(entry.optJSONArray("authors")),
            releasedAt = entry.text("releasedAt"),
        )
    }

    private fun publicationAuthorsOf(array: JSONArray?): List<KakuyomuPublicationAuthor> {
        if (array == null || array.length() == 0) return emptyList()
        val result = mutableListOf<KakuyomuPublicationAuthor>()
        for (index in 0 until array.length()) {
            val entry = array.optJSONObject(index) ?: continue
            val name = entry.text("name").ifEmpty { entry.text("activityName") }
            if (name.isEmpty()) continue
            result.add(
                KakuyomuPublicationAuthor(
                    name = name,
                    role = entry.text("role"),
                    url = entry.text("url"),
                ),
            )
        }
        return result
    }

    private fun nextPageProps(html: String): JSONObject? {
        if (html.isEmpty()) return null
        val raw = Jsoup.parse(html).selectFirst("script#__NEXT_DATA__")?.data().orEmpty()
        if (raw.isEmpty()) return null
        val decoded = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return decoded.optJSONObject("props")?.optJSONObject("pageProps")
    }

    private fun apolloStateOf(pageProps: JSONObject?): JSONObject? =
        pageProps?.optJSONObject("__APOLLO_STATE__")?.takeIf { it.length() > 0 }

    /** 站点缓存里的关联对象写成 {"__ref": "WorkDetail:id"}，这里换成真实对象。 */
    private fun deref(state: JSONObject, value: Any?): JSONObject? {
        val obj = value as? JSONObject ?: return null
        val ref = obj.text("__ref")
        if (ref.isEmpty()) return obj
        return state.optJSONObject(ref)
    }

    /** 字段缺失与显式 null 都当空串，避免把字符串 "null" 写进界面。 */
    private fun JSONObject.text(key: String): String {
        val value = opt(key) ?: return ""
        if (value == JSONObject.NULL) return ""
        return value.toString().trim()
    }

    /**
     * 作者作品页：站点 `/users/{screenName}/works` 每页固定 50 部，`?page=N` 翻页，
     * 第 1 页用干净路径。作者信息与作品列表在同一页的 Apollo 缓存里，一次请求拿全。
     */
    suspend fun fetchAuthor(screenName: String, page: Int = 1): KakuyomuAuthor = withContext(Dispatchers.IO) {
        val name = screenName.trim().removePrefix("/users/").removePrefix("@")
        if (name.isEmpty()) throw KakuyomuException("作者主页地址为空")
        val safePage = if (page < 1) 1 else page
        val path = "/users/$name/works" + if (safePage > 1) "?page=$safePage" else ""
        parseAuthor(getText(path), name, safePage)
    }

    /** 只有页面主账号的节点带作品列表字段，用来在 screenName 对不上时兜底认人。 */
    private fun hasAuthorWorks(node: JSONObject): Boolean {
        val keys = node.keys()
        while (keys.hasNext()) {
            if (keys.next().startsWith("worksInLastEpisodePublishedOrder")) return true
        }
        return false
    }

    /**
     * 解析作者作品页：按 screenName 认账号节点，作品列表挂在带参数的字段名下
     * （`worksInLastEpisodePublishedOrder({"first":50,"offset":0})`），因此按前缀取，
     * 是否还有下一页取该字段的 `pageInfo.hasNextPage`。
     */
    private fun parseAuthor(html: String, screenName: String, page: Int = 1): KakuyomuAuthor {
        val state = apolloStateOf(nextPageProps(html)) ?: throw KakuyomuException("作者主页解析失败")
        var account: JSONObject? = null
        val accountKeys = state.keys()
        while (accountKeys.hasNext()) {
            val key = accountKeys.next()
            if (!key.startsWith("UserAccount:")) continue
            val node = state.optJSONObject(key) ?: continue
            val matched = node.text("screenName").removePrefix("@").equals(screenName, ignoreCase = true)
            if (matched) {
                account = node
                break
            }
            // 作者作品页会带上页面上其他账号节点，兜底只认可带作品列表字段的主账号
            if (account == null && node.text("screenName").isNotEmpty() && hasAuthorWorks(node)) {
                account = node
            }
        }
        val node = account ?: throw KakuyomuException("找不到该作者")
        var nodes: JSONArray? = null
        var hasNextPage = false
        val fieldKeys = node.keys()
        while (fieldKeys.hasNext()) {
            val field = fieldKeys.next()
            if (!field.startsWith("worksInLastEpisodePublishedOrder")) continue
            val connection = node.optJSONObject(field)
            nodes = connection?.optJSONArray("nodes")
            hasNextPage = connection?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") ?: false
            break
        }
        val works = mutableListOf<KakuyomuAuthorWork>()
        val seen = mutableSetOf<String>()
        val workNodes = nodes ?: JSONArray()
        for (index in 0 until workNodes.length()) {
            val work = deref(state, workNodes.opt(index)) ?: continue
            val id = work.text("id").ifEmpty { work.text("__ref").removePrefix("Work:") }
            val title = work.text("title")
            if (id.isEmpty() || title.isEmpty() || !seen.add(id)) continue
            works.add(
                KakuyomuAuthorWork(
                    id = id,
                    title = title,
                    catchphrase = work.text("catchphrase"),
                    serialStatusLabel = serialStatusLabelOf(work.text("serialStatus")),
                    episodeCount = work.optInt("publicEpisodeCount"),
                    characterCount = work.optInt("totalCharacterCount"),
                    updatedAt = work.text("lastEpisodePublishedAt").ifEmpty { null },
                    publicationSlug = publicationSlugOf(work.text("publicationEntryPath")),
                ),
            )
        }
        val totalWorks = node.optInt("totalPublicWorks")
        return KakuyomuAuthor(
            screenName = node.text("screenName").removePrefix("@").ifEmpty { screenName },
            displayName = node.text("activityName").ifEmpty { node.text("name") }.ifEmpty { screenName },
            profile = node.text("profileText"),
            totalWorks = if (totalWorks > 0) totalWorks else works.size,
            works = works,
            page = page,
            // 站点没给 pageInfo（或字段缺失）时，用总数兜底判断还有没有下一页
            hasNextPage = hasNextPage || (totalWorks > page * KAKUYOMU_AUTHOR_PAGE_SIZE),
        )
    }

    /**
     * 赛事总览的「报名中」一栏。
     *
     * GraphQL 的 contests 支持状态枚举，OPEN 同时覆盖报名中与评选中两种阶段，
     * 实测站点同时进行的赛事只有十来场，一次取完不必分页。
     */
    suspend fun fetchOpenContests(): List<KakuyomuContest> = withContext(Dispatchers.IO) {
        val query = "query { contests(first: $CONTEST_OPEN_LIMIT, status: OPEN) {" +
            " nodes { $CONTEST_NODE_FIELDS } } }"
        val data = postGraphql(query, JSONObject())
        val nodes = data.optJSONObject("contests")?.optJSONArray("nodes")
        val list = mutableListOf<KakuyomuContest>()
        if (nodes != null) {
            for (index in 0 until nodes.length()) {
                toContest(nodes.optJSONObject(index))?.let { list.add(it) }
            }
        }
        list
    }

    /**
     * 结果公布一栏。
     *
     * CLOSED 只给 offset 分页、一页 40 场，连接上没有 totalCount，
     * 因此「还剩多少」说不出口，只能靠 hasNextPage 判断要不要给下一页按钮。
     */
    suspend fun fetchClosedContests(page: Int = 1): KakuyomuContestFeed = withContext(Dispatchers.IO) {
        val safePage = if (page < 1) 1 else page
        val offset = (safePage - 1) * CONTEST_CLOSED_PAGE_SIZE
        val query = "query { contests(first: $CONTEST_CLOSED_PAGE_SIZE, offset: $offset, status: CLOSED) {" +
            " pageInfo { hasNextPage } nodes { $CONTEST_NODE_FIELDS } } }"
        val data = postGraphql(query, JSONObject())
        val connection = data.optJSONObject("contests")
            ?: throw KakuyomuException(MESSAGE_CONTEST_MISSING)
        val nodes = connection.optJSONArray("nodes")
        val list = mutableListOf<KakuyomuContest>()
        if (nodes != null) {
            for (index in 0 until nodes.length()) {
                toContest(nodes.optJSONObject(index))?.let { list.add(it) }
            }
        }
        KakuyomuContestFeed(
            contests = list,
            page = safePage,
            hasNextPage = connection.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true,
        )
    }

    /**
     * 参赛作品榜。
     *
     * 站点没有对应的 GraphQL 字段（`Contest` 上只有件数与期限），只能取 `/contests/{slug}` 的直出 HTML；
     * 一页 100 条，名次跨页连续，所以翻页时不要把名次重新编号。
     */
    suspend fun fetchContestWorks(
        slug: String,
        page: Int = 1,
        order: KakuyomuContestOrder = KakuyomuContestOrder.Weekly,
        categoryNumber: Int = 0,
    ): KakuyomuContestWorkFeed = withContext(Dispatchers.IO) {
        val segment = contestSegmentOf(slug)
        val safePage = if (page < 1) 1 else page
        val path = (BASE_URL + "/contests/" + segment).toHttpUrl().newBuilder().apply {
            if (safePage > 1) addQueryParameter("page", safePage.toString())
            if (order == KakuyomuContestOrder.Latest) addQueryParameter("order", "last_episode_published_at")
            if (categoryNumber > 0) addQueryParameter("contest_category_number", categoryNumber.toString())
        }.build().toString()
        val html = getText(path.removePrefix(BASE_URL))
        if (!html.contains("page-contests-contest-works")) throw KakuyomuException(MESSAGE_CONTEST_MISSING)
        KakuyomuContestParser.parseWorkFeed(html, segment, safePage, order)
    }

    /** 赛事要项：报名资格、奖金、评选方法都在这一页，界面照着站点的分节顺序给。 */
    suspend fun fetchContestDetail(slug: String, closed: Boolean = false): KakuyomuContestDetail =
        withContext(Dispatchers.IO) {
            val segment = contestSegmentOf(slug)
            val html = getText("/contests/$segment/detail")
            if (!html.contains("page-contests-contest-detail")) {
                throw KakuyomuException(MESSAGE_CONTEST_MISSING)
            }
            KakuyomuContestParser.parseDetail(html, segment, closed)
        }

    /**
     * 自主企划首页：`/user_events` 一次给出開催中与最新结束两段，站点不分页。
     *
     * 開催中实测五百多条一起下发，响应体约 1MB，但只发一次请求，
     * 比照赛事的 GraphQL 分页更省事：站点这边本来就没有分页参数。
     */
    suspend fun fetchUserEvents(): KakuyomuUserEventFeed = withContext(Dispatchers.IO) {
        val html = getText(USER_EVENTS_PATH)
        if (!html.contains("userEvents-inProgress") && !html.contains("userEvents-ended")) {
            throw KakuyomuException(MESSAGE_USER_EVENT_MISSING)
        }
        KakuyomuUserEventParser.parseFeed(html)
    }

    /** 已结束的自主企划：站点每页 150 条，翻页靠 `/user_events/closed?page=N`。 */
    suspend fun fetchClosedUserEvents(page: Int = 1): KakuyomuUserEventClosedFeed =
        withContext(Dispatchers.IO) {
            val safePage = if (page < 1) 1 else page
            val path = if (safePage > 1) "$USER_EVENTS_CLOSED_PATH?page=$safePage" else USER_EVENTS_CLOSED_PATH
            val html = getText(path)
            if (!html.contains("userEvents-ended")) {
                throw KakuyomuException(MESSAGE_USER_EVENT_MISSING)
            }
            KakuyomuUserEventParser.parseClosedFeed(html, safePage)
        }

    /** 自主企划详情：地址只有数字 ID，`closed`、`new` 这类入口不算企划。 */
    suspend fun fetchUserEventDetail(id: String): KakuyomuUserEventDetail = withContext(Dispatchers.IO) {
        val eventId = id.trim().substringBefore('?').trimEnd('/').substringAfterLast('/')
        if (eventId.isEmpty() || !eventId.all { it.isDigit() }) {
            throw KakuyomuException(MESSAGE_USER_EVENT_MISSING)
        }
        val html = getText("$USER_EVENTS_PATH/$eventId")
        val detail = KakuyomuUserEventParser.parseDetail(html, eventId)
        if (detail.isEmpty) throw KakuyomuException(MESSAGE_USER_EVENT_MISSING)
        detail
    }

    /** 赛事地址可能带查询串或整条 URL，统一按最后一段当 slug。 */
    private fun contestSegmentOf(slug: String): String {
        val segment = slug.trim().substringBefore('?').trimEnd('/').substringAfterLast('/')
        if (segment.isEmpty()) throw KakuyomuException(MESSAGE_CONTEST_MISSING)
        return segment
    }

    private fun toContest(node: JSONObject?): KakuyomuContest? {
        if (node == null) return null
        val slug = node.text("pathSegment")
        if (slug.isEmpty()) return null
        return KakuyomuContest(
            slug = slug,
            title = node.text("title"),
            catchphrase = node.text("catchphrase"),
            coverUrl = kakuyomuAbsoluteImageUrl(node.text("mainImagePath")),
            workCount = node.optInt("appliedWorkCount"),
            closedAt = node.text("closedAt"),
            inApplicationPeriod = node.optBoolean("isInApplicationPeriod"),
            inSelectionPeriod = node.optBoolean("isInSelectionPeriod"),
            closed = node.optBoolean("isClosed"),
        )
    }

    /** `/publication/entry/{slug}` 取最后一段；没有书籍化时站点给 null/空串，返回空。 */
    private fun publicationSlugOf(entryPath: String): String =
        entryPath.trim().trimEnd('/').substringAfterLast('/')

    /**
     * 标签作品列表：站点 `/tags/{标签}` 是卡片列表页，一页 50 部，翻页走 `?page=N`。
     *
     * 标签来自作者自由文本，编码交给 HttpUrl 的 path segment，避免手工转义出错。
     */
    suspend fun fetchTagWorks(tag: String, page: Int = 1): KakuyomuFeedPage = withContext(Dispatchers.IO) {
        val trimmed = tag.trim()
        if (trimmed.isEmpty()) error("empty tag")
        val safePage = page.coerceAtLeast(1)
        val url = (BASE_URL + "/tags/").toHttpUrl().newBuilder()
            .addPathSegment(trimmed)
            .apply { if (safePage > 1) addQueryParameter("page", safePage.toString()) }
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ja,en;q=0.8")
            .header("Referer", "$BASE_URL/")
            .build()
        val html = client.newCall(request).execute().use { response ->
            if (response.code == 403) throw KakuyomuException(MESSAGE_FORBIDDEN)
            if (!response.isSuccessful) throw KakuyomuException("站点返回 HTTP ${response.code}")
            response.body.string()
        }
        if (html.isBlank()) error("empty response")
        val works = parseTagWorkFeed(html)
        KakuyomuFeedPage(
            works = works,
            page = safePage,
            hasNextPage = works.size >= TAG_WORKS_PAGE_SIZE,
        )
    }

    /**
     * 标签页卡片：站点没给卡片统一容器类名，一张卡以 `h3.widget-workCard-title` 起头，
     * 取它父级 `div.float-left` 当整张卡，标题、作者、题材、状态、话数、字数、简介都在这层里。
     *
     * 站点时间写作「2026年12月22日 22:00 更新」，现有时间解析不认这种写法，
     * `updatedAt` 留空，界面上就不显示更新这一项。
     */
    private fun parseTagWorkFeed(html: String): List<KakuyomuWork> {
        val document = Jsoup.parse(html, BASE_URL)
        val works = mutableListOf<KakuyomuWork>()
        val seen = mutableSetOf<String>()
        document.select("h3.widget-workCard-title").forEach { heading ->
            val card = heading.parent() ?: return@forEach
            val link = heading.selectFirst("a") ?: return@forEach
            val workId = workIdPattern.find(link.attr("href"))?.groupValues?.get(1).orEmpty()
            if (workId.isEmpty() || !seen.add(workId)) return@forEach
            val title = heading.selectFirst(".widget-workCard-titleLabel")?.text()?.trim()
                ?: link.text().trim()
            if (title.isEmpty()) return@forEach
            works.add(
                KakuyomuWork(
                    id = workId,
                    rank = 0,
                    title = title,
                    author = card.selectFirst(".widget-workCard-authorLabel")?.text()?.trim().orEmpty(),
                    genre = card.selectFirst(".widget-workCard-genre")?.text()?.trim().orEmpty(),
                    introduction = card.selectFirst(".widget-workCard-introduction")?.text()?.trim().orEmpty(),
                    episodeCount = tagWorkCountOf(card.selectFirst(".widget-workCard-episodeCount")?.text()),
                    characterCount = tagWorkCountOf(card.selectFirst(".widget-workCard-characterCount")?.text()),
                    serialStatusLabel = kakuyomuSerialStatusTextOf(
                        card.selectFirst(".widget-workCard-statusLabel")?.text()?.trim().orEmpty(),
                    ),
                    updatedAt = null,
                ),
            )
        }
        return works
    }

    /** 「261話」「1,104,853文字」这类文案取数字；认不出来按 0 处理，界面不显示该项。 */
    private fun tagWorkCountOf(raw: String?): Int =
        raw.orEmpty().filter { it.isDigit() }.toIntOrNull() ?: 0

    private fun getText(path: String): String {
        val request = Request.Builder()
            .url(BASE_URL + path)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ja,en;q=0.8")
            .header("Referer", "$BASE_URL/")
            .build()
        return client.newCall(request).execute().use { response ->
            if (response.code == 403) throw KakuyomuException(MESSAGE_FORBIDDEN)
            if (!response.isSuccessful) throw KakuyomuException("站点返回 HTTP ${response.code}")
            response.body.string()
        }
    }

    private fun postGraphql(query: String, variables: JSONObject): JSONObject {
        val payload = JSONObject()
            .put("query", query)
            .put("variables", variables)
            .toString()
        val request = Request.Builder()
            .url(BASE_URL + GRAPHQL_PATH)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .header("Accept-Language", "ja,en;q=0.8")
            .header("Referer", "$BASE_URL/")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val text = client.newCall(request).execute().use { response ->
            if (response.code == 403) throw KakuyomuException(MESSAGE_FORBIDDEN)
            if (!response.isSuccessful) throw KakuyomuException("站点返回 HTTP ${response.code}")
            response.body.string()
        }
        val decoded = runCatching { JSONObject(text) }.getOrNull()
            ?: throw KakuyomuException("站点返回了无法识别的内容")
        return decoded.optJSONObject("data")
            ?: throw KakuyomuException("站点没有返回作品数据")
    }

    private const val GRAPHQL_PATH = "/graphql"
    private const val DETAIL_CACHE_SIZE = 4
    private const val MESSAGE_WORK_MISSING = "作品不存在或已下架"
    private const val MESSAGE_EPISODE_EMPTY = "这一话没有取到正文，可能是会员限定内容"
    private const val MESSAGE_FORBIDDEN = "站点拒绝了这次访问，请稍后再试"
    private const val MESSAGE_PUBLICATION_MISSING = "没有取到这本书的信息"
    private const val RELATED_LIMIT = 12
    private const val PUBLICATION_CACHE_SIZE = 40
    private const val PUBLICATION_PAGE_SIZE = 40
    private const val MESSAGE_PUBLICATIONS_MISSING = "没有取到书籍化作品，可能站点结构已调整"
    /** 进行中赛事实测只有十来场，留着余量取 50 场一次说清。 */
    private const val CONTEST_OPEN_LIMIT = 50
    private const val CONTEST_CLOSED_PAGE_SIZE = 40
    private const val MESSAGE_CONTEST_MISSING = "没有取到这场赛事，可能站点结构已调整"
    private const val USER_EVENTS_PATH = "/user_events"
    private const val USER_EVENTS_CLOSED_PATH = "/user_events/closed"
    private const val MESSAGE_USER_EVENT_MISSING = "没有取到这个自主企划，可能站点结构已调整"
    private const val CONTEST_NODE_FIELDS =
        "pathSegment title catchphrase mainImagePath appliedWorkCount closedAt " +
            "isInApplicationPeriod isInSelectionPeriod isClosed"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    /** 详情缓存，按最近使用排序，只留几部，避免长篇目录一直占内存。 */
    private val detailCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, KakuyomuWorkDetail>(8, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, KakuyomuWorkDetail>?,
            ): Boolean = size > DETAIL_CACHE_SIZE
        },
    )

    /** 书籍化作品缓存：按作品 ID 存，翻回同一部作品不再请求站点。 */
    private val publicationsCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, List<KakuyomuPublication>>(8, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, List<KakuyomuPublication>>?,
            ): Boolean = size > PUBLICATION_CACHE_SIZE
        },
    )

    /** 详情查询：字段与旧版 _workDetailQuery 一致，目录分组取自 tableOfContents。 */
    private val WORK_DETAIL_QUERY = """
        query(${'$'}id: ID!) {
          work(id: ${'$'}id) {
            id
            title
            catchphrase
            introduction
            publicEpisodeCount
            totalCharacterCount
            lastEpisodePublishedAt
            tagLabels
            author { id activityName name }
            tableOfContents {
              chapter { title }
              episodeUnions {
                __typename
                ... on Episode { id title publishedAt }
              }
            }
          }
        }
    """.trimIndent()
}