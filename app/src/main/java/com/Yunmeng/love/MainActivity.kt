package com.Yunmeng.love

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.core.startup.StartupGate
import com.Yunmeng.love.core.theme.AppearanceSettings
import com.Yunmeng.love.core.theme.ThemeMode
import com.Yunmeng.love.ui.YunmengApp
import com.Yunmeng.love.ui.navigation.Routes
import com.Yunmeng.love.ui.theme.YunmengTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // 启动遮罩必须在 super.onCreate 之前装，否则系统会先画出空白窗口
        val splashScreen = installSplashScreen()
        // 首屏数据没到位就一直盖着，避免留白被当成卡死；1.5s 兜底防止异常路径把遮罩永久留住
        splashScreen.setKeepOnScreenCondition { !StartupGate.contentReady }
        // 状态栏区域完全透明，不再叠加系统半透明遮罩：
        // 顶栏会把背景延伸进状态栏，遮罩会让状态栏比顶栏更暗，看起来有一道色差。
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        super.onCreate(savedInstanceState)
        val container = (application as YunmengApplication).container
        // 压测直达：只有开了 BENCHMARK_ENTRY 的包才认这个 extra，正式包恒为 null
        val benchRoute = benchmarkRequestedRoute()
        val startRoute = benchmarkStartRoute(benchRoute)
        val deepLinkRoute = benchmarkDeepLinkRoute(benchRoute)
        setContent {
            LaunchedEffect(Unit) {
                // 正常路径由书架首批数据到位来撤遮罩；这里只做兜底，超时就放行
                withTimeoutOrNull(1_500L) { withFrameNanos { } }
                StartupGate.markContentReady()
            }
            val appearance by container.themePreferences.settings
                .collectAsStateWithLifecycle(initialValue = AppearanceSettings.Default)
            val darkTheme = when (appearance.mode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            // 强制浅色或深色时系统栏图标明暗要跟着应用主题走，不能只认系统设置
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    ) { darkTheme },
                )
            }
            YunmengTheme(
                darkTheme = darkTheme,
                palette = appearance.palette,
                fontId = appearance.fontId,
                interfaceFontScale = appearance.interfaceFontScale,
                interfaceTextColorArgb = appearance.interfaceTextColorArgb,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    YunmengApp(startRoute = startRoute, deepLinkRoute = deepLinkRoute)
                }
            }
        }
    }

    /**
     * 读出压测直达的原始请求值。
     *
     * 模拟器没有 GPU，靠点书架卡片进作品页、再进编辑器的链路整段不可用（界面文本恒为空），
     * 所以让压测包认一个 extra。正式包 BENCHMARK_ENTRY 为 false，这里永远是 null，仍从书架起。
     */
    private fun benchmarkRequestedRoute(): String? {
        if (!BuildConfig.BENCHMARK_ENTRY) return null
        return intent?.getStringExtra(EXTRA_BENCH_ROUTE)?.trim()
    }

    /** 起始目的地：只能是根路由。 */
    private fun benchmarkStartRoute(requested: String?): String? = when (requested) {
        Routes.WORKSPACE -> Routes.WORKSPACE
        Routes.READER -> Routes.READER
        // 正文页要作品与章节 ID，先落在阅读器主页，再由 deepLinkRoute 推入
        BENCH_ROUTE_READER_DEEP -> Routes.READER
        else -> null
    }

    /** 起始页之后再推入的路由：目前只有阅读正文页需要。 */
    private fun benchmarkDeepLinkRoute(requested: String?): String? =
        if (requested == BENCH_ROUTE_READER_DEEP) benchmarkReaderDeepRoute() else null

    /**
     * 阅读正文页不是根路由，必须带 novelId 与 chapterId，没法像写作台那样写死。
     *
     * 采集前播种已经建好一本书和一章，这里直接从库里取最新一本书的第一章拼出实际路由。
     * 取不到（空库、超时、数据库异常）返回 null：调用方已经落在阅读器主页，
     * 不会推入正文页，但整个采集流程不受影响。
     */
    private fun benchmarkReaderDeepRoute(): String? {
        val appContainer = (application as YunmengApplication).container
        return runCatching {
            runBlocking {
                withTimeoutOrNull(BENCH_ROUTE_LOOKUP_TIMEOUT_MS) {
                    val novel = appContainer.novelDao.observeAll().first().firstOrNull()
                        ?: return@withTimeoutOrNull null
                    val chapter = appContainer.chapterDao.firstChapterOf(novel.id)
                        ?: return@withTimeoutOrNull null
                    Routes.reader(novel.id, chapter.id)
                }
            }
        }.getOrNull()
    }

    companion object {
        /** 压测直达路由的 intent extra key，只对压测包生效 */
        const val EXTRA_BENCH_ROUTE = "bench_route"

        /**
         * 压测直达：落到阅读正文页。
         *
         * 与 workspace / reader 不同，这个值需要带作品与章节 ID，由 [benchmarkReaderDeepRoute]
         * 现查数据库拼出来。与 BaselineProfileGenerator 里的 ROUTE_READER_DEEP 必须保持一致。
         */
        const val BENCH_ROUTE_READER_DEEP = "reader_deep"

        /** 拼阅读正文路由时查库的上限，超时直接退回阅读器主页，避免拖住首帧 */
        private const val BENCH_ROUTE_LOOKUP_TIMEOUT_MS = 3_000L
    }
}
