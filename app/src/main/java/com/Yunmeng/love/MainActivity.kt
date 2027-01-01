package com.Yunmeng.love

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.core.startup.StartupGate
import com.Yunmeng.love.core.theme.AppearanceSettings
import com.Yunmeng.love.core.theme.ThemeMode
import com.Yunmeng.love.ui.YunmengApp
import com.Yunmeng.love.ui.splash.InkLaunchSplash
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
                    Box(modifier = Modifier.fillMaxSize()) {
                        YunmengApp()
                        // 彩墨启动动画（小蝌蚪找妈妈）压在首屏之上：系统遮罩撤场后才开始播，
                        // 播完或点一下就退出组合，之后冷启动不再重放
                        // rememberSaveable：转屏、改字体等配置变更后不重播，避免看两遍
                        var showLaunchSplash by rememberSaveable { mutableStateOf(true) }
                        if (showLaunchSplash) {
                            InkLaunchSplash(onFinished = { showLaunchSplash = false })
                        }
                    }
                }
            }
        }
    }

}
