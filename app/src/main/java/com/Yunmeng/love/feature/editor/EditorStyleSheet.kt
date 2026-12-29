package com.Yunmeng.love.feature.editor

/**
 * 排版设置底部面板及其取色映射：正文、段落、章节标题、对话、行间线条。
 */

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.Yunmeng.love.R
import com.Yunmeng.love.core.editor.EditorDialogueColor
import com.Yunmeng.love.core.editor.EditorDisplayTransformation
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.editor.EditorFontOption
import com.Yunmeng.love.core.editor.EditorLineRuleColor
import com.Yunmeng.love.core.editor.EditorLineRuleStyle
import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.editor.EditorQuickAction
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.core.editor.EditorTextAlign
import com.Yunmeng.love.core.editor.EditorTextColor
import com.Yunmeng.love.core.editor.FindMatches
import com.Yunmeng.love.core.editor.ParagraphFormatPreferences
import com.Yunmeng.love.core.editor.ParagraphFormatSettings
import com.Yunmeng.love.ui.ExpressiveMenuSheet

import java.io.File

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 排版设置底部面板，按正文／段落／章节标题／对话／行间线条分组。 */
@Composable
fun EditorStyleSheet(
    style: EditorStyle,
    paragraphSettings: ParagraphFormatSettings,
    importedFonts: List<File>,
    preferences: EditorPreferences,
    paragraphPreferences: ParagraphFormatPreferences,
    scope: CoroutineScope,
    onImportFonts: () -> Unit,
    onDeleteFont: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    var customMarks by rememberSaveable { mutableStateOf("") }
    // 取色面板与排版列表共用一个底部面板：选中目标时整块内容换成取色界面，
    // 「返回排版设置」再切回来，避免弹窗套弹窗。
    var colorTarget by rememberSaveable { mutableStateOf(EDITOR_COLOR_TARGET_NONE) }
    val res = LocalContext.current.resources
    val themePrimary = MaterialTheme.colorScheme.primary
    // 排版随其它底部面板统一形态：贴在底部，最大高度取屏幕 68%，小屏内滚不溢出。
    val styleSheetMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.68f).dp
    if (colorTarget == EDITOR_COLOR_TARGET_NONE) {
        ExpressiveMenuSheet(
            expanded = true,
            onDismissRequest = onDismiss,
            title = stringResource(R.string.editor_style_title),
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = styleSheetMaxHeight)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
        ) {
            PanelSectionTitle(stringResource(R.string.editor_style_sec_body))
            Text(
                text = stringResource(R.string.editor_style_row_body_font),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 8.dp, top = 8.dp),
            )
            EditorFontSelector(
                fontId = style.fontId,
                importedFonts = importedFonts,
                onSelect = { scope.launch { preferences.setFontId(it) } },
                onImportFont = onImportFonts,
                onDeleteFont = onDeleteFont,
            )
            StyleStepperRow(
                label = stringResource(R.string.editor_style_row_font_size),
                value = "${style.fontSizeSp}",
                onDecrease = { scope.launch { preferences.stepFontSize(-1) } },
                onIncrease = { scope.launch { preferences.stepFontSize(1) } },
            )
            StyleStepperRow(
                label = stringResource(R.string.editor_style_row_line_height),
                value = if (style.lineHeightMultiplier <= 0f) {
                    stringResource(R.string.editor_style_close)
                } else {
                    "${(style.lineHeightMultiplier * 100).toInt()}%"
                },
                onDecrease = { scope.launch { preferences.stepLineHeight(-0.05f) } },
                onIncrease = { scope.launch { preferences.stepLineHeight(0.05f) } },
            )
            StyleStepperRow(
                label = stringResource(R.string.editor_style_row_letter_spacing),
                value = "${(style.letterSpacingEm * 100).toInt()}%",
                onDecrease = { scope.launch { preferences.stepLetterSpacing(-0.01f) } },
                onIncrease = { scope.launch { preferences.stepLetterSpacing(0.01f) } },
            )
            StyleStepperRow(
                label = stringResource(R.string.editor_style_row_align),
                value = stringResource(style.textAlign.labelRes()),
                onDecrease = { scope.launch { preferences.stepTextAlign() } },
                onIncrease = { scope.launch { preferences.stepTextAlign() } },
            )
            StyleStepperRow(
                label = stringResource(R.string.editor_style_row_horizontal_padding),
                value = "${style.horizontalPaddingDp}",
                onDecrease = { scope.launch { preferences.stepHorizontalPadding(-4) } },
                onIncrease = { scope.launch { preferences.stepHorizontalPadding(4) } },
            )
            StyleStepperRow(
                label = stringResource(R.string.editor_style_row_bottom_padding),
                value = "${style.bottomPaddingDp}",
                onDecrease = { scope.launch { preferences.stepBottomPadding(-20) } },
                onIncrease = { scope.launch { preferences.stepBottomPadding(20) } },
            )
            StyleColorRow(
                label = stringResource(R.string.editor_color_title_text),
                value = stringResource(style.textColor.labelRes()),
                color = style.textColor.toColor(themePrimary, style.textColorCustomArgb),
                onClick = { colorTarget = EDITOR_COLOR_TARGET_TEXT },
            )
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_sentence_lead),
                checked = style.sentenceLeadEnabled,
                onCheckedChange = { scope.launch { preferences.setSentenceLead(it) } },
            )
            if (style.sentenceLeadEnabled) {
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_row_sentence_lead_scale),
                    value = if (style.sentenceLeadScale <= 0f) {
                        stringResource(R.string.editor_style_close)
                    } else {
                        "${(style.sentenceLeadScale * 100).toInt()}%"
                    },
                    onDecrease = { scope.launch { preferences.stepSentenceLeadScale(-0.05f) } },
                    onIncrease = { scope.launch { preferences.stepSentenceLeadScale(0.05f) } },
                )
            }

            PanelSectionTitle(stringResource(R.string.editor_style_sec_paragraph))
            // 自动空一行：开启后回车即出空行，段落之间由显示层多渲染一个空行，
            // 正文不写空行字符，所以删不掉也不需要连按两次回车。
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_auto_blank_line),
                checked = style.autoBlankLineEnabled,
                onCheckedChange = { scope.launch { preferences.setAutoBlankLine(it) } },
            )
            Text(
                text = stringResource(R.string.editor_style_row_break_marks),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 8.dp, top = 8.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ParagraphFormatSettings.BUILTIN_OPTIONS.forEach { mark ->
                    FilterChip(
                        selected = paragraphSettings.breakMarks.contains(mark),
                        onClick = { scope.launch { paragraphPreferences.toggleBreakMark(mark) } },
                        label = { Text(mark.toString()) },
                    )
                }
                paragraphSettings.breakMarks
                    .filterNot { ParagraphFormatSettings.BUILTIN_OPTIONS.contains(it) }
                    .forEach { mark ->
                        FilterChip(
                            selected = true,
                            onClick = { scope.launch { paragraphPreferences.toggleBreakMark(mark) } },
                            label = { Text(mark.toString()) },
                        )
                    }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = customMarks,
                    onValueChange = { customMarks = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.editor_style_row_custom_marks)) },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        if (customMarks.isNotBlank()) {
                            scope.launch { paragraphPreferences.addCustomMarks(customMarks) }
                            customMarks = ""
                        }
                    },
                ) {
                    Text(stringResource(R.string.editor_style_add))
                }
            }

            PanelSectionTitle(stringResource(R.string.editor_style_sec_chapter_title))
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_chapter_title_switch),
                checked = style.chapterHeaderVisible,
                onCheckedChange = { scope.launch { preferences.setChapterHeader(it) } },
            )
            if (style.chapterHeaderVisible) {
                Text(
                    text = stringResource(R.string.editor_style_row_chapter_title_font),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp, top = 8.dp),
                )
                EditorFontSelector(
                    fontId = style.chapterHeaderFontId,
                    importedFonts = importedFonts,
                    onSelect = { scope.launch { preferences.setChapterHeaderFontId(it) } },
                    onImportFont = onImportFonts,
                    onDeleteFont = onDeleteFont,
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_row_chapter_title_size),
                    value = "${style.chapterHeaderFontSizeSp}",
                    onDecrease = { scope.launch { preferences.stepChapterHeaderFontSize(-1) } },
                    onIncrease = { scope.launch { preferences.stepChapterHeaderFontSize(1) } },
                )
                StyleColorRow(
                    label = stringResource(R.string.editor_style_row_chapter_title_color),
                    value = stringResource(style.chapterHeaderColor.labelRes()),
                    color = style.chapterHeaderColor.toColor(themePrimary, style.chapterHeaderCustomColorArgb),
                    onClick = { colorTarget = EDITOR_COLOR_TARGET_CHAPTER },
                )
            }

            PanelSectionTitle(stringResource(R.string.editor_style_sec_dialogue))
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_dialogue_switch),
                checked = style.dialogueHighlightEnabled,
                onCheckedChange = { scope.launch { preferences.setDialogueHighlight(it) } },
            )
            StyleColorRow(
                label = stringResource(R.string.editor_style_row_dialogue_color),
                value = stringResource(style.dialogueHighlightColor.labelRes()),
                color = style.dialogueHighlightColor.toColor(themePrimary, style.dialogueCustomColorArgb),
                onClick = { colorTarget = EDITOR_COLOR_TARGET_DIALOGUE },
            )

            PanelSectionTitle(stringResource(R.string.editor_style_sec_line_rule))
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_line_rule_switch),
                checked = style.lineRuleEnabled,
                onCheckedChange = { scope.launch { preferences.setLineRule(it) } },
            )
            if (style.lineRuleEnabled) {
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_row_line_rule_style),
                    value = stringResource(style.lineRuleStyle.labelRes()),
                    onDecrease = {
                        scope.launch { preferences.setLineRuleStyle(style.lineRuleStyle.cycle(-1)) }
                    },
                    onIncrease = {
                        scope.launch { preferences.setLineRuleStyle(style.lineRuleStyle.cycle(1)) }
                    },
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_row_line_rule_alpha),
                    value = if (style.lineRuleAlpha <= 0f) {
                        stringResource(R.string.editor_style_close)
                    } else {
                        "${(style.lineRuleAlpha * 100).toInt()}%"
                    },
                    onDecrease = { scope.launch { preferences.stepLineRulePercent(-10) } },
                    onIncrease = { scope.launch { preferences.stepLineRulePercent(10) } },
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_row_line_rule_color),
                    value = stringResource(style.lineRuleColor.labelRes()),
                    onDecrease = { scope.launch { preferences.stepLineRuleColor() } },
                    onIncrease = { scope.launch { preferences.stepLineRuleColor() } },
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { scope.launch { preferences.reset() } }) {
                    Text(stringResource(R.string.editor_style_reset))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.editor_style_close))
                }
            }
            }
        }
    } else {
        ExpressiveMenuSheet(
            expanded = true,
            onDismissRequest = onDismiss,
            title = when (colorTarget) {
                EDITOR_COLOR_TARGET_CHAPTER -> stringResource(R.string.editor_color_title_chapter)
                EDITOR_COLOR_TARGET_DIALOGUE -> stringResource(R.string.editor_color_title_dialogue)
                else -> stringResource(R.string.editor_color_title_text)
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = styleSheetMaxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
            ) {
                // 换目标时重建面板内部状态，取色器从新的当前色重新起步。
                val target = colorTarget
                val textArgb = style.textColor.toColor(themePrimary, style.textColorCustomArgb).toArgb()
                val chapterArgb =
                    style.chapterHeaderColor.toColor(themePrimary, style.chapterHeaderCustomColorArgb).toArgb()
                val dialogueArgb =
                    style.dialogueHighlightColor.toColor(themePrimary, style.dialogueCustomColorArgb).toArgb()
                key(target) {
                    // 三个目标共用同一套取色面板，只换预设色表与回写方法。
                    val swatches = when (target) {
                        EDITOR_COLOR_TARGET_TEXT -> textColorSwatches(
                            selected = style.textColor,
                            themeColor = themePrimary,
                            customArgb = style.textColorCustomArgb,
                            res = res,
                        )
                        EDITOR_COLOR_TARGET_CHAPTER -> textColorSwatches(
                            selected = style.chapterHeaderColor,
                            themeColor = themePrimary,
                            customArgb = style.chapterHeaderCustomColorArgb,
                            res = res,
                        )
                        else -> dialogueColorSwatches(
                            selected = style.dialogueHighlightColor,
                            themeColor = themePrimary,
                            customArgb = style.dialogueCustomColorArgb,
                            res = res,
                        )
                    }
                    val currentArgb = when (target) {
                        EDITOR_COLOR_TARGET_TEXT -> textArgb
                        EDITOR_COLOR_TARGET_CHAPTER -> chapterArgb
                        else -> dialogueArgb
                    }
                    EditorColorPanel(
                        swatches = swatches,
                        argb = currentArgb,
                        onPickSwatch = { swatch ->
                            when (target) {
                                EDITOR_COLOR_TARGET_TEXT -> {
                                    val picked = textColorOf(swatch.argb, themePrimary, style.textColorCustomArgb)
                                    if (picked != null) {
                                        scope.launch { preferences.setTextColor(picked) }
                                    }
                                }
                                EDITOR_COLOR_TARGET_CHAPTER -> {
                                    val picked = textColorOf(
                                        swatch.argb,
                                        themePrimary,
                                        style.chapterHeaderCustomColorArgb,
                                    )
                                    if (picked != null) {
                                        scope.launch { preferences.setChapterHeaderColor(picked) }
                                    }
                                }
                                else -> {
                                    val picked = dialogueColorOf(
                                        swatch.argb,
                                        themePrimary,
                                        style.dialogueCustomColorArgb,
                                    )
                                    if (picked != null) {
                                        scope.launch { preferences.setDialogueHighlightColor(picked) }
                                    }
                                }
                            }
                        },
                        onApplyCustom = { argb ->
                            when (target) {
                                EDITOR_COLOR_TARGET_TEXT ->
                                    scope.launch { preferences.setTextCustomColor(argb) }
                                EDITOR_COLOR_TARGET_CHAPTER ->
                                    scope.launch { preferences.setChapterHeaderCustomColor(argb) }
                                else ->
                                    scope.launch { preferences.setDialogueCustomColor(argb) }
                            }
                        },
                        onBack = { colorTarget = EDITOR_COLOR_TARGET_NONE },
                    )
                }
            }
        }
    }
}

/** 排版面板的取色目标：空、正文、章节标题、对话。 */
private const val EDITOR_COLOR_TARGET_NONE = ""

private const val EDITOR_COLOR_TARGET_TEXT = "text"

private const val EDITOR_COLOR_TARGET_CHAPTER = "chapter"

private const val EDITOR_COLOR_TARGET_DIALOGUE = "dialogue"

/** 正文字色预设色表：Custom 档位不列进预设，具体色值由滑块或 ARGB 输入决定。 */
private fun textColorSwatches(
    selected: EditorTextColor,
    themeColor: Color,
    customArgb: Int,
    res: android.content.res.Resources,
): List<EditorColorSwatch> = EditorTextColor.entries
    .filter { it != EditorTextColor.Custom }
    .map { entry ->
        EditorColorSwatch(
            label = res.getString(entry.labelRes()),
            argb = entry.toColor(themeColor, customArgb).toArgb(),
            selected = selected == entry,
        )
    }

private fun textColorOf(argb: Int, themeColor: Color, customArgb: Int): EditorTextColor? =
    EditorTextColor.entries.firstOrNull { entry ->
        entry != EditorTextColor.Custom && entry.toColor(themeColor, customArgb).toArgb() == argb
    }

private fun dialogueColorSwatches(
    selected: EditorDialogueColor,
    themeColor: Color,
    customArgb: Int,
    res: android.content.res.Resources,
): List<EditorColorSwatch> = EditorDialogueColor.entries
    .filter { it != EditorDialogueColor.Custom }
    .map { entry ->
        EditorColorSwatch(
            label = res.getString(entry.labelRes()),
            argb = entry.toColor(themeColor, customArgb).toArgb(),
            selected = selected == entry,
        )
    }

private fun dialogueColorOf(argb: Int, themeColor: Color, customArgb: Int): EditorDialogueColor? =
    EditorDialogueColor.entries.firstOrNull { entry ->
        entry != EditorDialogueColor.Custom && entry.toColor(themeColor, customArgb).toArgb() == argb
    }

private fun EditorLineRuleStyle.cycle(delta: Int): EditorLineRuleStyle {
    val values = EditorLineRuleStyle.entries
    val current = values.indexOf(this)
    return values[((current + delta) % values.size + values.size) % values.size]
}

