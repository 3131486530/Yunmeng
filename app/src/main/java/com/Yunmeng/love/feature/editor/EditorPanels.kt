package com.Yunmeng.love.feature.editor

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

/**
 * 颜色行：展示当前色值与色块，点击进入取色面板。
 * 颜色可自定义后不再适合「−/+」三列步进，改为点开面板选择。
 */
@Composable
fun StyleColorRow(
    label: String,
    value: String,
    color: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
        // 段间空行是显示层插入的零宽占位行，行高极小，跳过不画，避免段间多出一条假线
        val minLineHeight = LINE_RULE_MIN_LINE_HEIGHT.toPx()
        var index = 0
        while (index < lineCount && layout.getLineBottom(index) <= scrollTop) {
            index++
        }
        while (index < lineCount) {
            val top = layout.getLineTop(index)
            val bottom = layout.getLineBottom(index)
            if (bottom > visibleBottom + strokeWidth) break
            if (bottom - top >= minLineHeight) {
                // 线条落在该行内容底部之内（文字下方），不再压在字形下缘或飘到行外；
                // 内边距与正文一致，调字号、行高、段距都只跟着这一行移动
                val y = bottom - scrollTop - strokeWidth
                drawRule(
                    ruleColor = ruleColor,
                    style = style,
                    strokeWidth = strokeWidth,
                    y = y,
                    width = size.width,
                )
            }
            index++
        }
    }
}

/** 低于该行高的行（段间空行占位）不画行间线条。 */
private val LINE_RULE_MIN_LINE_HEIGHT = 4.dp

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
                onDecrease = { scope.launch { preferences.stepBottomPadding(-8) } },
                onIncrease = { scope.launch { preferences.stepBottomPadding(8) } },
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
                StyleSwitchRow(
                    label = stringResource(R.string.editor_style_row_sentence_lead_weight),
                    checked = style.sentenceLeadWeightOnly,
                    onCheckedChange = { scope.launch { preferences.setSentenceLeadWeightOnly(it) } },
                )
                if (!style.sentenceLeadWeightOnly) {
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
            }
            StyleSwitchRow(
                label = stringResource(R.string.editor_style_row_text_prewarm),
                checked = style.textLayoutPrewarmEnabled,
                onCheckedChange = { scope.launch { preferences.setTextLayoutPrewarm(it) } },
            )

            PanelSectionTitle(stringResource(R.string.editor_style_sec_paragraph))
            // 段首缩进已由显示层固定渲染且删不掉，这里不再提供自动缩进开关。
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

/**
 * 快捷功能栏配置面板。
 *
 * 左到右的顺序就是功能栏的显示顺序：已启用的项可以上移、下移、移除，
 * 未启用的项点一下加到末尾。全部操作即时生效并立即持久化。
 */
@Composable
internal fun EditorQuickActionsSheet(
    expanded: Boolean,
    selected: List<EditorQuickAction>,
    onToggle: (EditorQuickAction, Boolean) -> Unit,
    onMove: (EditorQuickAction, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedKeys = selected.map { it.key }.toSet()
    val available = EditorQuickAction.entries.filter { it.key !in selectedKeys }
    ExpressiveMenuSheet(
        expanded = expanded,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.editor_quick_configure),
    ) {
        PanelSectionTitle(stringResource(R.string.editor_quick_configure_hint))
        selected.forEachIndexed { index, action ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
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
                IconButton(
                    onClick = { onMove(action, -1) },
                    enabled = index > 0,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.editor_quick_move_left),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { onMove(action, 1) },
                    enabled = index < selected.lastIndex,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.editor_quick_move_right),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { onToggle(action, false) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.editor_quick_remove),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        PanelSectionTitle(stringResource(R.string.editor_quick_available_section))
        if (available.isEmpty()) {
            Text(
                text = stringResource(R.string.editor_quick_all_added),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            )
        } else {
            available.forEach { action ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                        .clickable { onToggle(action, true) }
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
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.editor_quick_add),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.editor_quick_configure_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 自绘光标的宽度，两像素宽与系统光标观感一致。 */
private val CARET_BAR_WIDTH = 2.dp

/**
 * 自绘录入光标。
 *
 * BasicTextField 自带光标的高度直接取行高，行高倍数一调大，光标就比字高出一大截，
 * 只改 TextStyle 的 includeFontPadding 与 LineHeightStyle 完全管不到它。
 * 这里把原生光标设成透明，按文字布局自己画一根高度贴合字号的光标：
 * 垂直方向在当前行居中，水平取文字布局给出的插入点；段间空行属于显示层插入，
 * 位置统一走 [EditorDisplayTransformation.displayOffset] 换算，避免上下错行。
 */
@Composable
internal fun EditorCaret(
    layoutState: State<TextLayoutResult?>,
    caretOffset: () -> Int,
    sourceText: () -> String,
    paragraphGapEnabled: Boolean,
    indentChars: Int = 0,
    scrollState: ScrollState,
    color: Color,
    caretHeight: Dp,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val transition = rememberInfiniteTransition(label = "caret")
    val blinkAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 560, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "caretAlpha",
    )
    // 光标位置换算要整篇扫一遍找段间空行与缩进点，原来写在 Canvas 绘制块里，
    // 光标闪烁动画每帧都会触发重绘，等于每秒六十次整篇扫描，长章节里光标输入会明显发涩。
    // 这里把它提到绘制块外，只在正文或光标位置变化时重算，闪烁只改透明度。
    //
    // 正文与光标改为在光标图层内部读取：原来由编辑器整屏把 textState.text 与 selection.end
    // 当作参数算好再传进来，等于每敲一个字都让整屏订阅正文变化、连带顶栏底栏一起重组；
    // 现在读取点收在这一层，重组范围只到光标自己，父级不再跟着正文刷新。
    val caretPosition = caretOffset()
    val source = sourceText()
    val displayOffset = remember(source, caretPosition, paragraphGapEnabled, indentChars) {
        EditorDisplayTransformation.displayOffset(
            source = source,
            position = caretPosition,
            paragraphGapEnabled = paragraphGapEnabled,
            indentChars = indentChars,
        )
    }
    Canvas(modifier.clipToBounds()) {
        val layout = layoutState.value ?: return@Canvas
        val maxOffset = layout.layoutInput.text.length
        val caretRect = layout.getCursorRect(displayOffset.coerceIn(0, maxOffset))
        val barHeight = caretHeight.toPx()
        val centerY = caretRect.center.y - scrollState.value
        val top = centerY - barHeight / 2f
        if (top + barHeight < 0f || top > size.height) return@Canvas
        val barWidth = CARET_BAR_WIDTH.toPx()
        drawRoundRect(
            color = color.copy(alpha = color.alpha * blinkAlpha),
            topLeft = Offset(caretRect.left, top),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(barWidth / 2f),
        )
    }
}
