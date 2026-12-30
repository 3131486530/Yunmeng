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

    /** 站点缓存里榜单查询的键名前缀，完整键还带着 first/period 这些查询参数。 */
    private const val RANKED_WORKS_KEY = "rankedWorks"
    /** 站点缓存里搜索查询的键名前缀，完整键还带着 query/order 这些查询参数。 */
    private const val SEARCH_WORKS_KEY = "searchWorks"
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
        /** 书系（レーベル）分类 id：站点分类页上的书系链接就是按它筛的。 */
        providerId: String = "",
    ): KakuyomuPublicationFeed = withContext(Dispatchers.IO) {
        val safePage = if (page < 1) 1 else page
        val cursor = ((safePage - 1) * PUBLICATION_PAGE_SIZE).toString()
        val after = java.util.Base64.getEncoder().encodeToString(cursor.toByteArray(Charsets.UTF_8))
        val args = mutableListOf<String>()
        args.add("first: $PUBLICATION_PAGE_SIZE")
        args.add("after: \"$after\"")
        genre.graphqlValue?.let { args.add("genre: $it") }
        // 书系按 providerId 筛，站点分类页 /publication/category/{id} 用的就是它
        providerId.trim().takeIf { it.isNotEmpty() }?.let { args.add("providerId: \"$it\"") }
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
    private const val PUBLICATION_CACHE_SIZE = 40
    private const val PUBLICATION_PAGE_SIZE = 40
    private const val MESSAGE_PUBLICATIONS_MISSING = "没有取到书籍化作品，可能站点结构已调整"
    /** 进行中赛事实测只有十来场，留着余量取 50 场一次说清。 */
    private const val CONTEST_OPEN_LIMIT = 50
    private const val CONTEST_CLOSED_PAGE_SIZE = 40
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
