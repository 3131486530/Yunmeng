package com.Yunmeng.love.core.kakuyomu

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * 自主企划（user_events）页面解析。
 *
 * 列表页两段结构：`#userEvents-inProgress` 给開催中、`#userEvents-ended` 给終了；
 * 已结束单独一页 `/user_events/closed?page=N` 也是同一段结构，段头写着全部条数，
 * 页尾用 `/user_events/closed?page=N+1` 的翻页链接表示还有下一页。
 */
object KakuyomuUserEventParser {

    /** 企划正文最多保留这么多字，防止主办方贴超长内容把详情页卡住。 */
    const val BODY_MAX = 20000

    fun parseFeed(html: String): KakuyomuUserEventFeed {
        val doc = runCatching { Jsoup.parse(html) }.getOrNull() ?: return KakuyomuUserEventFeed()
        return KakuyomuUserEventFeed(
            opened = unitsOf(doc.selectFirst("#userEvents-inProgress"), ended = false),
            ended = unitsOf(doc.selectFirst("#userEvents-ended"), ended = true),
        )
    }

    fun parseClosedFeed(html: String, page: Int): KakuyomuUserEventClosedFeed {
        val safePage = if (page < 1) 1 else page
        val doc = runCatching { Jsoup.parse(html) }.getOrNull()
            ?: return KakuyomuUserEventClosedFeed(page = safePage)
        val ended = doc.selectFirst("#userEvents-ended")
        return KakuyomuUserEventClosedFeed(
            items = unitsOf(ended, ended = true),
            page = safePage,
            total = totalOf(ended),
            hasMore = hasNextPage(doc, safePage),
        )
    }

    fun parseDetail(html: String, id: String): KakuyomuUserEventDetail {
        val doc = runCatching { Jsoup.parse(html) }.getOrNull() ?: return KakuyomuUserEventDetail(id = id)
        val title = doc.selectFirst("#userEvent-title")?.text()?.trim().orEmpty()
        if (title.isEmpty()) return KakuyomuUserEventDetail(id = id)

        val organizer = doc.selectFirst("#userEvent-meta a[itemprop=\"organizer\"]")
            ?: doc.selectFirst("#userEvent-meta a[href^=\"/users/\"]")
        val summary = doc.selectFirst("#userEvent-summary")
        val statusElement = summary?.selectFirst(".widget-eventStatusLabel span")
        val statusLabel = statusElement?.text()?.trim().orEmpty()
        val ended = summary?.selectFirst(".widget-eventStatusLabel-closed") != null || statusLabel == "終了"
        val metaDescription = doc.selectFirst("#userEvent-mainHeader meta[itemprop=\"description\"]")
            ?.attr("content")?.trim().orEmpty()
        val body = doc.selectFirst("#userEvent-description [itemprop=\"description\"]")
        val description = body?.blockText(BODY_MAX).orEmpty()
        val howToApply = doc.selectFirst("#howToApplication p")?.blockText(BODY_MAX).orEmpty()
        val notices = doc.select("#messageFromAdmin li")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
        val event = KakuyomuUserEvent(
            id = id,
            title = title,
            description = metaDescription,
            workCount = workCountOf(summary),
            statusLabel = statusLabel,
            deadlineNote = deadlineNoteOf(summary?.selectFirst(".widget-userEvents-unit-dateClosed")),
            deadlineAt = doc.selectFirst("meta[itemprop=\"endDate\"]")?.attr("content").orEmpty().trim(),
            startedAt = doc.selectFirst("meta[itemprop=\"startDate\"]")?.attr("content").orEmpty().trim(),
            ended = ended,
        )

        return KakuyomuUserEventDetail(
            id = id,
            event = event,
            organizerName = organizer?.text()?.trim().orEmpty(),
            organizerScreenName = screenNameOf(organizer?.attr("href").orEmpty()),
            createdNote = createdNoteOf(doc),
            description = description,
            howToApply = howToApply,
            notices = notices,
            works = worksOf(doc),
        )
    }

    /** 一段卡片：`section.widget-userEvents-unit`，链接就是企划地址。 */
    private fun unitsOf(scope: Element?, ended: Boolean): List<KakuyomuUserEvent> {
        if (scope == null) return emptyList()
        val items = mutableListOf<KakuyomuUserEvent>()
        val seen = mutableSetOf<String>()
        scope.select("section.widget-userEvents-unit").forEach { unit ->
            val event = toEvent(unit, ended) ?: return@forEach
            if (seen.add(event.id)) items.add(event)
        }
        return items
    }

    private fun toEvent(unit: Element, ended: Boolean): KakuyomuUserEvent? {
        val link = unit.selectFirst("a[itemprop=\"url\"]") ?: unit.selectFirst("a[href^=\"/user_events/\"]")
        val id = idOf(link?.attr("href").orEmpty())
        if (id.isEmpty()) return null
        val metaDescription = unit.selectFirst("meta[itemprop=\"description\"]")?.attr("content")?.trim().orEmpty()
        val description = if (metaDescription.isNotEmpty()) {
            metaDescription
        } else {
            unit.selectFirst(".widget-userEvents-unit-description")?.text()?.trim().orEmpty()
        }
        val closed = unit.selectFirst(".widget-eventStatusLabel-closed") != null
        return KakuyomuUserEvent(
            id = id,
            title = unit.selectFirst(".widget-userEvents-unit-title")?.text()?.trim().orEmpty(),
            description = description,
            workCount = countOf(
                unit.selectFirst(".widget-userEvents-unit-header-entryCount-count")?.text().orEmpty(),
            ),
            statusLabel = unit.selectFirst(".widget-eventStatusLabel span")?.text()?.trim().orEmpty(),
            deadlineNote = deadlineNoteOf(unit.selectFirst(".widget-userEvents-unit-dateClosed")),
            deadlineAt = unit.selectFirst("meta[itemprop=\"endDate\"]")?.attr("content").orEmpty().trim(),
            startedAt = unit.selectFirst("meta[itemprop=\"startDate\"]")?.attr("content").orEmpty().trim(),
            ended = ended || closed,
        )
    }

    /**
     * 详情页的参加作品。
     *
     * 站点把卡片包在 `#enterdWorksList`（站点自己的拼写，少了个 e）里，
     * 改版后也可能直接挂到 `#enteredWorks` 下，两处都认。
     */
    private fun worksOf(doc: Document): List<KakuyomuUserEventWork> {
        val scope = doc.selectFirst("#enterdWorksList") ?: doc.selectFirst("#enteredWorks") ?: return emptyList()
        val works = mutableListOf<KakuyomuUserEventWork>()
        val seen = mutableSetOf<String>()
        scope.select(".widget-work").forEach { card ->
            val titleAnchor = card.selectFirst(".widget-workCard-titleLabel")
                ?: card.selectFirst("a[itemprop=\"name\"]")
                ?: return@forEach
            val workId = WORK_ID.find(titleAnchor.attr("href"))?.groupValues?.getOrNull(1).orEmpty()
            if (workId.isEmpty() || !seen.add(workId)) return@forEach
            val authorLink = card.selectFirst(".widget-workCard-authorLabel")
            works.add(
                KakuyomuUserEventWork(
                    workId = workId,
                    title = titleAnchor.text().trim(),
                    authorName = authorLink?.text()?.trim().orEmpty(),
                    authorScreenName = screenNameOf(authorLink?.attr("href").orEmpty()),
                    introduction = card.selectFirst(".widget-workCard-introduction")?.text()?.trim().orEmpty(),
                    genreLabel = card.selectFirst(".widget-workCard-genre")?.text()?.trim().orEmpty(),
                    serialStatusLabel = card.selectFirst(".widget-workCard-statusLabel")?.text()?.trim().orEmpty(),
                    episodeCount = countOf(card.selectFirst(".widget-workCard-episodeCount")?.text().orEmpty()),
                    characterCount = countOf(card.selectFirst(".widget-workCard-characterCount")?.text().orEmpty()),
                    reviewPoints = card.selectFirst(".widget-workCard-reviewPoints")?.text()?.trim().orEmpty(),
                    updatedLabel = card.selectFirst(".widget-workCard-dateUpdated")?.text()?.trim().orEmpty(),
                ),
            )
        }
        return works
    }

    private fun workCountOf(summary: Element?): Int {
        val raw = summary?.selectFirst("[data-entered-work-count]")?.attr("data-entered-work-count").orEmpty()
        if (raw.isNotEmpty()) return countOf(raw)
        return countOf(summary?.selectFirst(".js-entered-works-count")?.text().orEmpty())
    }

    /**
     * 受付截止那串原文。
     *
     * 列表页写成「<b>11日後終了</b><span>2026年12月31日（木） 23:59まで</span>」，
     * 详情页把倒计时与准确时间挤在同一个 li 里，所以先取 span，没有再按「YYYY年…まで」截。
     */
    private fun deadlineNoteOf(dateClosed: Element?): String {
        if (dateClosed == null) return ""
        val spanText = dateClosed.selectFirst("span")?.text()?.trim().orEmpty()
        if (spanText.isNotEmpty()) return spanText
        val all = dateClosed.text().trim()
        return DEADLINE.find(all)?.value ?: all
    }

    /** 详情页那行「2026年12月20日 01:27 作成」。 */
    private fun createdNoteOf(doc: Document): String =
        doc.select("#userEvent-meta li").firstOrNull { it.text().contains("作成") }?.text()?.trim().orEmpty()

    /** 已结束段头那句「37,159イベント」里的总数，只认这一段，避免把開催中的条数算进来。 */
    private fun totalOf(ended: Element?): Int {
        if (ended == null) return 0
        for (paragraph in ended.select("p")) {
            val match = EVENT_TOTAL.find(paragraph.text())
            if (match != null) return countOf(match.groupValues.getOrNull(1).orEmpty())
        }
        return 0
    }

    private fun hasNextPage(doc: Document, page: Int): Boolean {
        val token = "page=${page + 1}"
        return doc.select("a[href*=\"/user_events/closed\"]").any { it.attr("href").contains(token) }
    }

    /** 企划地址最后一段必须是全数字：`/user_events/closed`、`/user_events/new` 是入口不是企划。 */
    private fun idOf(href: String): String {
        val path = href.substringBefore('?').substringBefore('#')
        val last = path.split('/').lastOrNull { it.isNotBlank() }.orEmpty()
        return if (EVENT_ID.matches(last)) last else ""
    }

    private fun screenNameOf(href: String): String =
        href.trim().substringBefore('?').trimEnd('/').substringAfterLast('/')

    /** 件数带千分位，去掉逗号只留数字。 */
    private fun countOf(raw: String): Int = raw.filter { it.isDigit() }.toIntOrNull() ?: 0

    /** 保留站点原文换行，连续空行压到两行以内。 */
    private fun Element.blockText(max: Int): String {
        val text = wholeText().replace("\r\n", "\n").replace('\r', '\n')
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        return if (text.length > max) text.take(max) else text
    }

    private val WORK_ID = Regex("/works/(\\d+)")
    private val EVENT_ID = Regex("\\d+")
    private val EVENT_TOTAL = Regex("([\\d,]+)\\s*イベント")
    private val DEADLINE = Regex("\\d{4}年.*?まで")
}