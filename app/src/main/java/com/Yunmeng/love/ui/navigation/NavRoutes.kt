package com.Yunmeng.love.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Navigation 3 的路由键。
 *
 * 每个目的地都是 [Route] 的嵌套类型，访问写作 `Route.Bookshelf`、`Route.Reader(...)`。
 * 参数直接作为字段，不再拼字符串、也不再解析 arguments。
 */
@Serializable
sealed interface Route : NavKey {

    @Serializable
    data object Bookshelf : Route

    @Serializable
    data object Kakuyomu : Route

    @Serializable
    data object Stats : Route

    @Serializable
    data object Recycle : Route

    @Serializable
    data object CloudSync : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data object About : Route

    @Serializable
    data object Help : Route

    @Serializable
    data object Translation : Route

    @Serializable
    data object Search : Route

    @Serializable
    data object Workspace : Route

    @Serializable
    data object ReaderHome : Route

    @Serializable
    data class Reader(val novelId: Long, val chapterId: Long = -1L) : Route

    @Serializable
    data class Writer(val novelId: Long) : Route

    /**
     * 点开一部作品：不再先落到章节目录，而是直接进章节编辑器。
     *
     * 这个目的地只做「找第一章（没有就建第一章）」这一件事，找到后立刻跳到 Editor，
     * 自己不留栈；目录改为编辑器内向右滑出的侧滑栏。
     */
    @Serializable
    data class NovelEntry(val novelId: Long) : Route

    @Serializable
    data class Outline(val novelId: Long) : Route

    @Serializable
    data class Graph(val novelId: Long) : Route

    @Serializable
    data class Editor(val novelId: Long, val chapterId: Long) : Route

    @Serializable
    data class KakuyomuWork(val workId: String, val rank: Int) : Route

    @Serializable
    data class KakuyomuEpisode(val workId: String, val episodeId: String) : Route

    @Serializable
    data object KakuyomuFavorites : Route

    @Serializable
    data class KakuyomuPublications(
        val genre: String = "",
        /** 从书籍详情的书系行进来时带着书系分类 id 与名字。 */
        val labelId: String = "",
        val labelName: String = "",
    ) : Route

    @Serializable
    data object KakuyomuContests : Route

    @Serializable
    data class KakuyomuContestWorks(
        val slug: String,
        val title: String = "",
        val category: Int = 0,
    ) : Route

    @Serializable
    data class KakuyomuContestDetail(
        val slug: String,
        val title: String = "",
        val closed: Boolean = false,
    ) : Route

    @Serializable
    data class KakuyomuTagWorks(val tag: String) : Route

    @Serializable
    data class KakuyomuAuthor(
        val screenName: String,
        val authorName: String = "",
        val currentWorkId: String = "",
    ) : Route

    @Serializable
    data object KakuyomuUserEvents : Route

    @Serializable
    data class KakuyomuUserEventDetail(val eventId: String, val title: String = "") : Route

    @Serializable
    data class KakuyomuPublication(val slug: String, val title: String = "") : Route
}