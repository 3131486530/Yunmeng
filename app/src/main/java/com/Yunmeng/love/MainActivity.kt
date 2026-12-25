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
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.core.text.TextLayoutPrewarm
import com.Yunmeng.love.core.theme.AppearanceSettings
import com.Yunmeng.love.core.theme.ThemeMode
import com.Yunmeng.love.ui.YunmengApp
import com.Yunmeng.love.ui.theme.YunmengTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 启动后等首屏绘制稳定再预热，避免和启动本身抢 CPU。 */
private const val TEXT_PREWARM_DELAY_MS = 400L

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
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
                // 启动稳定后抽空把正文排版链路预热一次：字体首次加载、带可变字号的行内拆分、
                // 行布局类加载这些一次性成本放在这里付，进长章节那一帧就不会再卡住整页。
                // 放在后台线程跑，不占主线程绘制时间；失败也只是少一次预热，不影响功能。
                LaunchedEffect(Unit) {
                    delay(TEXT_PREWARM_DELAY_MS)
                    withContext(Dispatchers.Default) {
                        runCatching { TextLayoutPrewarm.warmUp() }
                    }
                }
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
