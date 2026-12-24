package com.Yunmeng.love.ui.navigation

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.ui.graphics.vector.ImageVector
import com.Yunmeng.love.R

/**
 * 全局路由表。
 *
 * 底部导航只保留书架与轻小说两个根页面，与旧版 HomeState.rootPages 一致；
 * 统计、回收站、云同步、设置、关于、帮助、在线翻译都是子页面，
 * 从根页面进入后带滑动动效，返回时回到来源根页面。
 */
object Routes {
    // 根页面（底部导航占位）
    const val BOOKSHELF = "bookshelf"
    const val KAKUYOMU = "kakuyomu"

    // 子页面
    const val STATS = "stats"
    const val RECYCLE = "recycle"
    const val CLOUD_SYNC = "cloud_sync"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val HELP = "help"
    const val TRANSLATION = "translation"
    const val SEARCH = "search"
    const val WORKSPACE = "workspace"
    const val READER = "reader"

    const val READER_ROUTE = "reader/{novelId}?chapterId={chapterId}"
    fun reader(novelId: Long, chapterId: Long = -1L) = "reader/$novelId?chapterId=$chapterId"

    const val WRITER_ROUTE = "writer/{novelId}"
    fun writer(novelId: Long) = "writer/$novelId"

    // 大纲编辑器：从写作台顶部进入，操作的是同一部作品的大纲树
    const val OUTLINE_ROUTE = "outline/{novelId}"
    fun outline(novelId: Long) = "outline/$novelId"

    // 白板/图谱：与大纲并列的作品级画布，从写作台顶部进入
    const val GRAPH_ROUTE = "graph/{novelId}"
    fun graph(novelId: Long) = "graph/$novelId"

    const val EDITOR_ROUTE = "editor/{novelId}/{chapterId}"
    fun editor(novelId: Long, chapterId: Long) = "editor/$novelId/$chapterId"

    // 轻小说子页面：作品详情与目录、单话正文
    const val KAKUYOMU_WORK_ROUTE = "kakuyomu_work/{workId}/{rank}"
    fun kakuyomuWork(workId: String, rank: Int) = "kakuyomu_work/$workId/$rank"

    const val KAKUYOMU_EPISODE_ROUTE = "kakuyomu_episode/{workId}/{episodeId}"

    const val KAKUYOMU_FAVORITES = "kakuyomu_favorites"
    const val KAKUYOMU_PUBLICATIONS = "kakuyomu_publications"
    const val KAKUYOMU_CONTESTS = "kakuyomu_contests"

    // 赛事作品榜：slug 是赛事地址最后一段，category 是从要项页点某个部門进来时的编号，0 表示总合
    const val KAKUYOMU_CONTEST_WORKS_ROUTE = "kakuyomu_contest_works/{slug}?title={title}&category={category}"
    fun kakuyomuContestWorks(slug: String, title: String, category: Int = 0) =
        "kakuyomu_contest_works/${Uri.encode(slug)}?title=${Uri.encode(title)}&category=$category"

    // 赛事要项：closed 说明这场是不是已经公布结果，用于头部状态判定
    const val KAKUYOMU_CONTEST_DETAIL_ROUTE = "kakuyomu_contest_detail/{slug}?title={title}&closed={closed}"
    fun kakuyomuContestDetail(slug: String, title: String, closed: Boolean = false) =
        "kakuyomu_contest_detail/${Uri.encode(slug)}?title=${Uri.encode(title)}&closed=$closed"
    fun kakuyomuEpisode(workId: String, episodeId: String) = "kakuyomu_episode/$workId/$episodeId"

    // 标签作品页：标签是作者自由文本，原文编码后作查询参数，进页面再用它拼站点 /tags 路径
    const val KAKUYOMU_TAG_WORKS_ROUTE = "kakuyomu_tag_works?tag={tag}"
    fun kakuyomuTagWorks(tag: String) = "kakuyomu_tag_works?tag=${Uri.encode(tag)}"

    // 作者作品页：列出该作者按最后更新倒序的公开作品；workId 是进来之前正在看的那部，用于从列表隐去
    const val KAKUYOMU_AUTHOR_ROUTE = "kakuyomu_author/{screenName}?name={name}&workId={workId}"
    fun kakuyomuAuthor(screenName: String, authorName: String, currentWorkId: String = "") =
        "kakuyomu_author/${Uri.encode(screenName)}?name=${Uri.encode(authorName)}" +
            "&workId=${Uri.encode(currentWorkId)}"

    // 自主企划（用户动态）：列表两栏在同一个页面切，详情按企划 ID 进
    const val KAKUYOMU_USER_EVENTS = "kakuyomu_user_events"

    // 企划详情：id 是站点数字 ID，title 只用于加载期顶栏，取不到时留空
    const val KAKUYOMU_USER_EVENT_DETAIL_ROUTE = "kakuyomu_user_event_detail/{eventId}?title={title}"
    fun kakuyomuUserEventDetail(eventId: String, title: String) =
        "kakuyomu_user_event_detail/${Uri.encode(eventId)}?title=${Uri.encode(title)}"

    // 书籍化作品详情：slug 是站点书籍标识，title 只用于加载期顶栏，取不到时留空
    const val KAKUYOMU_PUBLICATION_ROUTE = "kakuyomu_publication/{slug}?title={title}"
    fun kakuyomuPublication(slug: String, title: String) =
        "kakuyomu_publication/${Uri.encode(slug)}?title=${Uri.encode(title)}"
}

/**
 * 底部导航项。
 *
 * 与旧版一致只有两项：书架、轻小说；图标 24dp，文字使用 labelMedium。
 */
enum class TopLevelDestination(
    val route: String,
    val icon: ImageVector,
    val labelResId: Int,
) {
    Bookshelf(Routes.BOOKSHELF, Icons.Filled.AutoStories, R.string.nav_bookshelf),
    Kakuyomu(Routes.KAKUYOMU, Icons.AutoMirrored.Filled.MenuBook, R.string.nav_kakuyomu),
}