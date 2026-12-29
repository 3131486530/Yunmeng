package com.Yunmeng.love.core.kakuyomu

import org.json.JSONObject
import org.jsoup.Jsoup

internal const val BASE_URL = "https://kakuyomu.jp"

/** 榜单满页条数：站点一页给 100 条。 */
internal const val RANKING_PAGE_SIZE = 100

/** 搜索满页条数：站点一页给 20 条。 */
internal const val SEARCH_PAGE_SIZE = 20

/*
 * 作品流、作品详情、话正文与标签流的解析：只把 HTML / Apollo state 转成模型对象，不发请求、不碰缓存。
 * KakuyomuClient 的 fetch 系列方法调用这里；拆出独立文件只是让主客户端专注网络与缓存。
 */

internal val workIdPattern = Regex("/works/(\\d+)")

/**
 * 解析一页作品：榜单与搜索页共用站点页面的 Apollo 缓存，扫 `Work:` 节点取作品。
 *
 * 榜单页额外从 DOM 上取名次，名次取不到的作品不算榜单条目；
 * 搜索结果没有名次，保持站点给的顺序。
 */
internal fun parseFeed(html: String, ranked: Boolean): List<KakuyomuWork> {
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
internal fun parseCachedFeed(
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

internal fun authorOf(state: JSONObject, work: JSONObject): String {
    val author = deref(state, work.opt("author"))
    val name = author?.optString("activityName").orEmpty()
        .ifEmpty { author?.optString("name").orEmpty() }
    if (name.isNotEmpty()) return name
    return work.optString("alternateAuthorName").ifEmpty { "作者不明" }
}

internal fun serialStatusLabelOf(status: String): String = when (status) {
    "RUNNING" -> "连载中"
    "COMPLETED" -> "完结"
    "SUSPENDED" -> "休载中"
    "CLOSED" -> "公开结束"
    else -> status
}

/** 名次容器 → 同条目作品卡片的作品 ID 映射。 */
internal fun parseRanks(document: org.jsoup.nodes.Document): Map<String, Int> {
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

internal fun parseWorkDetail(work: JSONObject): KakuyomuWorkDetail {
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
internal fun parseEpisodeBody(html: String): String {
    if (html.isBlank()) return ""
    val body = Jsoup.parse(html, BASE_URL).selectFirst(".widget-episodeBody") ?: return ""
    val paragraphs = body.select("p")
    if (paragraphs.isEmpty()) return nodeText(body).trim()
    val lines = paragraphs.map { nodeText(it).replace('\u00a0', ' ').trimEnd().trim() }
    return lines.dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }.joinToString("\n")
}

/** 拼纯文本：rt/rp 是注音，读起来会重复，直接丢掉；br 视为换行。 */
internal fun nodeText(node: org.jsoup.nodes.Node): String {
    if (node is org.jsoup.nodes.TextNode) return node.text()
    if (node !is org.jsoup.nodes.Element) {
        return node.childNodes().joinToString(separator = "") { child -> nodeText(child) }
    }
    val tag = node.normalName()
    if (tag == "rt" || tag == "rp") return ""
    if (tag == "br") return "\n"
    return node.childNodes().joinToString(separator = "") { child -> nodeText(child) }
}

/** 字段缺失与显式 null 都当空串，避免把字符串 "null" 写进界面。 */
internal fun JSONObject.text(key: String): String {
    val value = opt(key) ?: return ""
    if (value == JSONObject.NULL) return ""
    return value.toString().trim()
}

internal fun apolloStateOf(pageProps: JSONObject?): JSONObject? =
    pageProps?.optJSONObject("__APOLLO_STATE__")?.takeIf { it.length() > 0 }

/** 站点缓存里的关联对象写成 {"__ref": "WorkDetail:id"}，这里换成真实对象。 */
internal fun deref(state: JSONObject, value: Any?): JSONObject? {
    val obj = value as? JSONObject ?: return null
    val ref = obj.text("__ref")
    if (ref.isEmpty()) return obj
    return state.optJSONObject(ref)
}

internal fun nextPageProps(html: String): JSONObject? {
    if (html.isEmpty()) return null
    val raw = Jsoup.parse(html).selectFirst("script#__NEXT_DATA__")?.data().orEmpty()
    if (raw.isEmpty()) return null
    val decoded = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    return decoded.optJSONObject("props")?.optJSONObject("pageProps")
}

/**
 * 标签页卡片：站点没给卡片统一容器类名，一张卡以 `h3.widget-workCard-title` 起头，
 * 取它父级 `div.float-left` 当整张卡，标题、作者、题材、状态、话数、字数、简介都在这层里。
 *
 * 站点时间写作「2026年12月22日 22:00 更新」，现有时间解析不认这种写法，
 * `updatedAt` 留空，界面上就不显示更新这一项。
 */
internal fun parseTagWorkFeed(html: String): List<KakuyomuWork> {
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
internal fun tagWorkCountOf(raw: String?): Int =
    raw.orEmpty().filter { it.isDigit() }.toIntOrNull() ?: 0
