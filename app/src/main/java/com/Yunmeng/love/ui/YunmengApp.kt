package com.Yunmeng.love.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.Yunmeng.love.R
import com.Yunmeng.love.feature.bookshelf.BookshelfScreen
import com.Yunmeng.love.feature.editor.EditorScreen
import com.Yunmeng.love.feature.graph.GraphScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuAuthorScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuContestDetailScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuContestWorksScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuContestsScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuEpisodeScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuFavoritesScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuPublicationScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuPublicationsScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuTagWorksScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuUserEventDetailScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuUserEventsScreen
import com.Yunmeng.love.feature.kakuyomu.KakuyomuWorkScreen
import com.Yunmeng.love.feature.outline.OutlineScreen
import com.Yunmeng.love.feature.reader.ReaderScreen
import com.Yunmeng.love.feature.reader.ReadingScreen
import com.Yunmeng.love.feature.recycle.RecycleBinScreen
import com.Yunmeng.love.feature.search.SearchScreen
import com.Yunmeng.love.feature.settings.SettingsScreen
import com.Yunmeng.love.feature.stats.StatsScreen
import com.Yunmeng.love.feature.workspace.WorkspaceScreen
import com.Yunmeng.love.feature.workspace.WriterScreen
import com.Yunmeng.love.ui.navigation.CompactBottomBar
import com.Yunmeng.love.ui.navigation.Routes
import com.Yunmeng.love.ui.navigation.TopLevelDestination


/** 连续两次返回键的间隔阈值，超过则重新计时，与旧版一致。 */
private const val BACK_EXIT_INTERVAL_MS = 2_000L

/**
 * 应用根组合。
 *
 * @param startRoute 仅压测包会传：`am start` 带 extra 时直接把这个路由当起始页，
 *   用来在没有 GPU 的模拟器上绕开书架/作品页的点击链路，采集写作台与阅读器的 profile。
 *   正式包恒为 null，起始页仍是书架。
 * @param deepLinkRoute 仅压测包会传：需要作品/章节 ID 的页面（如阅读正文页）不能当起始页，
 *   因为起始目的地不会解析路径参数，`novelId` 会退成 0。这里改成起始页组合完成后再 navigate 推入。
 *   正式包恒为 null。
 */
@Composable
fun YunmengApp(startRoute: String? = null, deepLinkRoute: String? = null) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // 底栏只在根页面显示；子页面（作品详情、正文）不带底栏
    val isRootPage = TopLevelDestination.entries.any { it.route == currentRoute }
    val currentBaseRoute = currentRoute?.substringBefore('/')

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lastBackAt = remember { mutableLongStateOf(0L) }

    // 返回键处理：子页面回到来源根页面，根页面两秒内再次返回才退出应用
    BackHandler {
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack()
            return@BackHandler
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastBackAt.longValue <= BACK_EXIT_INTERVAL_MS) {
            activity?.finish()
        } else {
            lastBackAt.longValue = now
            Toast.makeText(context, R.string.press_again_to_exit, Toast.LENGTH_SHORT).show()
        }
    }

    // testTagsAsResourceId 让 Compose 的 testTag 出现在无障碍树的 resource-id 上，
    // 压测脚本才能靠稳定锚点定位控件，而不是靠中文文案或屏幕坐标。
    Box(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        Scaffold(
            bottomBar = {
                if (isRootPage) {
                    CompactBottomBar(
                        currentBaseRoute = currentBaseRoute,
                        onSelect = { destination -> navController.switchRoot(destination) },
                    )
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                // 压测包带 extra 时直达指定根页面，否则照常从书架起
                startDestination = startRoute ?: Routes.BOOKSHELF,
                modifier = Modifier.padding(innerPadding),
                // 页面切换直接换，不做滑动或淡入淡出：站点内容本身有加载态，
                // 过渡动画只会额外多出一段「页面在动、内容还没来」的等待观感。
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None },
            ) {
                composable(Routes.BOOKSHELF) {
                    BookshelfScreen(
                        onOpenNovel = { novelId -> navController.navigate(Routes.writer(novelId)) },
                        onOpenStats = { navController.navigate(Routes.STATS) },
                        onOpenRecycle = { navController.navigate(Routes.RECYCLE) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    )
                }
                composable(Routes.KAKUYOMU) {
                    KakuyomuScreen(
                        onOpenWork = { work ->
                            navController.navigate(Routes.kakuyomuWork(workId = work.id, rank = work.rank))
                        },
                        onOpenFavorites = { navController.navigate(Routes.KAKUYOMU_FAVORITES) },
                        onOpenPublications = { navController.navigate(Routes.KAKUYOMU_PUBLICATIONS) },
                        onOpenContests = { navController.navigate(Routes.KAKUYOMU_CONTESTS) },
                        onOpenUserEvents = { navController.navigate(Routes.KAKUYOMU_USER_EVENTS) },
                    )
                }
                composable(Routes.KAKUYOMU_CONTESTS) {
                    KakuyomuContestsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenWorks = { slug, title, _ ->
                            navController.navigate(Routes.kakuyomuContestWorks(slug = slug, title = title))
                        },
                    )
                }
                composable(
                    Routes.KAKUYOMU_CONTEST_WORKS_ROUTE,
                    arguments = listOf(
                        navArgument("slug") { type = NavType.StringType },
                        navArgument("title") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = ""
                        },
                        navArgument("category") {
                            type = NavType.IntType
                            defaultValue = 0
                        },
                    ),
                ) { entry ->
                    val slug = entry.arguments?.getString("slug").orEmpty()
                    val contestTitle = entry.arguments?.getString("title").orEmpty()
                    KakuyomuContestWorksScreen(
                        slug = slug,
                        initialTitle = contestTitle,
                        startCategory = entry.arguments?.getInt("category") ?: 0,
                        onBack = { navController.popBackStack() },
                        onOpenWork = { workId ->
                            navController.navigate(Routes.kakuyomuWork(workId = workId, rank = 0))
                        },
                        onOpenDetail = {
                            navController.navigate(
                                Routes.kakuyomuContestDetail(slug = slug, title = contestTitle)
                            )
                        },
                    )
                }
                composable(
                    Routes.KAKUYOMU_CONTEST_DETAIL_ROUTE,
                    arguments = listOf(
                        navArgument("slug") { type = NavType.StringType },
                        navArgument("title") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = ""
                        },
                        navArgument("closed") {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                    ),
                ) { entry ->
                    KakuyomuContestDetailScreen(
                        slug = entry.arguments?.getString("slug").orEmpty(),
                        initialTitle = entry.arguments?.getString("title").orEmpty(),
                        closed = entry.arguments?.getBoolean("closed") ?: false,
                        onBack = { navController.popBackStack() },
                        onOpenWorks = { nextSlug, nextTitle, category ->
                            navController.navigate(
                                Routes.kakuyomuContestWorks(
                                    slug = nextSlug,
                                    title = nextTitle,
                                    category = category,
                                )
                            )
                        },
                    )
                }
                composable(Routes.KAKUYOMU_USER_EVENTS) {
                    KakuyomuUserEventsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { id, title ->
                            navController.navigate(Routes.kakuyomuUserEventDetail(eventId = id, title = title))
                        },
                    )
                }
                composable(
                    Routes.KAKUYOMU_USER_EVENT_DETAIL_ROUTE,
                    arguments = listOf(
                        navArgument("eventId") { type = NavType.StringType },
                        navArgument("title") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = ""
                        },
                    ),
                ) { entry ->
                    KakuyomuUserEventDetailScreen(
                        id = entry.arguments?.getString("eventId").orEmpty(),
                        initialTitle = entry.arguments?.getString("title").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onOpenWork = { workId ->
                            navController.navigate(Routes.kakuyomuWork(workId = workId, rank = 0))
                        },
                    )
                }
                composable(Routes.KAKUYOMU_PUBLICATIONS) {
                    KakuyomuPublicationsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenPublication = { slug, title ->
                            navController.navigate(Routes.kakuyomuPublication(slug = slug, title = title))
                        },
                    )
                }
                composable(Routes.KAKUYOMU_FAVORITES) {
                    KakuyomuFavoritesScreen(
                        onBack = { navController.popBackStack() },
                        onOpenWork = { workId ->
                            navController.navigate(Routes.kakuyomuWork(workId = workId, rank = 0))
                        },
                    )
                }
                composable(
                    route = Routes.KAKUYOMU_WORK_ROUTE,
                    arguments = listOf(
                        navArgument("workId") { type = NavType.StringType },
                        navArgument("rank") { type = NavType.IntType },
                    ),
                ) { entry ->
                    val workId = entry.arguments?.getString("workId").orEmpty()
                    val rank = entry.arguments?.getInt("rank") ?: 0
                    KakuyomuWorkScreen(
                        workId = workId,
                        initialTitle = "",
                        initialRank = rank,
                        onBack = { navController.popBackStack() },
                        onOpenEpisode = { id, episodeId, _ ->
                            navController.navigate(Routes.kakuyomuEpisode(workId = id, episodeId = episodeId))
                        },
                        onOpenPublication = { slug, title ->
                            navController.navigate(Routes.kakuyomuPublication(slug = slug, title = title))
                        },
                        onOpenAuthor = { screenName, authorName ->
                            navController.navigate(
                                Routes.kakuyomuAuthor(
                                    screenName = screenName,
                                    authorName = authorName,
                                    currentWorkId = workId,
                                ),
                            )
                        },
                        onOpenTag = { tag ->
                            navController.navigate(Routes.kakuyomuTagWorks(tag = tag))
                        },
                    )
                }
                composable(
                    route = Routes.KAKUYOMU_TAG_WORKS_ROUTE,
                    arguments = listOf(
                        navArgument("tag") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = ""
                        },
                    ),
                ) { entry ->
                    KakuyomuTagWorksScreen(
                        tag = entry.arguments?.getString("tag").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onOpenWork = { id ->
                            navController.navigate(Routes.kakuyomuWork(workId = id, rank = 0))
                        },
                    )
                }
                composable(
                    route = Routes.KAKUYOMU_AUTHOR_ROUTE,
                    arguments = listOf(
                        navArgument("screenName") { type = NavType.StringType },
                        navArgument("name") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = ""
                        },
                        navArgument("workId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = ""
                        },
                    ),
                ) { entry ->
                    val screenName = entry.arguments?.getString("screenName").orEmpty()
                    KakuyomuAuthorScreen(
                        screenName = screenName,
                        initialName = entry.arguments?.getString("name").orEmpty(),
                        currentWorkId = entry.arguments?.getString("workId").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onOpenWork = { id, _ ->
                            navController.navigate(Routes.kakuyomuWork(workId = id, rank = 0))
                        },
                        onOpenPublication = { slug, title ->
                            navController.navigate(Routes.kakuyomuPublication(slug = slug, title = title))
                        },
                    )
                }
                composable(
                    route = Routes.KAKUYOMU_PUBLICATION_ROUTE,
                    arguments = listOf(
                        navArgument("slug") { type = NavType.StringType },
                        navArgument("title") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = ""
                        },
                    ),
                ) { entry ->
                    val slug = entry.arguments?.getString("slug").orEmpty()
                    KakuyomuPublicationScreen(
                        slug = slug,
                        initialTitle = entry.arguments?.getString("title").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onOpenWork = { id, _ ->
                            navController.navigate(Routes.kakuyomuWork(workId = id, rank = 0))
                        },
                        onOpenPublication = { nextSlug, nextTitle ->
                            navController.navigate(
                                Routes.kakuyomuPublication(slug = nextSlug, title = nextTitle),
                            )
                        },
                    )
                }
                composable(
                    route = Routes.KAKUYOMU_EPISODE_ROUTE,
                    arguments = listOf(
                        navArgument("workId") { type = NavType.StringType },
                        navArgument("episodeId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val workId = entry.arguments?.getString("workId").orEmpty()
                    val episodeId = entry.arguments?.getString("episodeId").orEmpty()
                    KakuyomuEpisodeScreen(
                        workId = workId,
                        episodeId = episodeId,
                        initialTitle = "",
                        onBack = { navController.popBackStack() },
                        onOpenEpisode = { id, episode, _ ->
                            // 同一部作品内换话是「替换」当前阅读页，不是继续往返回栈里压：
                            // 否则连翻几话后按返回，退回去的是上一话，看起来像返回失效、没回作品详细页。
                            navController.navigate(Routes.kakuyomuEpisode(workId = id, episodeId = episode)) {
                                popUpTo(Routes.KAKUYOMU_EPISODE_ROUTE) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        onOpenAuthor = { screenName, authorName ->
                            navController.navigate(
                                Routes.kakuyomuAuthor(
                                    screenName = screenName,
                                    authorName = authorName,
                                    currentWorkId = workId,
                                ),
                            )
                        },
                    )
                }
                composable(Routes.STATS) {
                    StatsScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.RECYCLE) {
                    RecycleBinScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.SEARCH) {
                    SearchScreen(
                        onBack = { navController.popBackStack() },
                        onOpenChapter = { novelId, chapterId ->
                            navController.navigate(Routes.editor(novelId = novelId, chapterId = chapterId))
                        },
                    )
                }
                composable(Routes.WORKSPACE) {
                    WorkspaceScreen(onOpenNovel = { novelId -> navController.navigate(Routes.writer(novelId)) })
                }
                composable(Routes.READER) {
                    ReaderScreen(onOpenNovel = { novelId -> navController.navigate(Routes.reader(novelId)) })
                }
                composable(
                    route = Routes.READER_ROUTE,
                    arguments = listOf(
                        navArgument("novelId") { type = NavType.LongType },
                        navArgument("chapterId") {
                            type = NavType.LongType
                            defaultValue = -1L
                        },
                    ),
                ) { entry ->
                    val startChapterId = entry.arguments?.getLong("chapterId") ?: -1L
                    ReadingScreen(
                        novelId = entry.arguments?.getLong("novelId") ?: 0L,
                        startChapterId = startChapterId.takeIf { it > 0L },
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(
                    route = Routes.WRITER_ROUTE,
                    arguments = listOf(navArgument("novelId") { type = NavType.LongType }),
                ) { entry ->
                    val novelId = entry.arguments?.getLong("novelId") ?: 0L
                    WriterScreen(
                        novelId = novelId,
                        onBack = { navController.popBackStack() },
                        onOpenChapter = { chapterId ->
                            navController.navigate(Routes.editor(novelId = novelId, chapterId = chapterId))
                        },
                        onReadChapter = { chapterId ->
                            navController.navigate(Routes.reader(novelId = novelId, chapterId = chapterId))
                        },
                        onOpenOutline = { navController.navigate(Routes.outline(novelId = novelId)) },
                        onOpenGraph = { navController.navigate(Routes.graph(novelId = novelId)) },
                    )
                }
                composable(
                    route = Routes.OUTLINE_ROUTE,
                    arguments = listOf(navArgument("novelId") { type = NavType.LongType }),
                ) { entry ->
                    val novelId = entry.arguments?.getLong("novelId") ?: 0L
                    OutlineScreen(
                        novelId = novelId,
                        onBack = { navController.popBackStack() },
                        onOpenChapter = { chapterId ->
                            navController.navigate(Routes.editor(novelId = novelId, chapterId = chapterId))
                        },
                    )
                }
                composable(
                    route = Routes.GRAPH_ROUTE,
                    arguments = listOf(navArgument("novelId") { type = NavType.LongType }),
                ) { entry ->
                    val novelId = entry.arguments?.getLong("novelId") ?: 0L
                    GraphScreen(
                        novelId = novelId,
                        onBack = { navController.popBackStack() },
                        onOpenChapter = { chapterId ->
                            navController.navigate(Routes.editor(novelId = novelId, chapterId = chapterId))
                        },
                    )
                }
                composable(
                    route = Routes.EDITOR_ROUTE,
                    arguments = listOf(
                        navArgument("novelId") { type = NavType.LongType },
                        navArgument("chapterId") { type = NavType.LongType },
                    ),
                ) { entry ->
                    EditorScreen(
                        novelId = entry.arguments?.getLong("novelId") ?: 0L,
                        chapterId = entry.arguments?.getLong("chapterId") ?: 0L,
                        onBack = { navController.popBackStack() },
                        onReadChapter = {
                            val readingNovelId = entry.arguments?.getLong("novelId") ?: 0L
                            val readingChapterId = entry.arguments?.getLong("chapterId") ?: 0L
                            navController.navigate(Routes.reader(readingNovelId, readingChapterId))
                        },
                        onOpenOutline = {
                            val outlineNovelId = entry.arguments?.getLong("novelId") ?: 0L
                            navController.navigate(Routes.outline(outlineNovelId))
                        },
                        onOpenGraph = {
                            val graphNovelId = entry.arguments?.getLong("novelId") ?: 0L
                            navController.navigate(Routes.graph(graphNovelId))
                        },
                        onOpenChapter = { newChapterId ->
                            // 编辑器里新建章节后直接落到新章节，返回键回到写作台而不是停留在旧章节
                            val editingNovelId = entry.arguments?.getLong("novelId") ?: 0L
                            val oldChapterId = entry.arguments?.getLong("chapterId") ?: 0L
                            navController.navigate(Routes.editor(editingNovelId, newChapterId)) {
                                popUpTo(Routes.editor(editingNovelId, oldChapterId)) { inclusive = true }
                            }
                        },
                    )
                }
            }
        }

        // 压测包专用：带 ID 的页面要靠 navigate 推入，起始目的地不会解析路径参数。
        // 放在 Scaffold 之后执行，此时 NavHost 已经设好图，navigate 才有落点。
        LaunchedEffect(deepLinkRoute) {
            if (deepLinkRoute != null) {
                navController.navigate(deepLinkRoute) { launchSingleTop = true }
            }
        }

        // 状态栏区域统一涂成顶栏同色。
        // 各页面顶栏都位于根 Scaffold 的 content 内，而页面级 Scaffold 会消费 window insets，
        // 顶栏组件内部读到的状态栏高度会退化为 0，导致只有不在 Scaffold 内的书架页生效。
        // 这里在根层（根 Scaffold 之外、未消费 insets）读取真实状态栏高度并绘制同色块，
        // 绘制顺序在页面内容之上，可同时盖掉顶栏阴影向上溢出到状态栏的一道横线。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.surface),
        )
    }
}

/** 根页面切换：保留各自页面状态，避免重复入栈。 */
private fun androidx.navigation.NavHostController.switchRoot(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}