package com.Yunmeng.love.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.editor.EditorInputSettings
import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationGenre
import com.Yunmeng.love.feature.bookshelf.BookshelfScreen
import com.Yunmeng.love.feature.editor.EditorScreen
import com.Yunmeng.love.feature.graph.GraphScreen
import com.Yunmeng.love.core.translate.TranslatePageTag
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
import com.Yunmeng.love.feature.workspace.NovelEntryScreen
import com.Yunmeng.love.feature.workspace.WorkspaceScreen
import com.Yunmeng.love.feature.workspace.WriterScreen
import com.Yunmeng.love.ui.navigation.CompactBottomBar
import com.Yunmeng.love.ui.navigation.CompactBottomBarHeight
import com.Yunmeng.love.ui.navigation.Route
import com.Yunmeng.love.ui.navigation.Routes
import com.Yunmeng.love.ui.navigation.TopLevelDestination
import androidx.navigation3.runtime.NavKey
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay


/** 连续两次返回键的间隔阈值，超过则重新计时，与旧版一致。 */
private const val BACK_EXIT_INTERVAL_MS = 2_000L

/** NavDisplay 不接受空返回栈：万一栈被清空，先递这一份兜底，下一帧再把真实栈补回来。 */
private val FallbackBackStack: List<NavKey> = listOf(Route.Bookshelf)

/**
 * 应用根组合。
 *
 */
@Composable
fun YunmengApp() {
    // Navigation 3 用类型安全的返回栈替代 NavController
    val backStack = rememberNavBackStack(Route.Bookshelf)
    val currentKey = backStack.lastOrNull()
    // 底栏只在根页面显示；子页面（作品详情、正文）不带底栏
    val isRootPage = currentKey is Route.Bookshelf || currentKey is Route.Kakuyomu
    val currentBaseRoute = when (currentKey) {
        is Route.Bookshelf -> Routes.BOOKSHELF
        is Route.Kakuyomu -> Routes.KAKUYOMU
        else -> null
    }

    // 额度日志要能按页面对账：返回栈一变就把页面名写给翻译层，
    // 翻译请求过闸门时取这一份快照，日志里就能看出次数与耗时花在排行榜还是正文页
    LaunchedEffect(currentKey) {
        TranslatePageTag.enter(currentKey?.pageLabel().orEmpty())
    }

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lastBackAt = remember { mutableLongStateOf(0L) }

    // 隐藏手机状态栏在全局生效：开关仍放在编辑器的「更多」面板里，但作用对象是整个窗口，
    // 这里在根组合统一收口。以前挂在编辑器页上，进出编辑器就要反复显隐，
    // 书架、阅读、设置这些页面照样带状态栏，观感不一致。
    val appContext = context.applicationContext as YunmengApplication
    val appEditorPreferences = remember(appContext) { EditorPreferences(appContext) }
    val appInputSettings by appEditorPreferences.inputSettings
        .collectAsStateWithLifecycle(initialValue = EditorInputSettings())
    val rootView = LocalView.current
    val rootWindow = remember(rootView, activity) { activity?.window }
    LaunchedEffect(rootWindow, rootView, appInputSettings.hideSystemStatusBar) {
        val window = rootWindow ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, rootView)
        // 下滑临时呼出的行为保持系统默认，用户想看一眼时间电量照样能拉下来
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (appInputSettings.hideSystemStatusBar) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    // 返回键处理：子页面回到来源根页面，根页面两秒内再次返回才退出应用
    BackHandler {
        if (backStack.size > 1) {
            backStack.popRoute()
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

    val layoutDirection = LocalLayoutDirection.current

    // NavDisplay 不接受空栈，读到空栈直接抛 IllegalArgumentException 把整个界面炸掉。
    // 正常操作不会走到空栈，但历史状态恢复异常或连续出栈仍可能留下一帧空表，
    // 所以递进去的永远是非空列表，同时把真实返回栈补回根页面。
    val displayBackStack: List<NavKey> = if (backStack.isEmpty()) FallbackBackStack else backStack
    LaunchedEffect(backStack.isEmpty()) {
        if (backStack.isEmpty()) backStack.add(Route.Bookshelf)
    }

    // 状态栏那一条的高度：隐藏开关只把时间、电量这些信息隐掉，高度得留着。
    // 系统把状态栏藏起来之后 WindowInsets.statusBars 会归零，页面要是跟着让位就会整体上移，
    // 顶栏贴到屏幕最上沿、根层那块同色块也一起消失，顶栏的阴影就露在屏幕顶上。
    // 这里按「实测 insets → 系统资源 status_bar_height」的顺序定一个固定高度，
    // 开关前后布局一模一样；顶边避让统一读这个值，页面里通过 LocalStatusBarHeight 取。
    val density = LocalDensity.current
    val appResources = context.resources
    val insetsStatusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // 状态栏藏起来之后普通 insets 会变 0，ignoringVisibility 那个还留着条子的真实高度，
    // 再退一步还有系统资源里的 status_bar_height，三个取最大，高度不会缩水
    val ignoringVisibilityStatusBarTop =
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val residentStatusBarTop = remember(appResources, density) {
        val resId = appResources.getIdentifier("status_bar_height", "dimen", "android")
        val px = if (resId > 0) appResources.getDimensionPixelSize(resId) else 0
        with(density) { px.toDp() }
    }
    // 三个都量不到（个别 ROM 没这个资源）时兜一个常见的 24dp，
    // 免得隐藏状态栏后整页上移 0dp、顶栏直接贴到屏幕最上沿
    val statusBarHeight = maxOf(
        insetsStatusBarTop,
        ignoringVisibilityStatusBarTop,
        residentStatusBarTop,
    ).takeIf { it > 0.dp } ?: 24.dp

    // 底边让位同样不能随路由变。以前直接把 innerPadding.bottom 交给 NavDisplay，而底栏只在根页面出现：
    // 进出编辑器的那一帧底栏一有一无，让位量立刻从「底栏 60dp」跳到「只剩导航条那一截」，
    // 转场里还挂在屏上的两页都被上下抽一下，进也抖、退也抖。
    // 这里拆成两段固定值：导航条那截对所有页面恒定，底栏那 60dp 由根页面自己按常量让出来。
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val rootPageBottomInset = (CompactBottomBarHeight - navBarBottom).coerceAtLeast(0.dp)

    // 状态栏那一条的底色与像素高度：与顶栏同色，高度用固定值而不是当前 insets，
    // 免得隐藏状态栏图标后那一条跟着 insets 归零、顶栏阴影露到屏幕顶上。
    val statusBarStripColor = MaterialTheme.colorScheme.surface
    val statusBarStripPx = with(LocalDensity.current) { statusBarHeight.toPx() }

    CompositionLocalProvider(LocalStatusBarHeight provides statusBarHeight) {
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                // 底栏只做淡入淡出，不再动页面让位：根页面底边让位是常量（见 rootPageBottomInset），
                // 转场里底栏淡走，页面的底边不会跟着抽一下。
                AnimatedVisibility(
                    visible = isRootPage,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(120)),
                ) {
                    CompactBottomBar(
                        currentBaseRoute = currentBaseRoute,
                        onSelect = { destination -> backStack.replaceRoot(destination) },
                    )
                }
            },
        ) { innerPadding ->
            // entryProvider 要 remember 住：每次重组重建会让 NavEntry 的状态错乱，表现为页面串内容
            val routeEntryProvider = remember(backStack) {
                entryProvider<NavKey> {
                entry<Route.Bookshelf> {
                    BookshelfScreen(
                        onOpenNovel = { novelId -> backStack.add(Route.NovelEntry(novelId)) },
                        onOpenStats = { backStack.add(Route.Stats) },
                        onOpenRecycle = { backStack.add(Route.Recycle) },
                        onOpenSettings = { backStack.add(Route.Settings) },
                        // 书架是根页面，底栏一直在：这 60dp 由页面自己让出来，
                        // 不跟当前路由走，进出编辑器时书架的底边一点不动
                        modifier = Modifier.padding(bottom = rootPageBottomInset),
                    )
                }
                entry<Route.Kakuyomu> {
                    KakuyomuScreen(
                        // 轻小说首页同样是根页面，底栏那 60dp 按常量自己让出来，不随路由变
                        modifier = Modifier.padding(bottom = rootPageBottomInset),
                        onOpenWork = { work ->
                            backStack.add(Route.KakuyomuWork(workId = work.id, rank = work.rank))
                        },
                        onOpenFavorites = { backStack.add(Route.KakuyomuFavorites) },
                        onOpenPublications = { backStack.add(Route.KakuyomuPublications()) },
                        onOpenContests = { backStack.add(Route.KakuyomuContests) },
                        onOpenUserEvents = { backStack.add(Route.KakuyomuUserEvents) },
                    )
                }
                entry<Route.KakuyomuContests> {
                    KakuyomuContestsScreen(
                        onBack = { backStack.popRoute() },
                        onOpenWorks = { slug, title, _ ->
                            backStack.add(Route.KakuyomuContestWorks(slug = slug, title = title))
                        },
                    )
                }
                entry<Route.KakuyomuContestWorks>(clazzContentKey = { it.toString() }) { key ->
                    val slug = key.slug
                    val contestTitle = key.title
                    KakuyomuContestWorksScreen(
                        slug = slug,
                        initialTitle = contestTitle,
                        startCategory = key.category,
                        onBack = { backStack.popRoute() },
                        onOpenWork = { workId ->
                            backStack.add(Route.KakuyomuWork(workId = workId, rank = 0))
                        },
                        onOpenDetail = {
                            backStack.add(
                                Route.KakuyomuContestDetail(slug = slug, title = contestTitle)
                            )
                        },
                    )
                }
                entry<Route.KakuyomuContestDetail>(clazzContentKey = { it.toString() }) { key ->
                    KakuyomuContestDetailScreen(
                        slug = key.slug,
                        initialTitle = key.title,
                        closed = key.closed,
                        onBack = { backStack.popRoute() },
                        onOpenWorks = { nextSlug, nextTitle, category ->
                            backStack.add(
                                Route.KakuyomuContestWorks(
                                    slug = nextSlug,
                                    title = nextTitle,
                                    category = category,
                                )
                            )
                        },
                    )
                }
                entry<Route.KakuyomuUserEvents> {
                    KakuyomuUserEventsScreen(
                        onBack = { backStack.popRoute() },
                        onOpenDetail = { id, title ->
                            backStack.add(Route.KakuyomuUserEventDetail(eventId = id, title = title))
                        },
                    )
                }
                entry<Route.KakuyomuUserEventDetail>(clazzContentKey = { it.toString() }) { key ->
                    KakuyomuUserEventDetailScreen(
                        id = key.eventId,
                        initialTitle = key.title,
                        onBack = { backStack.popRoute() },
                        onOpenWork = { workId ->
                            backStack.add(Route.KakuyomuWork(workId = workId, rank = 0))
                        },
                    )
                }
                entry<Route.KakuyomuPublications>(clazzContentKey = { it.toString() }) { route ->
                    KakuyomuPublicationsScreen(
                        onBack = { backStack.popRoute() },
                        initialGenre = KakuyomuPublicationGenre.of(route.genre),
                        initialLabelId = route.labelId,
                        initialLabelName = route.labelName,
                        onOpenPublication = { slug, title ->
                            backStack.add(Route.KakuyomuPublication(slug = slug, title = title))
                        },
                    )
                }
                entry<Route.KakuyomuFavorites> {
                    KakuyomuFavoritesScreen(
                        onBack = { backStack.popRoute() },
                        onOpenWork = { workId ->
                            backStack.add(Route.KakuyomuWork(workId = workId, rank = 0))
                        },
                    )
                }
                entry<Route.KakuyomuWork>(clazzContentKey = { it.toString() }) { key ->
                    val workId = key.workId
                    val rank = key.rank
                    KakuyomuWorkScreen(
                        workId = workId,
                        initialTitle = "",
                        initialRank = rank,
                        onBack = { backStack.popRoute() },
                        onOpenEpisode = { id, episodeId, _ ->
                            backStack.add(Route.KakuyomuEpisode(workId = id, episodeId = episodeId))
                        },
                        onOpenPublication = { slug, title ->
                            backStack.add(Route.KakuyomuPublication(slug = slug, title = title))
                        },
                        onOpenAuthor = { screenName, authorName ->
                            backStack.add(
                                Route.KakuyomuAuthor(
                                    screenName = screenName,
                                    authorName = authorName,
                                    currentWorkId = workId,
                                ),
                            )
                        },
                        onOpenTag = { tag ->
                            backStack.add(Route.KakuyomuTagWorks(tag = tag))
                        },
                    )
                }
                entry<Route.KakuyomuTagWorks>(clazzContentKey = { it.toString() }) { key ->
                    KakuyomuTagWorksScreen(
                        tag = key.tag,
                        onBack = { backStack.popRoute() },
                        onOpenWork = { id ->
                            backStack.add(Route.KakuyomuWork(workId = id, rank = 0))
                        },
                    )
                }
                entry<Route.KakuyomuAuthor>(clazzContentKey = { it.toString() }) { key ->
                    val screenName = key.screenName
                    KakuyomuAuthorScreen(
                        screenName = screenName,
                        initialName = key.authorName,
                        currentWorkId = key.currentWorkId,
                        onBack = { backStack.popRoute() },
                        onOpenWork = { id, _ ->
                            backStack.add(Route.KakuyomuWork(workId = id, rank = 0))
                        },
                        onOpenPublication = { slug, title ->
                            backStack.add(Route.KakuyomuPublication(slug = slug, title = title))
                        },
                    )
                }
                entry<Route.KakuyomuPublication>(clazzContentKey = { it.toString() }) { key ->
                    val slug = key.slug
                    KakuyomuPublicationScreen(
                        slug = slug,
                        initialTitle = key.title,
                        onBack = { backStack.popRoute() },
                        onOpenWork = { id, _ ->
                            backStack.add(Route.KakuyomuWork(workId = id, rank = 0))
                        },
                        onOpenPublication = { nextSlug, nextTitle ->
                            backStack.add(
                                Route.KakuyomuPublication(slug = nextSlug, title = nextTitle),
                            )
                        },
                        onOpenGenre = { genre ->
                            backStack.add(Route.KakuyomuPublications(genre = genre.value))
                        },
                        onOpenLabel = { labelId, labelName ->
                            backStack.add(
                                Route.KakuyomuPublications(labelId = labelId, labelName = labelName),
                            )
                        },
                    )
                }
                entry<Route.KakuyomuEpisode>(clazzContentKey = { it.toString() }) { key ->
                    val workId = key.workId
                    val episodeId = key.episodeId
                    KakuyomuEpisodeScreen(
                        workId = workId,
                        episodeId = episodeId,
                        initialTitle = "",
                        onBack = { backStack.popRoute() },
                        onOpenEpisode = { id, episode, _ ->
                            // 同一部作品内换话是「替换」当前阅读页，不是继续往返回栈里压：
                            // 否则连翻几话后按返回，退回去的是上一话，看起来像返回失效、没回作品详细页。
                            backStack.replaceTop(Route.KakuyomuEpisode(workId = id, episodeId = episode))
                        },
                        onOpenAuthor = { screenName, authorName ->
                            backStack.add(
                                Route.KakuyomuAuthor(
                                    screenName = screenName,
                                    authorName = authorName,
                                    currentWorkId = workId,
                                ),
                            )
                        },
                    )
                }
                entry<Route.Stats> {
                    StatsScreen(onBack = { backStack.popRoute() })
                }
                entry<Route.Recycle> {
                    RecycleBinScreen(onBack = { backStack.popRoute() })
                }
                entry<Route.Settings> {
                    SettingsScreen(onBack = { backStack.popRoute() })
                }
                entry<Route.Search> {
                    SearchScreen(
                        onBack = { backStack.popRoute() },
                        onOpenChapter = { novelId, chapterId ->
                            backStack.add(Route.Editor(novelId = novelId, chapterId = chapterId))
                        },
                    )
                }
                entry<Route.Workspace> {
                    WorkspaceScreen(onOpenNovel = { novelId -> backStack.add(Route.NovelEntry(novelId)) })
                }
                entry<Route.ReaderHome> {
                    ReaderScreen(onOpenNovel = { novelId -> backStack.add(Route.Reader(novelId)) })
                }
                entry<Route.Reader>(clazzContentKey = { it.toString() }) { key ->
                    val startChapterId = key.chapterId ?: -1L
                    ReadingScreen(
                        novelId = key.novelId ?: 0L,
                        startChapterId = startChapterId.takeIf { it > 0L },
                        onBack = { backStack.popRoute() },
                    )
                }
                entry<Route.NovelEntry>(clazzContentKey = { it.toString() }) { key ->
                    val novelId = key.novelId ?: 0L
                    NovelEntryScreen(
                        novelId = novelId,
                        onEnterChapter = { targetNovelId, targetChapterId ->
                            // 中转页自己换成编辑器：返回键从编辑器直接回书架，不会退回中转页再跳一次
                            backStack.replaceTop(Route.Editor(novelId = targetNovelId, chapterId = targetChapterId))
                        },
                        onBack = { backStack.popRoute() },
                    )
                }
                entry<Route.Writer>(clazzContentKey = { it.toString() }) { key ->
                    val novelId = key.novelId ?: 0L
                    WriterScreen(
                        novelId = novelId,
                        onBack = { backStack.popRoute() },
                        onOpenChapter = { chapterId ->
                            backStack.add(Route.Editor(novelId = novelId, chapterId = chapterId))
                        },
                        onOpenOutline = { backStack.add(Route.Outline(novelId = novelId)) },
                        onOpenGraph = { backStack.add(Route.Graph(novelId = novelId)) },
                    )
                }
                entry<Route.Outline>(clazzContentKey = { it.toString() }) { key ->
                    val novelId = key.novelId ?: 0L
                    OutlineScreen(
                        novelId = novelId,
                        onBack = { backStack.popRoute() },
                        onOpenChapter = { chapterId ->
                            backStack.add(Route.Editor(novelId = novelId, chapterId = chapterId))
                        },
                    )
                }
                entry<Route.Graph>(clazzContentKey = { it.toString() }) { key ->
                    val novelId = key.novelId ?: 0L
                    GraphScreen(
                        novelId = novelId,
                        onBack = { backStack.popRoute() },
                        onOpenChapter = { chapterId ->
                            backStack.add(Route.Editor(novelId = novelId, chapterId = chapterId))
                        },
                    )
                }
                entry<Route.Editor>(clazzContentKey = { it.toString() }) { key ->
                    EditorScreen(
                        novelId = key.novelId ?: 0L,
                        chapterId = key.chapterId ?: 0L,
                        onBack = { backStack.popRoute() },
                        onReadChapter = {
                            val readingNovelId = key.novelId ?: 0L
                            val readingChapterId = key.chapterId ?: 0L
                            backStack.add(Route.Reader(readingNovelId, readingChapterId))
                        },
                        onOpenOutline = {
                            val outlineNovelId = key.novelId ?: 0L
                            backStack.add(Route.Outline(outlineNovelId))
                        },
                        onOpenGraph = {
                            val graphNovelId = key.novelId
                            backStack.add(Route.Graph(graphNovelId))
                        },
                        onOpenChapter = { newChapterId ->
                            // 编辑器里新建章节后直接落到新章节，返回键回到写作台而不是停留在旧章节
                            val editingNovelId = key.novelId
                            val oldChapterId = key.chapterId
                            // 新建章节后替换当前编辑页，返回键回到写作台而不是留在旧章节
                            backStack.replaceTop(Route.Editor(editingNovelId, newChapterId))
                        },
                        // 页面在导航容器里，让位是恒定的状态栏高度；目录抽屉要盖住状态栏那一条，
                        // 由这一页把画布向上多铺一格，别的地方不动
                        statusBarOverflow = true,
                    )
                }
                                }
            }
            NavDisplay(
                backStack = displayBackStack,
                // 内容要避让底栏与状态栏，丢了这块就会出现顶栏被底栏盖住。
                // 顶边让位对所有页面都取同一个固定状态栏高度，不随当前是哪个页面切换：
                // 之前编辑器页写 0dp、其它页写状态栏高度，点书架的瞬间让位就从一整条变成 0，
                // 转场动画里书架还挂在屏上、整页被往上抽掉一条状态栏的高度，进编辑器又铺满，
                // 看着就是顶栏一缩一伸地闪一下。让位恒定以后转场里没有任何页面被重新顶边。
                // 编辑器页自己要盖住状态栏那一条，交给它的画布向上多铺一格去处理（见 EditorScreen）。
                // 高度用算出来的固定值：隐藏状态栏图标后系统 insets 归零，
                // 直接读 innerPadding 会让整页上移、顶栏贴到屏幕最上沿。
                modifier = Modifier
                    // 状态栏那一条统一涂成顶栏同色，并且恒定画在页面之下当稳定底色。
                    // 以前这块是画在页面之上的兄弟节点、还挂在「当前是不是编辑器页」上：
                    // 路由一变（尤其是从编辑器返回书架那一下）它就在转场第一帧出现或消失，
                    // 那一条跟着闪。现在它既不看路由、也不压在页面上：
                    // 各页顶栏自己的固定高度同色盖块照旧盖住阴影溢出，编辑器页里目录抽屉
                    // 打开时由抽屉面板直接铺到屏幕顶，不会被这层挡住。
                    // drawBehind 挂在 padding 之外，铺的是整块节点含顶边留白的那一段。
                    .drawBehind {
                        drawRect(
                            color = statusBarStripColor,
                            size = Size(width = size.width, height = statusBarStripPx),
                        )
                    }
                    .padding(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        top = statusBarHeight,
                        end = innerPadding.calculateEndPadding(layoutDirection),
                        // 底边不让位给底栏：底栏的 60dp 由根页面自己按常量补，
                        // 这里只留导航条那一截，任何页面进来出去都是同一个数
                        bottom = navBarBottom,
                    ),
                // 章节编辑器页要让目录抽屉一直铺到屏幕最顶，它自己会把画布向上多铺一条状态栏的高度。
                // 那种向上溢出属于「画在容器外面」，尺寸变换一旦裁剪就会被切掉，
                // 抽屉顶部那一条会缺口，所以明确关掉裁剪：页面还是页面大小，只是允许往上报的框外面画。
                sizeTransform = SizeTransform(clip = false),
                onBack = { backStack.popRoute() },
                entryProvider = routeEntryProvider,
            )
        }


    }
    }
}

/**
 * 返回栈里的一个目的地对应的页面名。
 *
 * 只用于额度日志的账目归属，写成人能一眼看懂的中文页面名；新增路由时在这里补一行，
 * 漏掉的会落到 else 的「应用内其他页」，不会让日志缺字段。
 */
private fun NavKey.pageLabel(): String = when (this) {
    is Route.Bookshelf -> "书架"
    is Route.Kakuyomu -> "轻小说首页"
    is Route.KakuyomuWork -> "作品详情"
    is Route.KakuyomuEpisode -> "单话正文"
    is Route.KakuyomuFavorites -> "轻小说收藏"
    is Route.KakuyomuPublications -> "书籍列表"
    is Route.KakuyomuContests -> "赛事列表"
    is Route.KakuyomuContestWorks -> "赛事作品榜"
    is Route.KakuyomuContestDetail -> "赛事要项"
    is Route.KakuyomuTagWorks -> "标签作品页"
    is Route.KakuyomuAuthor -> "作者作品页"
    is Route.KakuyomuUserEvents -> "企划列表"
    is Route.KakuyomuUserEventDetail -> "企划详情"
    is Route.KakuyomuPublication -> "书籍详情"
    is Route.Reader, is Route.ReaderHome -> "阅读器正文"
    is Route.Writer, is Route.Workspace, is Route.NovelEntry -> "写作台"
    is Route.Outline -> "大纲"
    is Route.Graph -> "图谱"
    is Route.Editor -> "编辑器"
    is Route.Search -> "搜索"
    is Route.Translation -> "在线翻译"
    is Route.Stats -> "统计"
    is Route.Recycle -> "回收站"
    is Route.CloudSync -> "云同步"
    is Route.Settings -> "设置"
    is Route.About -> "关于"
    is Route.Help -> "帮助"
    else -> TranslatePageTag.UNKNOWN
}

/** 出栈：只剩根页面时不再出栈，避免把返回栈清空。 */
private fun MutableList<NavKey>.popRoute() {
    if (size > 1) removeLastOrNull()
}

/** 根页面切换：保留各自页面状态，避免重复入栈。 */
/** 底栏切换根页面：只留目标根，但先把目标压上去再删旧条目，中途不会出现空栈。 */
private fun MutableList<NavKey>.replaceRoot(destination: TopLevelDestination) {
    val key: NavKey = when (destination) {
        TopLevelDestination.Bookshelf -> Route.Bookshelf
        TopLevelDestination.Kakuyomu -> Route.Kakuyomu
    }
    // 原来先 clear() 再 add()，清空那一瞬间 NavDisplay 读到空栈就崩，顺序必须倒过来
    add(key)
    while (size > 1) removeAt(0)
}

/** 替换栈顶：换话这类同层级切换用它。 */
private fun MutableList<NavKey>.replaceTop(key: NavKey) {
    if (isEmpty()) add(key) else this[lastIndex] = key
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}