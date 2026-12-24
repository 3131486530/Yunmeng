package com.Yunmeng.love

import android.graphics.Color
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
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.core.theme.AppearanceSettings
import com.Yunmeng.love.core.theme.ThemeMode
import com.Yunmeng.love.ui.YunmengApp
import com.Yunmeng.love.ui.theme.YunmengTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // 状态栏区域完全透明，不再叠加系统半透明遮罩：
        // 顶栏会把背景延伸进状态栏，遮罩会让状态栏比顶栏更暗，看起来有一道色差。
        // 图标明暗随后由主题设置在 Compose 内按实际深浅重新同步。
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                Color.TRANSPARENT,
                Color.TRANSPARENT,
            ),
        )
        super.onCreate(savedInstanceState)
        val container = (application as YunmengApplication).container
        setContent {
            val appearance by container.themePreferences.settings
                .collectAsStateWithLifecycle(initialValue = AppearanceSettings.Default)
            val darkTheme = when (appearance.mode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            // 强制浅色或深色时系统状态栏图标要跟着换，
            // 否则深色主题下会留下深色图标、浅色主题下留下浅色图标。
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                    ) { darkTheme },
                )
            }
            YunmengTheme(
                darkTheme = darkTheme,
                dynamicColor = appearance.dynamicColor,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    YunmengApp()
                }
            }
        }
    }
}
