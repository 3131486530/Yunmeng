package com.Yunmeng.love.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.Yunmeng.love.R
import com.Yunmeng.love.core.editor.EditorDialogueColor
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

private val LINE_RULE_STROKE_WIDTH = 1f

/** 分组小标题，替代原先一长串没有层次的开关行。 */
@Composable
private fun PanelSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
fun StyleSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
fun StyleStepperRow(
    label: String,
    value: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDecrease) { Text("−") }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(64.dp),
        )
        TextButton(onClick = onIncrease) { Text("+") }
    }
}

/** 行间线条样式的中文名。 */
private fun EditorLineRuleStyle.labelRes(): Int = when (this) {
    EditorLineRuleStyle.Solid -> R.string.line_rule_style_solid
    EditorLineRuleStyle.Dashed -> R.string.line_rule_style_dashed
    EditorLineRuleStyle.Dotted -> R.string.line_rule_style_dotted
    EditorLineRuleStyle.Double -> R.string.line_rule_style_double
    EditorLineRuleStyle.Wave -> R.string.line_rule_style_wave
}

/**
 * 正文行间线条。位置完全取自真实排版结果，滚动时按行底位置偏移绘制。
 *
 * 样式支持实线、虚线、点线、双线与波浪线，由 [EditorLineRuleStyle] 决定。
 */
@Composable
fun EditorLineRules(
    layoutState: State<TextLayoutResult?>,
    scrollState: ScrollState,
    color: Color,
    alpha: Float,
    style: EditorLineRuleStyle,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.clipToBounds()) {
        val layout = layoutState.value ?: return@Canvas
        val ruleColor = color.copy(alpha = alpha)
        val strokeWidth = LINE_RULE_STROKE_WIDTH.dp.toPx()
        val scrollTop = scrollState.value
        val visibleBottom = scrollTop + size.height
        val lineCount = layout.lineCount
        var index = 0
        while (index < lineCount && layout.getLineBottom(index) <= scrollTop) {
            index++
        }
        while (index < lineCount) {
            val bottom = layout.getLineBottom(index)
            if (bottom > visibleBottom + strokeWidth) break
            val y = bottom - scrollTop - strokeWidth / 2f
            drawRule(ruleColor = ruleColor, style = style, strokeWidth = strokeWidth, y = y, width = size.width)
            index++
        }
    }
}

private fun DrawScope.drawRule(
    ruleColor: Color,
    style: EditorLineRuleStyle,
    strokeWidth: Float,
    y: Float,
    width: Float,
) {
    when (style) {
        EditorLineRuleStyle.Solid -> drawLine(
            color = ruleColor,
            start = Offset(0f, y),
            end = Offset(width, y),
            strokeWidth = strokeWidth,
        )

        EditorLineRuleStyle.Dashed -> drawLine(
            color = ruleColor,
            start = Offset(0f, y),
            end = Offset(width, y),
            strokeWidth = strokeWidth,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(strokeWidth * 6f, strokeWidth * 4f)),
        )

        EditorLineRuleStyle.Dotted -> drawLine(
            color = ruleColor,
            start = Offset(0f, y),
            end = Offset(width, y),
            strokeWidth = strokeWidth,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(strokeWidth, strokeWidth * 3f)),
        )

        EditorLineRuleStyle.Double -> {
            val gap = strokeWidth * 1.6f
            drawLine(ruleColor, Offset(0f, y - gap), Offset(width, y - gap), strokeWidth)
            drawLine(ruleColor, Offset(0f, y + gap), Offset(width, y + gap), strokeWidth)
        }

        EditorLineRuleStyle.Wave -> {
            val path = Path()
            val step = strokeWidth * 3f
            val amplitude = strokeWidth * 1.4f
            var x = 0f
            path.moveTo(x, y)
            while (x <= width) {
                path.lineTo(x, y + if (((x / step).toInt() % 2) == 0) amplitude else -amplitude)
                x += step
            }
            drawPath(path = path, color = ruleColor, style = strokeWidth.toDrawStyle())
        }
    }
}

private fun Float.toDrawStyle() = androidx.compose.ui.graphics.drawscope.Stroke(width = this)

/**
 * 字体选择行：内置只保留系统字体，其余为导入字体，导入项可单项删除。
 */
@Composable
fun EditorFontSelector(
    fontId: String,
    importedFonts: List<File>,
    onSelect: (String) -> Unit,
    onImportFont: () -> Unit,
    onDeleteFont: (File) -> Unit,
) {
    val options = remember(importedFonts) { EditorFontCatalog.builtInOptions }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option: EditorFontOption ->
                FilterChip(
                    selected = fontId == option.id,
                    onClick = { onSelect(option.id) },
                    label = { Text(stringResource(option.labelRes)) },
                )
            }
            importedFonts.forEach { file ->
                val id = EditorFontCatalog.idOf(file)
                FilterChip(
                    selected = fontId == id,
                    onClick = { onSelect(id) },
                    label = {
                        Text(
                            text = file.nameWithoutExtension,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = { onDeleteFont(file) }, modifier = Modifier.size(20.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.editor_style_font_delete),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    },
                )
            }
            FilterChip(
                selected = false,
                onClick = onImportFont,
                label = { Text(stringResource(R.string.editor_style_font_import)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
        }
        if (importedFonts.isEmpty()) {
            Text(
                text = stringResource(R.string.editor_style_font_delete_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 2.dp),
            )
        }
    }
}

/** 查找替换底部面板，入口已收进编辑器「更多」菜单。 */
@Composable
fun FindReplaceSheet(
    show: Boolean,
    matches: FindMatches,
    activeIndex: Int,
    caseSensitive: Boolean,
    onQueryChange: (String) -> Unit,
    onCaseSensitiveChange: (Boolean) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReplaceCurrent: (String) -> Unit,
    onReplaceAll: (String) -> Unit,
    onClose: () -> Unit,
) {
    if (!show) return
    var query by rememberSaveable { mutableStateOf("") }
    var replacement by rememberSaveable { mutableStateOf("") }
    ExpressiveMenuSheet(
        expanded = true,
        onDismissRequest = onClose,
        title = stringResource(R.string.editor_find_replace),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onQueryChange(it)
                },
                singleLine = true,
                label = { Text(stringResource(R.string.editor_find_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (matches.matches.isEmpty()) {
                        stringResource(R.string.editor_find_no_match)
                    } else {
                        "${activeIndex + 1}/${matches.matches.size}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onPrevious) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.editor_find_previous),
                        modifier = Modifier.size(18.dp),
                    )
                }
                TextButton(onClick = onNext) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.editor_find_next),
                        modifier = Modifier.size(18.dp),
                    )
                }
                TextButton(onClick = { onCaseSensitiveChange(!caseSensitive) }) {
                    Text(
                        text = "Aa",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (caseSensitive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            if (matches.truncated) {
                Text(
                    text = stringResource(R.string.editor_find_truncated, matches.matches.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            OutlinedTextField(
                value = replacement,
                onValueChange = { replacement = it },
                singleLine = true,
                label = { Text(stringResource(R.string.editor_replace_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { onReplaceAll(replacement) }) {
                    Text(stringResource(R.string.editor_replace_all))
                }
                TextButton(onClick = { onReplaceCurrent(replacement) }) {
                    Text(stringResource(R.string.editor_replace_one))
                }
            }
        }
    }
}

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
    ExpressiveMenuSheet(
        expanded = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.editor_style_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
        ) {
            PanelSectionTitle(stringResource(R.string.editor_style_sec_body))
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
                value = "${(style.lineHeightMultiplier * 100).toInt()}%",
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
                onDecrease = { scope.launch { preferences.stepBottomPadding(-8) } },
                onIncrease = { scope.launch { preferences.stepBottomPadding(8) } },
            )
            StyleStepperRow(
                label = stringResource(R.string.editor_style_row_text_color),
                value = stringResource(style.textColor.labelRes()),
                onDecrease = { scope.launch { preferences.stepTextColor() } },
                onIncrease = { scope.launch { preferences.stepTextColor() } },
            )
            StyleStepperRow(
                label = stringResource(R.string.editor_style_row_indent),
                value = "${style.firstLineIndentChars}",
                onDecrease = { scope.launch { preferences.stepIndentChars(-1) } },
                onIncrease = { scope.launch { preferences.stepIndentChars(1) } },
            )
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_paragraph_gap),
                checked = style.paragraphGapEnabled,
                onCheckedChange = { scope.launch { preferences.setParagraphGapEnabled(it) } },
            )
            if (style.paragraphGapEnabled) {
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_row_paragraph_gap_size),
                    value = "${style.paragraphGapSp}",
                    onDecrease = { scope.launch { preferences.stepParagraphGap(-1) } },
                    onIncrease = { scope.launch { preferences.stepParagraphGap(1) } },
                )
            }
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_sentence_lead),
                checked = style.sentenceLeadEnabled,
                onCheckedChange = { scope.launch { preferences.setSentenceLead(it) } },
            )
            if (style.sentenceLeadEnabled) {
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_row_sentence_lead_scale),
                    value = "${(style.sentenceLeadScale * 100).toInt()}%",
                    onDecrease = { scope.launch { preferences.stepSentenceLeadScale(-0.05f) } },
                    onIncrease = { scope.launch { preferences.stepSentenceLeadScale(0.05f) } },
                )
            }

            PanelSectionTitle(stringResource(R.string.editor_style_sec_paragraph))
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_auto_indent),
                checked = paragraphSettings.indent,
                onCheckedChange = { scope.launch { paragraphPreferences.setIndent(it) } },
            )
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_auto_blank_line),
                checked = paragraphSettings.blankLine,
                onCheckedChange = { scope.launch { paragraphPreferences.setBlankLine(it) } },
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
            StyleStepperRow(
                label = stringResource(R.string.editor_style_row_chapter_title_color),
                value = stringResource(style.chapterHeaderColor.labelRes()),
                onDecrease = { scope.launch { preferences.stepChapterHeaderColor() } },
                onIncrease = { scope.launch { preferences.stepChapterHeaderColor() } },
            )

            PanelSectionTitle(stringResource(R.string.editor_style_sec_dialogue))
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_dialogue_switch),
                checked = style.dialogueHighlightEnabled,
                onCheckedChange = { scope.launch { preferences.setDialogueHighlight(it) } },
            )
            StyleStepperRow(
                label = stringResource(R.string.editor_style_row_dialogue_color),
                value = stringResource(style.dialogueHighlightColor.labelRes()),
                onDecrease = { scope.launch { preferences.stepDialogueHighlightColor() } },
                onIncrease = { scope.launch { preferences.stepDialogueHighlightColor() } },
            )

            PanelSectionTitle(stringResource(R.string.editor_style_sec_line_rule))
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_line_rule_switch),
                checked = style.lineRuleEnabled,
                onCheckedChange = { scope.launch { preferences.setLineRule(it) } },
            )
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
                value = "${(style.lineRuleAlpha * 100).toInt()}%",
                onDecrease = { scope.launch { preferences.stepLineRulePercent(-10) } },
                onIncrease = { scope.launch { preferences.stepLineRulePercent(10) } },
            )
            StyleStepperRow(
                label = stringResource(R.string.editor_style_row_line_rule_color),
                value = stringResource(style.lineRuleColor.labelRes()),
                onDecrease = { scope.launch { preferences.stepLineRuleColor() } },
                onIncrease = { scope.launch { preferences.stepLineRuleColor() } },
            )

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
}

private fun EditorLineRuleStyle.cycle(delta: Int): EditorLineRuleStyle {
    val values = EditorLineRuleStyle.entries
    val current = values.indexOf(this)
    return values[((current + delta) % values.size + values.size) % values.size]
}

/**
 * 快捷功能栏配置面板。
 *
 * 只做增减，不做自定义排序：功能集合对应的是作品与编辑器里已有的能力，
 * 顺序按枚举固定，用户决定"显示哪些"，避免出现两套顺序规则。
 */
@Composable
internal fun EditorQuickActionsSheet(
    expanded: Boolean,
    selected: List<EditorQuickAction>,
    onToggle: (EditorQuickAction, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedKeys = selected.map { it.key }.toSet()
    ExpressiveMenuSheet(
        expanded = expanded,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.editor_quick_configure),
    ) {
        PanelSectionTitle(stringResource(R.string.editor_quick_configure_hint))
        EditorQuickAction.entries.forEach { action ->
            val checked = action.key in selectedKeys
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle(action, !checked) }
                    .padding(horizontal = 4.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = action.icon(),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(action.labelRes()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = checked, onCheckedChange = { onToggle(action, it) })
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.editor_quick_configure_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
