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
        // 报名中、评选中的赛事给的是 appliedWorksList；已公布结果的赛事站点把这页换成了
        // 「受賞作 + 最終選考対象作品」的名单，没有 appliedWorksList，得另走一套解析
        val applied = doc.select("#appliedWorksList-inner .widget-workBox").mapNotNull { parseWork(it) }
        val resultMode = applied.isEmpty()
        val resultWorks = if (resultMode) parseResultWorks(doc) else emptyList()
        val works = applied.ifEmpty { resultWorks }
        // 结果页的部门是名单分组而不是筛选参数，给了也没法用，这里不再出部门下拉
        val categories = if (resultMode && resultWorks.isNotEmpty()) emptyList() else parseCategories(doc)
        return KakuyomuContestWorkFeed(
            slug = slug,
            title = title,
            workCount = doc.textOf("#contestHeader-appliedWorkCount-count").toCountOrZero(),
            categories = categories,
            works = works,
            page = page,
            // 名单页一次性给全，没有下一页按钮，别让「看后面的名次」白点
            hasNextPage = !resultMode && hasNextPage(doc, page),
            ranked = doc.select(".widget-workBox-rank").isNotEmpty() || order == KakuyomuContestOrder.Weekly,
        )
    }

    /**
     * 已公布结果赛事的名单页：受賞作在 `#result-inner` 的各奖项下（`.prize-workInfo`），
     * 最終選考対象作品在 `#nominatedWorksList` 里按部门分段（`.widget-workCatchphrase`）。
     * 站点不给这一页的分页与部门参数，所以只按站点顺序把两段名单取回来。
     */
    private fun parseResultWorks(doc: Document): List<KakuyomuContestWork> {
        val awarded = doc.select("#result-inner .prize-workInfo").mapNotNull { info ->
            val link = info.selectFirst("h4.prize-title a")
                ?: info.selectFirst(".prize-catchphrase a")
                ?: return@mapNotNull null
            val workId = workIdOf(link.attr("href"))
            if (workId.isEmpty()) return@mapNotNull null
            val author = info.selectFirst(".prize-author a")
            KakuyomuContestWork(
                workId = workId,
                title = link.text().trim(),
                catchphrase = info.textOf(".prize-catchphrase"),
                authorName = author?.text()?.trim().orEmpty(),
                authorScreenName = authorScreenNameOf(author?.attr("href").orEmpty()),
                awardLabel = awardLabelOf(info),
            )
        }
        val nominated = doc.select("#nominatedWorksList .widget-workCatchphrase").mapNotNull { node ->
            val link = node.selectFirst("a.widget-workCatchphrase-titleLabel")
                ?: node.selectFirst("h4 a")
                ?: return@mapNotNull null
            val workId = workIdOf(link.attr("href"))
            if (workId.isEmpty()) return@mapNotNull null
            val author = node.selectFirst("a.widget-workCatchphrase-authorLabel")
            KakuyomuContestWork(
                workId = workId,
                title = link.text().trim(),
                catchphrase = node.textOf(".widget-catchphrase-title"),
                authorName = author?.text()?.trim().orEmpty(),
                authorScreenName = authorScreenNameOf(author?.attr("href").orEmpty()),
                awardLabel = departmentOf(node),
            )
        }
        // 受賞作同时也出现在入围名单里，按作品号去重，受賞的那条排前面
        val seen = LinkedHashSet<String>()
        return (awarded + nominated).filter { seen.add(it.workId) }
    }

    /** 奖项名：站点有时放在外层 `.topic`，有时放在 `.category` 上，取最近一层带 h3 的 section。 */
    private fun awardLabelOf(info: Element): String =
        info.parents()
            .firstOrNull { it.tagName() == "section" && it.selectFirst("h3") != null }
            ?.selectFirst("h3")
            ?.text()
            ?.trim()
            .orEmpty()

    /** 入围作品的部门名：`#nominatedWorksList` 按 `.nominatedWorksList-category` 分段。 */
    private fun departmentOf(node: Element): String =
        node.parents()
            .firstOrNull { it.hasClass("nominatedWorksList-category") }
            ?.selectFirst("h3")
            ?.text()
            ?.trim()
            .orEmpty()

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
            coverUrl = kakuyomuAbsoluteImageUrl(doc.selectFirst("meta[property=og:image]")?.attr("content")),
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
        href.trim().substringBefore('?').trimEnd('/').substringAfterLast('/')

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