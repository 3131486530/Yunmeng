package com.Yunmeng.love.core.kakuyomu

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup

internal const val MESSAGE_CONTEST_MISSING = "没有取到这场赛事，可能站点结构已调整"

internal const val RELATED_LIMIT = 12

/*
 * 评论、出版物、作者与比赛的解析：只把 HTML / Apollo state 转成模型对象，不发请求、不碰缓存。
 * 基础转换（apolloStateOf / deref / nextPageProps / nodeText）在 KakuyomuFeedParsers 里共用。
 */

internal fun parseEpisodeComments(html: String): List<KakuyomuEpisodeComment> {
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

internal fun parseCommentReply(node: org.jsoup.nodes.Element?): KakuyomuCommentReply? {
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
internal fun commentTextOf(node: org.jsoup.nodes.Element?): String {
    if (node == null) return ""
    val paragraphs = node.select("p[itemprop=text]")
        .map { nodeText(it).replace('\u00a0', ' ').trim() }
        .filter { it.isNotEmpty() }
    return if (paragraphs.isEmpty()) nodeText(node).trim() else paragraphs.joinToString("\n")
}

/** `/users/hoge` 取出 `hoge`，取不到返回空串。 */
internal fun screenNameOf(href: String?): String {
    val path = href.orEmpty().trim()
    val mark = path.indexOf("/users/")
    if (mark < 0) return ""
    return path.substring(mark + "/users/".length).trimEnd('/').substringBefore('?')
}

/** 列表节点没有 id 字段，slug 本身就是详情页路径，直接当条目标识。 */
internal fun toPublicationSummary(node: JSONObject?): KakuyomuPublication? {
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

internal fun parseWorkPublications(html: String, workId: String): List<KakuyomuPublication> {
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

internal fun parsePublicationDetail(html: String): KakuyomuPublicationDetail? {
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
        labelId = work.optJSONObject("label")?.text("id").orEmpty(),
        genreName = work.text("genreName"),
        bookFormat = work.text("bookFormat"),
        isbn = work.text("isbn"),
        priceTag = work.text("priceTag"),
        relatedPublications = related,
    )
}

internal fun toPublication(entry: JSONObject?): KakuyomuPublication? {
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

internal fun publicationAuthorsOf(array: JSONArray?): List<KakuyomuPublicationAuthor> {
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

/** 只有页面主账号的节点带作品列表字段，用来在 screenName 对不上时兜底认人。 */
internal fun hasAuthorWorks(node: JSONObject): Boolean {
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
internal fun parseAuthor(html: String, screenName: String, page: Int = 1): KakuyomuAuthor {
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

/** 赛事地址可能带查询串或整条 URL，统一按最后一段当 slug。 */
internal fun contestSegmentOf(slug: String): String {
    val segment = slug.trim().substringBefore('?').trimEnd('/').substringAfterLast('/')
    if (segment.isEmpty()) throw KakuyomuException(MESSAGE_CONTEST_MISSING)
    return segment
}

internal fun toContest(node: JSONObject?): KakuyomuContest? {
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
internal fun publicationSlugOf(entryPath: String): String =
    entryPath.trim().trimEnd('/').substringAfterLast('/')
