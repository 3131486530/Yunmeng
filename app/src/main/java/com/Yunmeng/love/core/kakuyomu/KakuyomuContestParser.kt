package com.Yunmeng.love.core.kakuyomu

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * 赛事页面解析。
 *
 * 赛事榜与要项页都没有对应的 GraphQL 字段，只能拿直出 HTML 慢慢抠；
 * 站点改版时先坏在这里，所以选择器集中在本文件，别散到界面里。
 */
object KakuyomuContestParser {

    const val SECTION_LINE_MAX = 400
    const val SECTION_LINES_MAX = 40

    /** `/contests/{slug}?page=&order=&contest_category_number=` 一页 100 条。 */
    fun parseWorkFeed(
        html: String,
        slug: String,
        page: Int,
        order: KakuyomuContestOrder,
    ): KakuyomuContestWorkFeed {
        val doc = runCatching { Jsoup.parse(html) }.getOrNull()
            ?: return KakuyomuContestWorkFeed(slug = slug, page = page)
        val title = doc.textOf("#contestHeader-title").ifEmpty { slug }
        val works = doc.select("#appliedWorksList-inner .widget-workBox").mapNotNull { parseWork(it) }
        return KakuyomuContestWorkFeed(
            slug = slug,
            title = title,
            workCount = doc.textOf("#contestHeader-appliedWorkCount-count").toCountOrZero(),
            categories = parseCategories(doc),
            works = works,
            page = page,
            hasNextPage = hasNextPage(doc, page),
            ranked = doc.select(".widget-workBox-rank").isNotEmpty() || order == KakuyomuContestOrder.Weekly,
        )
    }

    /** `/contests/{slug}/detail` 一节接一节地读，站点写什么顺序就照什么顺序给。 */
    fun parseDetail(html: String, slug: String, closed: Boolean): KakuyomuContestDetail {
        val doc = runCatching { Jsoup.parse(html) }.getOrNull()
            ?: return KakuyomuContestDetail(slug = slug)
        val title = doc.textOf("#contestHeader-title").ifEmpty { slug }
        val summary = doc.selectFirst("#contestHeader-summary")
        // 期限原先挂在 #contestHeader-data 上，新版挪成带 tooltip 的 b，先取工具提示再退回正文
        val deadline = summary?.selectFirst("b[data-ui-tooltip-label]")
        val deadlineLabel = deadline?.attr("data-ui-tooltip-label").orEmpty().trim()
            .ifEmpty { deadline?.text()?.trim().orEmpty() }
        val intro = doc.select("#contestMain-inner p.lead-message")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
        val departments = doc.select("#recruitmentDepartment-list dl")
            .mapIndexedNotNull { index, dl ->
                val name = dl.selectFirst("dt")?.text()?.trim().orEmpty()
                if (name.isEmpty()) return@mapIndexedNotNull null
                KakuyomuContestDepartment(
                    number = index + 1,
                    name = name,
                    description = dl.selectFirst("dd")?.text()?.trim().orEmpty(),
                )
            }
        val inApplication = doc.selectFirst(".widget-eventStatusLabel-inApplication") != null
        val inSelection = doc.selectFirst(".widget-eventStatusLabel-inSelection") != null
        return KakuyomuContestDetail(
            slug = slug,
            title = title,
            headline = doc.textOf("#contestMain-inner h2"),
            coverUrl = doc.selectFirst("meta[property=og:image]")?.attr("content").orEmpty(),
            workCount = doc.textOf("#contestHeader-appliedWorkCount-count").toCountOrZero(),
            inApplicationPeriod = inApplication,
            inSelectionPeriod = inSelection,
            closed = closed || (!inApplication && !inSelection),
            deadlineLabel = deadlineLabel,
            deadlineAt = deadlineLabel,
            intro = intro,
            departments = departments,
            sections = parseSections(doc),
        )
    }

    private fun parseWork(node: Element): KakuyomuContestWork? {
        val titleLink = node.selectFirst("a.widget-workBox-titleLabel")
            ?: node.selectFirst(".widget-workBox-title a")
            ?: return null
        val workId = workIdOf(titleLink.attr("href"))
        if (workId.isEmpty()) return null
        val title = titleLink.attr("title").trim().ifEmpty { titleLink.text().trim() }
        val authorLink = node.selectFirst("a.widget-workBox-authorLabel")
        val updated = node.selectFirst("time.widget-workBox-dateUpdated")
        val fresh = node.selectFirst(".widget-workIcons-new")
        return KakuyomuContestWork(
            workId = workId,
            title = title,
            catchphrase = node.textOf(".widget-workBox-catchphrase-title"),
            authorName = authorLink?.text()?.trim().orEmpty(),
            authorScreenName = authorScreenNameOf(authorLink?.attr("href").orEmpty()),
            reviewPoints = node.textOf(".widget-work-reviewPoints").toCountOrZero(),
            genreLabel = node.textOf(".widget-workBox-genre"),
            serialStatusLabel = node.textOf(".widget-workBox-statusLabel"),
            episodeCount = node.textOf(".widget-workBox-episodeCount").toCountOrZero(),
            rank = node.textOf(".widget-workBox-rank").toCountOrZero(),
            updatedAt = updated?.attr("datetime").orEmpty(),
            updatedLabel = updated?.text()?.trim().orEmpty(),
            freshNote = fresh?.attr("data-ui-tooltip-label").orEmpty().trim(),
        )
    }

    /** 部門下拉的 value 是 `?contest_category_number=N`，第一项是编号 0 的总合。 */
    private fun parseCategories(doc: Document): List<KakuyomuContestCategory> =
        doc.select("#filter-categories option").mapIndexedNotNull { index, option ->
            val label = option.text().trim()
            if (label.isEmpty()) return@mapIndexedNotNull null
            val number = CATEGORY_NUMBER.find(option.attr("value"))?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: if (index == 0) 0 else null
            number?.let { KakuyomuContestCategory(number = it, name = label) }
        }

    /** 要项页正文按 h3 分节，部门描述已经单独抽成 departments，这里跳过不重复。 */
    private fun parseSections(doc: Document): List<KakuyomuContestSection> {
        val nodes = doc.select("#contest-body h3, #contest-body p, #contest-body li, #contest-body table tr")
        val sections = mutableListOf<KakuyomuContestSection>()
        var currentTitle = ""
        var lines = mutableListOf<String>()
        fun flush() {
            if (currentTitle.isNotEmpty() && lines.isNotEmpty()) {
                sections.add(KakuyomuContestSection(currentTitle, lines.toList()))
            }
            lines = mutableListOf()
        }
        nodes.forEach { node ->
            if (insideDepartment(node)) return@forEach
            if (node.tagName() == "h3") {
                flush()
                currentTitle = node.text().trim()
                return@forEach
            }
            if (currentTitle.isEmpty()) return@forEach
            if (lines.size >= SECTION_LINES_MAX) return@forEach
            val text = node.text().trim()
            if (text.isEmpty() || text.length > SECTION_LINE_MAX) return@forEach
            if (lines.lastOrNull() == text) return@forEach
            lines.add(text)
        }
        flush()
        return sections
    }

    private fun insideDepartment(node: Element): Boolean =
        node.parents().any { it.id() == "recruitmentDepartment" }

    private fun hasNextPage(doc: Document, page: Int): Boolean {
        val token = "page=${page + 1}"
        return doc.select("a[href]").any { link ->
            val href = link.attr("href")
            href.contains("?$token") || href.contains("&$token")
        }
    }

    private fun authorScreenNameOf(href: String): String =
        href.trim().trimStart('/').removePrefix("users/").trim('/')

    private fun Element.textOf(selector: String): String =
        selectFirst(selector)?.text()?.trim().orEmpty()

    /** 件数、名次都带千分位，去掉逗号只留数字。 */
    private fun String.toCountOrZero(): Int =
        replace(",", "").filter { it.isDigit() }.toIntOrNull() ?: 0

    private fun workIdOf(href: String): String =
        WORK_ID.find(href)?.groupValues?.getOrNull(1).orEmpty()

    private val WORK_ID = Regex("/works/(\\d+)")
    private val CATEGORY_NUMBER = Regex("contest_category_number=(\\d+)")
}