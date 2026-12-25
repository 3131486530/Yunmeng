package com.Yunmeng.love.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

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

/** 应用主题：深浅模式 + 内置主题配色，不做系统动态取色。 */
@Composable
fun YunmengTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    palette: ThemePalette = ThemePalette.Cloud,
    content: @Composable () -> Unit,
) {
    val colorScheme = remember(palette, darkTheme) {
        val seed = seedOf(palette)
        if (darkTheme) darkSchemeOf(seed) else lightSchemeOf(seed)
    }
    MaterialTheme(colorScheme = colorScheme, typography = YunmengTypography, content = content)
}
