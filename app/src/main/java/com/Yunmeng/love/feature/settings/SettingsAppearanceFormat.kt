/**
 * 设置页外观相关的展示辅助：主题模式与配色名称、界面字体名、字号比例文案与吸附、界面文字颜色名称/预览/色块。
 * 纯取值与文案转换，不持有页面状态，供 SettingsScreen 调用。
 */

package com.Yunmeng.love.feature.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import com.Yunmeng.love.R
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.theme.INTERFACE_FONT_SCALE_MAX
import com.Yunmeng.love.core.theme.INTERFACE_FONT_SCALE_MIN
import com.Yunmeng.love.core.theme.INTERFACE_FONT_SCALE_STEP
import com.Yunmeng.love.core.theme.INTERFACE_TEXT_COLOR_FOLLOW_THEME
import com.Yunmeng.love.core.theme.InterfaceTextColor
import com.Yunmeng.love.core.theme.ThemeMode
import com.Yunmeng.love.core.theme.ThemePalette
import com.Yunmeng.love.feature.editor.EditorColorSwatch
import com.Yunmeng.love.ui.theme.LocalBaseColorScheme
import kotlin.math.roundToInt

@androidx.annotation.StringRes
internal fun modeLabelRes(mode: ThemeMode): Int = when (mode) {
    ThemeMode.System -> R.string.settings_theme_system
    ThemeMode.Light -> R.string.settings_theme_light
    ThemeMode.Dark -> R.string.settings_theme_dark
}

@androidx.annotation.StringRes
internal fun paletteLabelRes(palette: ThemePalette): Int = when (palette) {
    ThemePalette.Cloud -> R.string.settings_theme_palette_cloud
    ThemePalette.Bamboo -> R.string.settings_theme_palette_bamboo
    ThemePalette.Ocean -> R.string.settings_theme_palette_ocean
    ThemePalette.Sunset -> R.string.settings_theme_palette_sunset
    ThemePalette.Ink -> R.string.settings_theme_palette_ink
    ThemePalette.Sakura -> R.string.settings_theme_palette_sakura
    ThemePalette.Amber -> R.string.settings_theme_palette_amber
    ThemePalette.Pine -> R.string.settings_theme_palette_pine
    ThemePalette.Glacier -> R.string.settings_theme_palette_glacier
    ThemePalette.Plum -> R.string.settings_theme_palette_plum
    ThemePalette.Coral -> R.string.settings_theme_palette_coral
    ThemePalette.Moss -> R.string.settings_theme_palette_moss
    ThemePalette.Iris -> R.string.settings_theme_palette_iris
    ThemePalette.Jade -> R.string.settings_theme_palette_jade
    ThemePalette.Cocoa -> R.string.settings_theme_palette_cocoa
    ThemePalette.Mint -> R.string.settings_theme_palette_mint
    ThemePalette.Wine -> R.string.settings_theme_palette_wine
    ThemePalette.Copper -> R.string.settings_theme_palette_copper
    ThemePalette.Slate -> R.string.settings_theme_palette_slate
    ThemePalette.Lilac -> R.string.settings_theme_palette_lilac
    ThemePalette.Sepia -> R.string.settings_theme_palette_sepia
    ThemePalette.Peach -> R.string.settings_theme_palette_peach
    ThemePalette.Indigo -> R.string.settings_theme_palette_indigo
    ThemePalette.Fern -> R.string.settings_theme_palette_fern
    ThemePalette.Cobalt -> R.string.settings_theme_palette_cobalt
    ThemePalette.Olive -> R.string.settings_theme_palette_olive
    ThemePalette.Cherry -> R.string.settings_theme_palette_cherry
    ThemePalette.Aurora -> R.string.settings_theme_palette_aurora
    ThemePalette.Graphite -> R.string.settings_theme_palette_graphite
    ThemePalette.Honey -> R.string.settings_theme_palette_honey
    ThemePalette.Quartz -> R.string.settings_theme_palette_quartz
    ThemePalette.Sandalwood -> R.string.settings_theme_palette_sandalwood
}

/** 界面字体的展示名：系统字体走字符串资源，导入字体显示文件名。 */
internal fun globalFontName(context: android.content.Context, fontId: String): String =
    EditorFontCatalog.fileForId(context, fontId)?.nameWithoutExtension
        ?: context.getString(R.string.editor_style_font_system)

/** 界面字号比例的展示文案，按百分比显示。 */
internal fun interfaceFontScaleLabel(scale: Float): String = "${(scale * 100f).roundToInt()}%"

/** 把界面字号比例吸附到步进网格并夹在上下限内，避免浮点累加越界。 */
internal fun quantizeFontScale(scale: Float): Float {
    val steps = (scale / INTERFACE_FONT_SCALE_STEP).roundToInt()
    return (steps * INTERFACE_FONT_SCALE_STEP)
        .coerceIn(INTERFACE_FONT_SCALE_MIN, INTERFACE_FONT_SCALE_MAX)
}

/** 未染界面文字色的正文前景色，作为「跟随主题」的预览色。 */
@Composable
internal fun followingInterfaceColorArgb(): Int =
    (LocalBaseColorScheme.current ?: MaterialTheme.colorScheme).onSurface.toArgb()

/** 界面文字颜色的展示名：跟随主题、预设色或自定义。 */
@Composable
internal fun interfaceColorName(argb: Int): String = when {
    argb == INTERFACE_TEXT_COLOR_FOLLOW_THEME ->
        stringResource(R.string.editor_style_text_color_theme)
    else -> InterfaceTextColor.fromArgb(argb)?.let { stringResource(interfaceColorLabelRes(it)) }
        ?: stringResource(R.string.editor_color_custom)
}

/** 界面文字颜色预览色，跟随主题时用未染色的正文前景色。 */
@Composable
internal fun interfaceColorPreview(argb: Int): Color =
    if (argb == INTERFACE_TEXT_COLOR_FOLLOW_THEME) {
        Color(followingInterfaceColorArgb())
    } else {
        Color(argb)
    }

/** 取色面板预设色块；「跟随主题」用未染色前景色预览，回写时仍写回跟随档位。 */
@Composable
internal fun interfaceColorSwatches(currentArgb: Int, followArgb: Int): List<EditorColorSwatch> =
    InterfaceTextColor.entries.map { entry ->
        val previewArgb = if (entry == InterfaceTextColor.FollowTheme) followArgb else entry.argb
        EditorColorSwatch(
            label = stringResource(interfaceColorLabelRes(entry)),
            argb = previewArgb,
            selected = entry.argb == currentArgb,
        )
    }

@androidx.annotation.StringRes
internal fun interfaceColorLabelRes(color: InterfaceTextColor): Int = when (color) {
    InterfaceTextColor.FollowTheme -> R.string.editor_style_text_color_theme
    InterfaceTextColor.Ink -> R.string.editor_style_text_color_ink
    InterfaceTextColor.Sepia -> R.string.editor_style_text_color_sepia
    InterfaceTextColor.Green -> R.string.editor_style_text_color_green
    InterfaceTextColor.Navy -> R.string.editor_style_text_color_navy
}
