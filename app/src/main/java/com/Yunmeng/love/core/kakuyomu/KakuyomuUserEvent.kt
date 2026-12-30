package com.Yunmeng.love.core.kakuyomu

/**
 * 自主企划（站点 user_events）卡片。
 *
 * 与赛事（contests）不是一回事：赛事由站点官方办，自主企划由用户自己发起，
 * 列表页给出「開催中」与「終了」两段，卡片上带参加作品数与受付截止原文。
 */
data class KakuyomuUserEvent(
    val id: String,
    val title: String = "",
    val description: String = "",
    val workCount: Int = 0,
    val statusLabel: String = "",
    val deadlineNote: String = "",
    val deadlineAt: String = "",
    val startedAt: String = "",
    val ended: Boolean = false,
) {
    val path: String get() = "/user_events/$id"

    /** 卡片与头部展示用：把企划说明里的换行与连续空格压成一行。 */
    val briefDescription: String get() = description.replace(WHITESPACE, " ").trim()

    val hasDescription: Boolean get() = briefDescription.isNotEmpty()

    /** 已结束的企划站点不给截止文案，这时不占位。 */
    val hasDeadline: Boolean get() = deadlineNote.isNotBlank()

    val hasWorkCount: Boolean get() = workCount > 0

    val hasStatusLabel: Boolean get() = statusLabel.isNotBlank()

    companion object {
        private val WHITESPACE = Regex("\\s+")
    }
}

/** `/user_events` 首页：開催中与最新结束两段，一次给全，不分页。 */
data class KakuyomuUserEventFeed(
    val opened: List<KakuyomuUserEvent> = emptyList(),
    val ended: List<KakuyomuUserEvent> = emptyList(),
) {
    val isEmpty: Boolean get() = opened.isEmpty() && ended.isEmpty()

    val total: Int get() = opened.size + ended.size
}

/** `/user_events/closed?page=N`：站点每页 150 条，段头给的是全部已结束企划数。 */
data class KakuyomuUserEventClosedFeed(
    val items: List<KakuyomuUserEvent> = emptyList(),
    val page: Int = 1,
    val total: Int = 0,
    val hasMore: Boolean = false,
) {
    val isEmpty: Boolean get() = items.isEmpty()
}

/** 自主企划里挂着的参加作品，卡片结构沿用站点作品卡那一套，没有名次。 */
data class KakuyomuUserEventWork(
    val workId: String,
    val title: String = "",
    val authorName: String = "",
    val authorScreenName: String = "",
    val introduction: String = "",
    val genreLabel: String = "",
    val serialStatusLabel: String = "",
    val episodeCount: Int = 0,
    val characterCount: Int = 0,
    val reviewPoints: String = "",
    val updatedLabel: String = "",
) {
    val briefIntroduction: String get() = introduction.replace(WHITESPACE, " ").trim()

    val hasIntroduction: Boolean get() = briefIntroduction.isNotEmpty()

    val hasAuthor: Boolean get() = authorName.isNotBlank()

    companion object {
        private val WHITESPACE = Regex("\\s+")
    }
}

/**
 * 自主企划详情 `/user_events/{id}`。
 *
 * 正文只取 `#userEvent-description` 里 itemprop=description 的那一段，
 * 外层 section 还带着「企画内容」小标题，取整段会把标题算进正文。
 */
data class KakuyomuUserEventDetail(
    val id: String,
    val event: KakuyomuUserEvent? = null,
    val organizerName: String = "",
    val organizerScreenName: String = "",
    val createdNote: String = "",
    val description: String = "",
    val howToApply: String = "",
    val notices: List<String> = emptyList(),
    val works: List<KakuyomuUserEventWork> = emptyList(),
) {
    val title: String get() = event?.title.orEmpty()

    val hasOrganizer: Boolean get() = organizerName.isNotBlank()

    /**
     * 与列表卡片上那段企划内容是同一份文本：两边都按这个压掉换行的形态送去翻，
     * 才不会因为空白不同被当成两段原文、翻出两种译法。
     */
    val briefDescription: String get() = description.replace(WHITESPACE, " ").trim()

    val hasDescription: Boolean get() = description.isNotBlank()

    val hasHowToApply: Boolean get() = howToApply.isNotBlank()

    val workCount: Int get() = works.size

    val isEmpty: Boolean get() = title.isEmpty()

    companion object {
        private val WHITESPACE = Regex("\\s+")
    }
}

