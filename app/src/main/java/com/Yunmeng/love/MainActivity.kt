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
        val startRoute = benchmarkStartRoute()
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
                    YunmengApp(startRoute = startRoute)
                }
            }
        }
    }

    /**
     * 压测包专用的直达入口。
     *
     * 模拟器没有 GPU，靠点书架卡片进作品页、再进编辑器的链路整段不可用（界面文本恒为空）。
     * 这里让压测包认一个 extra，用 `am start` 直接把写作台/阅读器当成起始目的地，
     * 不再依赖书架是否有数据。正式包 BENCHMARK_ENTRY 为 false，永远走书架。
     */
    private fun benchmarkStartRoute(): String? {
        if (!BuildConfig.BENCHMARK_ENTRY) return null
        val requested = intent?.getStringExtra(EXTRA_BENCH_ROUTE)?.trim() ?: return null
        return when (requested) {
            Routes.WORKSPACE -> Routes.WORKSPACE
            Routes.READER -> Routes.READER
            else -> null
        }
    }

    companion object {
        /** 压测直达路由的 intent extra key，只对压测包生效 */
        const val EXTRA_BENCH_ROUTE = "bench_route"
    }
}
