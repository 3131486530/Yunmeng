package com.Yunmeng.love.feature.editor

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.Yunmeng.love.core.editor.EditorStyle

/**
 * 正文行框口径。
 *
 * 写作台与阅读页必须共用这一份：行高倍数、字体自带的上下留白、行高居中方式任一处不同，
 * 同样的字号与行高倍数在两边就会排出不同的行距，行间线条也会跟着错位。
 */
internal val EDITOR_BODY_LINE_HEIGHT_STYLE = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

/** 行高为 0 表示交给字体自身行高，不作为倍率参与计算。 */
internal fun editorBodyLineHeight(style: EditorStyle): TextUnit =
    if (style.lineHeightMultiplier > 0f) {
        (style.fontSizeSp * style.lineHeightMultiplier).sp
    } else {
        TextUnit.Unspecified
    }

/**
 * 写作台与阅读页共用的正文 TextStyle。
 *
 * 以前阅读页自己 new 一份 TextStyle，少了 includeFontPadding=false 与 LineHeightStyle，
 * 行框比写作台高、首行基线下移，同一行高倍数两边看着不一样，行间线条也跟着偏移。
 */
@Composable
internal fun rememberEditorBodyTextStyle(
    style: EditorStyle,
    fontFamily: FontFamily?,
    color: Color,
): TextStyle {
    val base = MaterialTheme.typography.bodyLarge
    return remember(
        base,
        style.fontSizeSp,
        style.lineHeightMultiplier,
        style.letterSpacingEm,
        style.textAlign,
        fontFamily,
        color,
    ) {
        base.copy(
            color = color,
            fontFamily = fontFamily,
            fontSize = style.fontSizeSp.sp,
            lineHeight = editorBodyLineHeight(style),
            letterSpacing = style.letterSpacingEm.em,
            textAlign = style.textAlign.toTextAlign(),
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = EDITOR_BODY_LINE_HEIGHT_STYLE,
        )
    }
}
