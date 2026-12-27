package com.Yunmeng.love.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.isSpecified

import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.theme.INTERFACE_TEXT_COLOR_FOLLOW_THEME
import com.Yunmeng.love.core.theme.ThemePalette

/** 每个内置主题的种子色；其余色调全部由种子推导，保证深浅两版同源。 */
private data class PaletteSeed(val primary: Color, val secondary: Color)

private fun seedOf(palette: ThemePalette): PaletteSeed = when (palette) {
    ThemePalette.Cloud -> PaletteSeed(Color(0xFF4B5C8F), Color(0xFF6C5D2E))
    ThemePalette.Bamboo -> PaletteSeed(Color(0xFF2F6F5B), Color(0xFF5C6B2F))
    ThemePalette.Ocean -> PaletteSeed(Color(0xFF2C6A96), Color(0xFF2F7E86))
    ThemePalette.Sunset -> PaletteSeed(Color(0xFF8C4A3C), Color(0xFFA9762F))
    ThemePalette.Ink -> PaletteSeed(Color(0xFF3C4048), Color(0xFF565B64))
    ThemePalette.Sakura -> PaletteSeed(Color(0xFFA4526E), Color(0xFF7A5570))
    ThemePalette.Amber -> PaletteSeed(Color(0xFF8A5A1E), Color(0xFFA87A2C))
    ThemePalette.Pine -> PaletteSeed(Color(0xFF1F5F3A), Color(0xFF3F7A52))
    ThemePalette.Glacier -> PaletteSeed(Color(0xFF2F6E8C), Color(0xFF4C8AA3))
    ThemePalette.Plum -> PaletteSeed(Color(0xFF6B3A5C), Color(0xFF8A5575))
    ThemePalette.Coral -> PaletteSeed(Color(0xFFB0563F), Color(0xFFC77A5C))
    ThemePalette.Moss -> PaletteSeed(Color(0xFF5A6B3A), Color(0xFF75854F))
    ThemePalette.Iris -> PaletteSeed(Color(0xFF4B4A8F), Color(0xFF6A6AA8))
    ThemePalette.Jade -> PaletteSeed(Color(0xFF2A6B62), Color(0xFF4A8A80))
    ThemePalette.Cocoa -> PaletteSeed(Color(0xFF6B4A32), Color(0xFF8A6A3F))
    ThemePalette.Mint -> PaletteSeed(Color(0xFF1F6F62), Color(0xFF3E8F7A))
    ThemePalette.Wine -> PaletteSeed(Color(0xFF732E40), Color(0xFF94505E))
    ThemePalette.Copper -> PaletteSeed(Color(0xFF8A4B2A), Color(0xFFA96A44))
    ThemePalette.Slate -> PaletteSeed(Color(0xFF3E4A55), Color(0xFF5C6B78))
    ThemePalette.Lilac -> PaletteSeed(Color(0xFF6A4A8A), Color(0xFF8A6AA6))
    ThemePalette.Sepia -> PaletteSeed(Color(0xFF6E5433), Color(0xFF8C7248))
    ThemePalette.Peach -> PaletteSeed(Color(0xFF9C5343), Color(0xFFB87A62))
    ThemePalette.Indigo -> PaletteSeed(Color(0xFF2E3F7A), Color(0xFF4C5C99))
    ThemePalette.Fern -> PaletteSeed(Color(0xFF3F6B33), Color(0xFF5C8748))
    ThemePalette.Cobalt -> PaletteSeed(Color(0xFF2C5AA0), Color(0xFF4E7BC3))
    ThemePalette.Olive -> PaletteSeed(Color(0xFF5F6B33), Color(0xFF7E8A4C))
    ThemePalette.Cherry -> PaletteSeed(Color(0xFFB5475B), Color(0xFFD2717F))
    ThemePalette.Aurora -> PaletteSeed(Color(0xFF2A7F8B), Color(0xFF4FA8AE))
    ThemePalette.Graphite -> PaletteSeed(Color(0xFF44484D), Color(0xFF6B7177))
    ThemePalette.Honey -> PaletteSeed(Color(0xFFA8782A), Color(0xFFC79C4A))
    ThemePalette.Quartz -> PaletteSeed(Color(0xFF5F5C74), Color(0xFF8A86A0))
    ThemePalette.Sandalwood -> PaletteSeed(Color(0xFF8B5A3C), Color(0xFFA97C56))
}

private val PureLight = Color.White
private val PureDark = Color.Black

private fun lightSchemeOf(seed: PaletteSeed): ColorScheme {
    val primary = seed.primary
    val secondary = seed.secondary
    val tertiary = lerp(primary, secondary, 0.5f)
    return lightColorScheme(
        primary = primary,
        onPrimary = PureLight,
        primaryContainer = lerp(primary, PureLight, 0.82f),
        onPrimaryContainer = lerp(primary, PureDark, 0.55f),
        secondary = secondary,
        onSecondary = PureLight,
        secondaryContainer = lerp(secondary, PureLight, 0.84f),
        onSecondaryContainer = lerp(secondary, PureDark, 0.5f),
        tertiary = tertiary,
        onTertiary = PureLight,
        tertiaryContainer = lerp(tertiary, PureLight, 0.84f),
        onTertiaryContainer = lerp(tertiary, PureDark, 0.5f),
        background = lerp(primary, PureLight, 0.972f),
        onBackground = lerp(primary, PureDark, 0.74f),
        surface = lerp(primary, PureLight, 0.986f),
        onSurface = lerp(primary, PureDark, 0.74f),
        surfaceVariant = lerp(primary, PureLight, 0.88f),
        onSurfaceVariant = lerp(primary, PureDark, 0.46f),
        surfaceContainerLowest = PureLight,
        surfaceContainerLow = lerp(primary, PureLight, 0.965f),
        surfaceContainer = lerp(primary, PureLight, 0.945f),
        surfaceContainerHigh = lerp(primary, PureLight, 0.925f),
        surfaceContainerHighest = lerp(primary, PureLight, 0.9f),
        outline = lerp(primary, PureLight, 0.5f),
        outlineVariant = lerp(primary, PureLight, 0.78f),
    )
}

private fun darkSchemeOf(seed: PaletteSeed): ColorScheme {
    val primary = seed.primary
    val secondary = seed.secondary
    val tertiary = lerp(primary, secondary, 0.5f)
    return darkColorScheme(
        primary = lerp(primary, PureLight, 0.62f),
        onPrimary = lerp(primary, PureDark, 0.66f),
        primaryContainer = lerp(primary, PureDark, 0.28f),
        onPrimaryContainer = lerp(primary, PureLight, 0.82f),
        secondary = lerp(secondary, PureLight, 0.58f),
        onSecondary = lerp(secondary, PureDark, 0.6f),
        secondaryContainer = lerp(secondary, PureDark, 0.24f),
        onSecondaryContainer = lerp(secondary, PureLight, 0.8f),
        tertiary = lerp(tertiary, PureLight, 0.6f),
        onTertiary = lerp(tertiary, PureDark, 0.6f),
        tertiaryContainer = lerp(tertiary, PureDark, 0.24f),
        onTertiaryContainer = lerp(tertiary, PureLight, 0.8f),
        background = lerp(primary, PureDark, 0.86f),
        onBackground = lerp(primary, PureLight, 0.82f),
        surface = lerp(primary, PureDark, 0.83f),
        onSurface = lerp(primary, PureLight, 0.82f),
        surfaceVariant = lerp(primary, PureDark, 0.5f),
        onSurfaceVariant = lerp(primary, PureLight, 0.7f),
        surfaceContainerLowest = lerp(primary, PureDark, 0.9f),
        surfaceContainerLow = lerp(primary, PureDark, 0.87f),
        surfaceContainer = lerp(primary, PureDark, 0.84f),
        surfaceContainerHigh = lerp(primary, PureDark, 0.8f),
        surfaceContainerHighest = lerp(primary, PureDark, 0.76f),
        outline = lerp(primary, PureLight, 0.4f),
        outlineVariant = lerp(primary, PureDark, 0.34f),
    )
}

/**
 * 全局字体只落在主题排版上：界面文字、菜单、弹窗等所有走 [MaterialTheme.typography] 的文本都跟它走。
 * 写作台正文与章节标题、阅读页正文各自在排版偏好里显式指定字体族，不读这里的值，
 * 因此全局字体不会影响这三处正文与标题。
 */
private fun Typography.withFontFamily(family: FontFamily): Typography = copy(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)

/**
 * 界面文字字号比例：只等比缩放主题排版里的字号与行高。
 *
 * 写作台正文、章节标题与阅读正文都在各自样式里写死字号，不走这里，
 * 所以调界面字号不会把正文一起放大。
 */
private fun Typography.withFontScale(scale: Float): Typography {
    if (scale == 1f) return this
    fun TextStyle.scaled(): TextStyle = copy(
        fontSize = if (fontSize.isSpecified) fontSize * scale else fontSize,
        lineHeight = if (lineHeight.isSpecified) lineHeight * scale else lineHeight,
    )
    return copy(
        displayLarge = displayLarge.scaled(),
        displayMedium = displayMedium.scaled(),
        displaySmall = displaySmall.scaled(),
        headlineLarge = headlineLarge.scaled(),
        headlineMedium = headlineMedium.scaled(),
        headlineSmall = headlineSmall.scaled(),
        titleLarge = titleLarge.scaled(),
        titleMedium = titleMedium.scaled(),
        titleSmall = titleSmall.scaled(),
        bodyLarge = bodyLarge.scaled(),
        bodyMedium = bodyMedium.scaled(),
        bodySmall = bodySmall.scaled(),
        labelLarge = labelLarge.scaled(),
        labelMedium = labelMedium.scaled(),
        labelSmall = labelSmall.scaled(),
    )
}

/**
 * 界面文字颜色：把颜色写进主题排版每一档样式。
 *
 * 只是样式里的默认色，写作台正文与阅读正文都在样式里再指定自己的颜色，
 * 因此界面字体颜色不会流进正文。
 */
private fun Typography.withTextColor(color: Color): Typography = copy(
    displayLarge = displayLarge.copy(color = color),
    displayMedium = displayMedium.copy(color = color),
    displaySmall = displaySmall.copy(color = color),
    headlineLarge = headlineLarge.copy(color = color),
    headlineMedium = headlineMedium.copy(color = color),
    headlineSmall = headlineSmall.copy(color = color),
    titleLarge = titleLarge.copy(color = color),
    titleMedium = titleMedium.copy(color = color),
    titleSmall = titleSmall.copy(color = color),
    bodyLarge = bodyLarge.copy(color = color),
    bodyMedium = bodyMedium.copy(color = color),
    bodySmall = bodySmall.copy(color = color),
    labelLarge = labelLarge.copy(color = color),
    labelMedium = labelMedium.copy(color = color),
    labelSmall = labelSmall.copy(color = color),
)

/**
 * 未染界面文字色的原始配色。
 *
 * 写作台正文、章节标题与阅读正文取这里的 onSurface / onBackground，
 * 所以给界面文字选了自定义颜色后，正文不会被连带染色。
 */
val LocalBaseColorScheme = staticCompositionLocalOf<ColorScheme?> { null }

/**
 * 应用主题：深浅模式 + 内置主题配色 + 界面字体（字体族、字号比例、文字颜色），不做系统动态取色。
 */
@Composable
fun YunmengTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    palette: ThemePalette = ThemePalette.Fern,
    fontId: String = EditorFontCatalog.SYSTEM_FONT_ID,
    interfaceFontScale: Float = 1.15f,
    interfaceTextColorArgb: Int = INTERFACE_TEXT_COLOR_FOLLOW_THEME,
    content: @Composable () -> Unit,
) {
    val baseScheme = remember(palette, darkTheme) {
        val seed = seedOf(palette)
        if (darkTheme) darkSchemeOf(seed) else lightSchemeOf(seed)
    }
    val interfaceColor = remember(interfaceTextColorArgb) {
        if (interfaceTextColorArgb == INTERFACE_TEXT_COLOR_FOLLOW_THEME) {
            null
        } else {
            Color(interfaceTextColorArgb)
        }
    }
    // 界面文字色同时落到前景色档位，图标与未显式指定颜色的文字才会一起跟着变。
    val colorScheme = remember(baseScheme, interfaceColor) {
        if (interfaceColor == null) {
            baseScheme
        } else {
            baseScheme.copy(
                onBackground = interfaceColor,
                onSurface = interfaceColor,
                onSurfaceVariant = interfaceColor.copy(alpha = 0.75f),
            )
        }
    }
    val context = LocalContext.current
    val typography = remember(context, fontId, interfaceFontScale, interfaceColor) {
        val family = EditorFontCatalog.familyOf(context, fontId) ?: FontFamily.Default
        val scaled = YunmengTypography.withFontFamily(family).withFontScale(interfaceFontScale)
        if (interfaceColor == null) scaled else scaled.withTextColor(interfaceColor)
    }
    CompositionLocalProvider(LocalBaseColorScheme provides baseScheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            // Material3 Expressive 动效方案：弹簧曲线更贴合手势，返回值为单例，无每次重组的分配开销
            motionScheme = MotionScheme.expressive(),
            typography = typography,
            content = content,
        )
    }
}
