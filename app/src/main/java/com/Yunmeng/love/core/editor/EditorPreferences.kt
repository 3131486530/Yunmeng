package com.Yunmeng.love.core.editor

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 正文水平对齐方式，对应旧版格式卡片里的靠左、居中、靠右三档。 */
enum class EditorTextAlign {
    Start,
    Center,
    End,
    Justify,
    ;

    /** 按靠左、居中、靠右的顺序循环切换。 */
    fun next(): EditorTextAlign = when (this) {
        Start -> Center
        Center -> End
        End -> Justify
        Justify -> Start
    }
}

/** 行间线条配色，避免线条只能跟正文同色。 */
enum class EditorLineRuleColor {
    Body,
    Accent,
    Muted,
    ;

    /** 按跟随正文、主题主色、中性灰的顺序循环切换。 */
    fun next(): EditorLineRuleColor = when (this) {
        Body -> Accent
        Accent -> Muted
        Muted -> Body
    }
}

/** 正文字色，对应旧版格式卡片里的字体颜色档位；Theme 表示跟随日间夜间主题，Custom 取用户自选色值。 */
enum class EditorTextColor {
    Theme,
    Ink,
    Sepia,
    Green,
    Navy,
    Custom,
    ;

    /** 按跟随主题、墨黑、暖褐、墨绿、深蓝、自定义的顺序循环切换。 */
    fun next(): EditorTextColor = when (this) {
        Theme -> Ink
        Ink -> Sepia
        Sepia -> Green
        Green -> Navy
        Navy -> Custom
        Custom -> Theme
    }
}

/**
 * 对话高亮配色：引号内文字可单独着色，Theme 表示跟随主题主色，Custom 取用户自选色值。
 */
enum class EditorDialogueColor {
    Theme,
    Blue,
    Amber,
    Green,
    Purple,
    Rose,
    Teal,
    Gray,
    Custom,
    ;

    fun next(): EditorDialogueColor = entries[(ordinal + 1) % entries.size]
}

/**
 * 写作台编辑正文的排版偏好，与阅读页各自独立。
 * 缩进、空行、段间距、字间距、对齐、边距都在显示层生效，不写入正文内容。
 */
/** 正文行间线条样式。 */
enum class EditorLineRuleStyle { Solid, Dashed, Dotted, Double, Wave }

data class EditorStyle(
    val fontSizeSp: Int = DEFAULT_FONT_SIZE,
    val lineHeightMultiplier: Float = DEFAULT_LINE_HEIGHT,
    val letterSpacingEm: Float = DEFAULT_LETTER_SPACING,
    val textAlign: EditorTextAlign = DEFAULT_TEXT_ALIGN,
    val firstLineIndentChars: Int = DEFAULT_INDENT_CHARS,
    val paragraphGapEnabled: Boolean = DEFAULT_PARAGRAPH_GAP_ENABLED,
    val paragraphGapSp: Int = DEFAULT_PARAGRAPH_GAP_SP,
    val horizontalPaddingDp: Int = DEFAULT_HORIZONTAL_PADDING,
    val bottomPaddingDp: Int = DEFAULT_BOTTOM_PADDING,
    val textColor: EditorTextColor = DEFAULT_TEXT_COLOR,
    val textColorCustomArgb: Int = DEFAULT_CUSTOM_TEXT_COLOR,
    val dialogueHighlightEnabled: Boolean = DEFAULT_DIALOGUE_HIGHLIGHT_ENABLED,
    val focusModeEnabled: Boolean = DEFAULT_FOCUS_MODE_ENABLED,
    val chapterHeaderVisible: Boolean = DEFAULT_CHAPTER_HEADER_VISIBLE,
    val chapterHeaderColor: EditorTextColor = DEFAULT_CHAPTER_HEADER_COLOR,
    val chapterHeaderCustomColorArgb: Int = DEFAULT_CUSTOM_CHAPTER_HEADER_COLOR,
    val sentenceLeadEnabled: Boolean = DEFAULT_SENTENCE_LEAD_ENABLED,
    val sentenceLeadScale: Float = DEFAULT_SENTENCE_LEAD_SCALE,
    val sentenceLeadWeightOnly: Boolean = DEFAULT_SENTENCE_LEAD_WEIGHT_ONLY,
    val textLayoutPrewarmEnabled: Boolean = DEFAULT_TEXT_LAYOUT_PREWARM_ENABLED,
    val lineRuleEnabled: Boolean = DEFAULT_LINE_RULE_ENABLED,
    val lineRulePercent: Int = DEFAULT_LINE_RULE_PERCENT,
    val lineRuleColor: EditorLineRuleColor = DEFAULT_LINE_RULE_COLOR,
    val dialogueHighlightColor: EditorDialogueColor = DEFAULT_DIALOGUE_HIGHLIGHT_COLOR,
    val dialogueCustomColorArgb: Int = DEFAULT_CUSTOM_DIALOGUE_COLOR,
    val fontId: String = DEFAULT_FONT_ID,
    val chapterHeaderFontId: String = DEFAULT_CHAPTER_HEADER_FONT_ID,
    val chapterHeaderFontSizeSp: Int = DEFAULT_CHAPTER_HEADER_FONT_SIZE,
    val lineRuleStyle: EditorLineRuleStyle = DEFAULT_LINE_RULE_STYLE,
) {
    /** 行间线条的透明度，按整数百分比换算。 */
    val lineRuleAlpha: Float get() = lineRulePercent / 100f

    /** 段间距换算成段落行高，供显示层使用。 */
    val paragraphGapLineHeight: Float get() = paragraphGapSp.toFloat()

    /** 句首放大的百分比整数表示，用于面板文案。 */
    val sentenceLeadPercent: Int get() = Math.round(sentenceLeadScale * 100f)

    /** 字间距的百分比整数表示，用于面板文案。 */
    val letterSpacingPercent: Int get() = Math.round(letterSpacingEm * 100f)

    companion object {
        const val DEFAULT_FONT_SIZE = 20
        const val MIN_FONT_SIZE = 12
        const val MAX_FONT_SIZE = 28
        const val DEFAULT_LINE_HEIGHT = 1.7f
        const val MIN_LINE_HEIGHT = 0f
        const val MAX_LINE_HEIGHT = 2.4f
        const val LINE_HEIGHT_STEP = 0.05f

        /** 字间距缺省 10%，行间更松一点，长段落不显拥挤。 */
        const val DEFAULT_LETTER_SPACING = 0.1f
        const val MIN_LETTER_SPACING = 0f
        const val MAX_LETTER_SPACING = 0.2f
        const val LETTER_SPACING_STEP = 0.02f

        val DEFAULT_TEXT_ALIGN = EditorTextAlign.Start

        const val DEFAULT_INDENT_CHARS = 0
        const val MIN_INDENT_CHARS = 0
        const val MAX_INDENT_CHARS = 4

        /**
         * 段首缩进由显示层固定插入两个全角空格实现，不写入正文、退格删不掉，
         * 因此不再暴露给用户调整；面板里既无「首行缩进」也无「智能缩进」入口。
         */
        const val PARAGRAPH_INDENT_CHARS = 2

        const val DEFAULT_FOCUS_MODE_ENABLED = false

        /** 段间距已从排版面板移除，段落之间恒为 0，避免顶出大块空白。 */
        const val DEFAULT_PARAGRAPH_GAP_ENABLED = false
        const val DEFAULT_PARAGRAPH_GAP_SP = 0
        const val MIN_PARAGRAPH_GAP_SP = 0
        const val MAX_PARAGRAPH_GAP_SP = 40
        const val PARAGRAPH_GAP_STEP = 2

        const val DEFAULT_HORIZONTAL_PADDING = 20
        const val MIN_HORIZONTAL_PADDING = 0
        const val MAX_HORIZONTAL_PADDING = 48
        const val HORIZONTAL_PADDING_STEP = 4

        /** 底边距是正文末尾的额外滚动留白，让最后一行能停在键盘上方。 */
        const val DEFAULT_BOTTOM_PADDING = 0
        const val MIN_BOTTOM_PADDING = 0
        const val MAX_BOTTOM_PADDING = 320
        const val BOTTOM_PADDING_STEP = 20

        /** 字色缺省跟随主题，避免夜间模式下正文被固定深色压得看不清。 */
        val DEFAULT_TEXT_COLOR = EditorTextColor.Theme

        /** 对话高亮缺省关闭，避免偏好旧版习惯之外的读者被引号着色干扰。 */
        const val DEFAULT_DIALOGUE_HIGHLIGHT_ENABLED = true

        /** 章节标题缺省显示，长章节里能随时确认自己在写哪一章。 */
        const val DEFAULT_CHAPTER_HEADER_VISIBLE = true

        /** 标题配色缺省取主题主色，与正文形成层级差。 */
        val DEFAULT_CHAPTER_HEADER_COLOR = EditorTextColor.Theme

        /**
         * 自定义色的初始值：正文墨黑、标题墨绿、对话绿，
         * 与各自最常用的预设档位观感一致，切到自定义时不会突然跳成刺眼的纯色。
         */
        val DEFAULT_CUSTOM_TEXT_COLOR = 0xFF1A1A1A.toInt()
        val DEFAULT_CUSTOM_CHAPTER_HEADER_COLOR = 0xFF1F4D3A.toInt()
        val DEFAULT_CUSTOM_DIALOGUE_COLOR = 0xFF2E7D4F.toInt()

        /** 句首加粗放大缺省关闭，不打扰偏好纯净正文的读者。 */
        const val DEFAULT_SENTENCE_LEAD_ENABLED = true
        const val DEFAULT_SENTENCE_LEAD_SCALE = 1.3f
        const val MIN_SENTENCE_LEAD_SCALE = 0f
        const val MAX_SENTENCE_LEAD_SCALE = 1.3f
        const val SENTENCE_LEAD_STEP = 0.04f

        /**
         * 句首强调缺省用加粗代替放大。
         *
         * 变字号会让同一行出现不同字高的 run，每次按键都要重算行高与基线，是长篇排版的
         * 主成本；只改字重则字号与行高都不动，保留强调观感的同时消掉这部分重排。
         */
        const val DEFAULT_SENTENCE_LEAD_WEIGHT_ONLY = true

        /**
         * 进页排版预热缺省关闭。
         *
         * 5.5.33 真机反馈预热对进页卡顿「作用不大」：字体与行布局类加载在首批装载里已经完成，
         * 预热没有可省的首次成本，只是多跑一遍后台排版。开关保留，便于需要时自行打开对照。
         */
        const val DEFAULT_TEXT_LAYOUT_PREWARM_ENABLED = false

        /** 行间线条缺省关闭，避免一开始就干扰纯文本观感。 */
        const val DEFAULT_LINE_RULE_ENABLED = false
        const val DEFAULT_LINE_RULE_PERCENT = 20
        const val MIN_LINE_RULE_PERCENT = 0
        const val MAX_LINE_RULE_PERCENT = 60
        const val LINE_RULE_STEP = 10

        /** 线条配色缺省跟随正文，保持与文字同一视觉层级。 */
        val DEFAULT_LINE_RULE_COLOR = EditorLineRuleColor.Body

        /** 对话高亮缺省用绿色，用户可在样式面板逐档换色或改回跟随主题。 */
        val DEFAULT_DIALOGUE_HIGHLIGHT_COLOR = EditorDialogueColor.Green

        /** 正文字体缺省用系统字体，导入字体以 file: 前缀记录。 */
        const val DEFAULT_FONT_ID = EditorFontCatalog.SYSTEM_FONT_ID
        const val DEFAULT_CHAPTER_HEADER_FONT_ID = EditorFontCatalog.SYSTEM_FONT_ID
        const val DEFAULT_CHAPTER_HEADER_FONT_SIZE = 23
        const val MIN_CHAPTER_HEADER_FONT_SIZE = 14
        const val MAX_CHAPTER_HEADER_FONT_SIZE = 32
        val DEFAULT_LINE_RULE_STYLE = EditorLineRuleStyle.Dashed
    }
}

private val Context.editorDataStore by preferencesDataStore(name = "editor_preferences")

private val KEY_FONT_SIZE = intPreferencesKey("editor_font_size_sp")
private val KEY_LINE_HEIGHT = floatPreferencesKey("editor_line_height")
private val KEY_LETTER_SPACING = floatPreferencesKey("editor_letter_spacing_em")
private val KEY_TEXT_ALIGN = stringPreferencesKey("editor_text_align")
private val KEY_INDENT_CHARS = intPreferencesKey("editor_first_line_indent_chars")
private val KEY_PARAGRAPH_GAP_ENABLED = booleanPreferencesKey("editor_paragraph_gap_enabled")
private val KEY_PARAGRAPH_GAP_SP = intPreferencesKey("editor_paragraph_gap_sp")
private val KEY_HORIZONTAL_PADDING = intPreferencesKey("editor_horizontal_padding_dp")
private val KEY_BOTTOM_PADDING = intPreferencesKey("editor_bottom_padding_dp")
private val KEY_TEXT_COLOR = stringPreferencesKey("editor_text_color")

/** 正文字色选自定义时记下的色值（ARGB）。 */
private val KEY_TEXT_COLOR_CUSTOM = intPreferencesKey("editor_text_color_custom_argb")
private val KEY_DIALOGUE_HIGHLIGHT = booleanPreferencesKey("editor_dialogue_highlight_enabled")

/** 对话高亮配色档位。 */
private val KEY_DIALOGUE_HIGHLIGHT_COLOR = stringPreferencesKey("editor_dialogue_highlight_color")

/** 对话色选自定义时记下的色值（ARGB）。 */
private val KEY_DIALOGUE_HIGHLIGHT_COLOR_CUSTOM = intPreferencesKey("editor_dialogue_highlight_color_custom_argb")

/** 正文字体：内置字体族 id 或 file:导入文件名。 */
private val KEY_FONT_ID = stringPreferencesKey("editor_font_id")
private val KEY_CHAPTER_HEADER_FONT_ID = stringPreferencesKey("editor_chapter_header_font_id")
private val KEY_CHAPTER_HEADER_FONT_SIZE = intPreferencesKey("editor_chapter_header_font_size_sp")
private val KEY_LINE_RULE_STYLE = stringPreferencesKey("editor_line_rule_style")

/** 输入内核：换行自动延续缩进。 */
private val KEY_INPUT_SMART_INDENT = booleanPreferencesKey("editor_input_smart_indent_enabled")

/** 输入内核：成对符号之间回车直接跳出。 */
private val KEY_INPUT_BRACKET_EXIT = booleanPreferencesKey("editor_input_bracket_enter_exit_enabled")

/** 输入内核：自动段落缩进所用的缩进单位下标。 */
private val KEY_INPUT_INDENT_UNIT = intPreferencesKey("editor_input_indent_unit_index")

/** 正文下方插入符号栏是否常驻。 */
private val KEY_SYMBOL_BAR = booleanPreferencesKey("editor_symbol_bar_visible")
private val KEY_FOCUS_MODE = booleanPreferencesKey("editor_focus_mode_enabled")
private val KEY_CHAPTER_HEADER = booleanPreferencesKey("editor_chapter_header_visible")
private val KEY_CHAPTER_HEADER_COLOR = stringPreferencesKey("editor_chapter_header_color")

/** 标题色选自定义时记下的色值（ARGB）。 */
private val KEY_CHAPTER_HEADER_COLOR_CUSTOM = intPreferencesKey("editor_chapter_header_color_custom_argb")
private val KEY_SENTENCE_LEAD = booleanPreferencesKey("editor_sentence_lead_enabled")
private val KEY_SENTENCE_LEAD_SCALE = floatPreferencesKey("editor_sentence_lead_scale")
private val KEY_SENTENCE_LEAD_WEIGHT_ONLY = booleanPreferencesKey("editor_sentence_lead_weight_only")
private val KEY_TEXT_LAYOUT_PREWARM = booleanPreferencesKey("editor_text_layout_prewarm_enabled")
private val KEY_LINE_RULE = booleanPreferencesKey("editor_line_rule_enabled")
private val KEY_LINE_RULE_PERCENT = intPreferencesKey("editor_line_rule_percent")
private val KEY_LINE_RULE_COLOR = stringPreferencesKey("editor_line_rule_color")
private val KEY_QUICK_ACTIONS = stringPreferencesKey("editor_quick_actions")

class EditorPreferences(private val context: Context) {

    /** 输入内核偏好：智能缩进、成对符号回车跳出、符号栏显隐。 */
    val inputSettings: Flow<EditorInputSettings> = context.editorDataStore.data.map { prefs ->
        EditorInputSettings(
            smartIndentEnabled = prefs[KEY_INPUT_SMART_INDENT]
                ?: EditorInputSettings.DEFAULT_SMART_INDENT_ENABLED,
            indentUnit = indentUnitOf(prefs[KEY_INPUT_INDENT_UNIT]),
            displayFirstLineIndent =
                (prefs[KEY_INDENT_CHARS] ?: EditorStyle.DEFAULT_INDENT_CHARS) > 0,
            bracketEnterExitEnabled = prefs[KEY_INPUT_BRACKET_EXIT]
                ?: EditorInputSettings.DEFAULT_BRACKET_ENTER_EXIT_ENABLED,
            symbolBarVisible = prefs[KEY_SYMBOL_BAR]
                ?: EditorInputSettings.DEFAULT_SYMBOL_BAR_VISIBLE,
        )
    }

    /** 快捷功能栏摆放的功能，按固定顺序展示，用户可自由增减。 */
    val quickActions: Flow<List<EditorQuickAction>> = context.editorDataStore.data.map { prefs ->
        EditorQuickAction.parse(prefs[KEY_QUICK_ACTIONS])
    }

    val style: Flow<EditorStyle> = context.editorDataStore.data.map { prefs ->
        EditorStyle(
            fontSizeSp = (prefs[KEY_FONT_SIZE] ?: EditorStyle.DEFAULT_FONT_SIZE)
                .coerceIn(EditorStyle.MIN_FONT_SIZE, EditorStyle.MAX_FONT_SIZE),
            lineHeightMultiplier = (prefs[KEY_LINE_HEIGHT] ?: EditorStyle.DEFAULT_LINE_HEIGHT)
                .coerceIn(EditorStyle.MIN_LINE_HEIGHT, EditorStyle.MAX_LINE_HEIGHT),
            letterSpacingEm = (prefs[KEY_LETTER_SPACING] ?: EditorStyle.DEFAULT_LETTER_SPACING)
                .coerceIn(EditorStyle.MIN_LETTER_SPACING, EditorStyle.MAX_LETTER_SPACING),
            textAlign = parseTextAlign(prefs[KEY_TEXT_ALIGN]),
            firstLineIndentChars = (prefs[KEY_INDENT_CHARS] ?: EditorStyle.DEFAULT_INDENT_CHARS)
                .coerceIn(EditorStyle.MIN_INDENT_CHARS, EditorStyle.MAX_INDENT_CHARS),
            paragraphGapEnabled = prefs[KEY_PARAGRAPH_GAP_ENABLED] ?: EditorStyle.DEFAULT_PARAGRAPH_GAP_ENABLED,
            paragraphGapSp = (prefs[KEY_PARAGRAPH_GAP_SP] ?: EditorStyle.DEFAULT_PARAGRAPH_GAP_SP)
                .coerceIn(EditorStyle.MIN_PARAGRAPH_GAP_SP, EditorStyle.MAX_PARAGRAPH_GAP_SP),
            horizontalPaddingDp = (prefs[KEY_HORIZONTAL_PADDING] ?: EditorStyle.DEFAULT_HORIZONTAL_PADDING)
                .coerceIn(EditorStyle.MIN_HORIZONTAL_PADDING, EditorStyle.MAX_HORIZONTAL_PADDING),
            bottomPaddingDp = (prefs[KEY_BOTTOM_PADDING] ?: EditorStyle.DEFAULT_BOTTOM_PADDING)
                .coerceIn(EditorStyle.MIN_BOTTOM_PADDING, EditorStyle.MAX_BOTTOM_PADDING),
            textColor = parseTextColor(prefs[KEY_TEXT_COLOR]),
            textColorCustomArgb = prefs[KEY_TEXT_COLOR_CUSTOM] ?: EditorStyle.DEFAULT_CUSTOM_TEXT_COLOR,
            dialogueHighlightEnabled = prefs[KEY_DIALOGUE_HIGHLIGHT]
                ?: EditorStyle.DEFAULT_DIALOGUE_HIGHLIGHT_ENABLED,
            dialogueHighlightColor = parseDialogueColor(prefs[KEY_DIALOGUE_HIGHLIGHT_COLOR]),
            dialogueCustomColorArgb = prefs[KEY_DIALOGUE_HIGHLIGHT_COLOR_CUSTOM]
                ?: EditorStyle.DEFAULT_CUSTOM_DIALOGUE_COLOR,
            fontId = prefs[KEY_FONT_ID] ?: EditorStyle.DEFAULT_FONT_ID,
            chapterHeaderFontId = prefs[KEY_CHAPTER_HEADER_FONT_ID] ?: EditorStyle.DEFAULT_CHAPTER_HEADER_FONT_ID,
            chapterHeaderFontSizeSp = prefs[KEY_CHAPTER_HEADER_FONT_SIZE] ?: EditorStyle.DEFAULT_CHAPTER_HEADER_FONT_SIZE,
            lineRuleStyle = parseLineRuleStyle(prefs[KEY_LINE_RULE_STYLE]),
            focusModeEnabled = prefs[KEY_FOCUS_MODE] ?: EditorStyle.DEFAULT_FOCUS_MODE_ENABLED,
            chapterHeaderVisible = prefs[KEY_CHAPTER_HEADER] ?: EditorStyle.DEFAULT_CHAPTER_HEADER_VISIBLE,
            chapterHeaderColor = parseTextColor(prefs[KEY_CHAPTER_HEADER_COLOR]),
            chapterHeaderCustomColorArgb = prefs[KEY_CHAPTER_HEADER_COLOR_CUSTOM]
                ?: EditorStyle.DEFAULT_CUSTOM_CHAPTER_HEADER_COLOR,
            sentenceLeadEnabled = prefs[KEY_SENTENCE_LEAD] ?: EditorStyle.DEFAULT_SENTENCE_LEAD_ENABLED,
            sentenceLeadScale = (prefs[KEY_SENTENCE_LEAD_SCALE] ?: EditorStyle.DEFAULT_SENTENCE_LEAD_SCALE)
                .coerceIn(EditorStyle.MIN_SENTENCE_LEAD_SCALE, EditorStyle.MAX_SENTENCE_LEAD_SCALE),
            sentenceLeadWeightOnly = prefs[KEY_SENTENCE_LEAD_WEIGHT_ONLY]
                ?: EditorStyle.DEFAULT_SENTENCE_LEAD_WEIGHT_ONLY,
            textLayoutPrewarmEnabled = prefs[KEY_TEXT_LAYOUT_PREWARM]
                ?: EditorStyle.DEFAULT_TEXT_LAYOUT_PREWARM_ENABLED,
            lineRuleColor = parseLineRuleColor(prefs[KEY_LINE_RULE_COLOR]),
            lineRuleEnabled = prefs[KEY_LINE_RULE] ?: EditorStyle.DEFAULT_LINE_RULE_ENABLED,
            lineRulePercent = (prefs[KEY_LINE_RULE_PERCENT] ?: EditorStyle.DEFAULT_LINE_RULE_PERCENT)
                .coerceIn(EditorStyle.MIN_LINE_RULE_PERCENT, EditorStyle.MAX_LINE_RULE_PERCENT),
        )
    }

    suspend fun stepFontSize(delta: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_FONT_SIZE] ?: EditorStyle.DEFAULT_FONT_SIZE
            prefs[KEY_FONT_SIZE] = (current + delta)
                .coerceIn(EditorStyle.MIN_FONT_SIZE, EditorStyle.MAX_FONT_SIZE)
        }
    }

    suspend fun stepLineHeight(delta: Float) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_LINE_HEIGHT] ?: EditorStyle.DEFAULT_LINE_HEIGHT
            val next = current + delta
            // 面板按 0.05 步进，取两位小数后再夹取，避免被四舍五入卡在原值上
            val rounded = Math.round(next * 100f) / 100f
            prefs[KEY_LINE_HEIGHT] = rounded
                .coerceIn(EditorStyle.MIN_LINE_HEIGHT, EditorStyle.MAX_LINE_HEIGHT)
        }
    }

    /** 直接指定正文字号，供设置页的全局字号使用，与写作台字号共用同一份偏好。 */
    suspend fun setFontSize(sp: Int) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_FONT_SIZE] = sp.coerceIn(EditorStyle.MIN_FONT_SIZE, EditorStyle.MAX_FONT_SIZE)
        }
    }

    suspend fun stepLetterSpacing(delta: Float) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_LETTER_SPACING] ?: EditorStyle.DEFAULT_LETTER_SPACING
            val rounded = Math.round((current + delta) * 100f) / 100f
            prefs[KEY_LETTER_SPACING] = rounded
                .coerceIn(EditorStyle.MIN_LETTER_SPACING, EditorStyle.MAX_LETTER_SPACING)
        }
    }

    suspend fun stepTextAlign() {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_TEXT_ALIGN] = parseTextAlign(prefs[KEY_TEXT_ALIGN]).next().name
        }
    }

    suspend fun stepIndentChars(delta: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_INDENT_CHARS] ?: EditorStyle.DEFAULT_INDENT_CHARS
            prefs[KEY_INDENT_CHARS] = (current + delta)
                .coerceIn(EditorStyle.MIN_INDENT_CHARS, EditorStyle.MAX_INDENT_CHARS)
        }
    }

    suspend fun setParagraphGapEnabled(enabled: Boolean) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_PARAGRAPH_GAP_ENABLED] = enabled
        }
    }

    suspend fun stepParagraphGap(delta: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_PARAGRAPH_GAP_SP] ?: EditorStyle.DEFAULT_PARAGRAPH_GAP_SP
            prefs[KEY_PARAGRAPH_GAP_SP] = (current + delta)
                .coerceIn(EditorStyle.MIN_PARAGRAPH_GAP_SP, EditorStyle.MAX_PARAGRAPH_GAP_SP)
        }
    }

    suspend fun stepHorizontalPadding(delta: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_HORIZONTAL_PADDING] ?: EditorStyle.DEFAULT_HORIZONTAL_PADDING
            prefs[KEY_HORIZONTAL_PADDING] = (current + delta)
                .coerceIn(EditorStyle.MIN_HORIZONTAL_PADDING, EditorStyle.MAX_HORIZONTAL_PADDING)
        }
    }

    suspend fun stepBottomPadding(delta: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_BOTTOM_PADDING] ?: EditorStyle.DEFAULT_BOTTOM_PADDING
            prefs[KEY_BOTTOM_PADDING] = (current + delta)
                .coerceIn(EditorStyle.MIN_BOTTOM_PADDING, EditorStyle.MAX_BOTTOM_PADDING)
        }
    }

    suspend fun stepTextColor() {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_TEXT_COLOR] = parseTextColor(prefs[KEY_TEXT_COLOR]).next().name
        }
    }

    suspend fun setDialogueHighlight(enabled: Boolean) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_DIALOGUE_HIGHLIGHT] = enabled
        }
    }

    /** 直接选中某个正文字色档位，Custom 档位由 [setTextCustomColor] 负责取色值。 */
    suspend fun setTextColor(color: EditorTextColor) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_TEXT_COLOR] = color.name
        }
    }

    suspend fun stepDialogueHighlightColor() {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_DIALOGUE_HIGHLIGHT_COLOR] = parseDialogueColor(prefs[KEY_DIALOGUE_HIGHLIGHT_COLOR]).next().name
        }
    }

    /** 直接选中某个预设对话色。 */
    suspend fun setDialogueHighlightColor(color: EditorDialogueColor) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_DIALOGUE_HIGHLIGHT_COLOR] = color.name
        }
    }

    /** 对话色改用自选色：记下色值并把档位切到自定义。 */
    suspend fun setDialogueCustomColor(argb: Int) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_DIALOGUE_HIGHLIGHT_COLOR_CUSTOM] = argb
            prefs[KEY_DIALOGUE_HIGHLIGHT_COLOR] = EditorDialogueColor.Custom.name
        }
    }

    /** 切换正文字体；字体文件被删除时由显示层回落默认字体。 */
    suspend fun setFontId(fontId: String) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_FONT_ID] = fontId
        }
    }

    suspend fun setChapterHeaderFontId(fontId: String) {
        context.editorDataStore.edit { prefs -> prefs[KEY_CHAPTER_HEADER_FONT_ID] = fontId }
    }

    suspend fun stepChapterHeaderFontSize(delta: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_CHAPTER_HEADER_FONT_SIZE] ?: EditorStyle.DEFAULT_CHAPTER_HEADER_FONT_SIZE
            prefs[KEY_CHAPTER_HEADER_FONT_SIZE] = (current + delta).coerceIn(
                EditorStyle.MIN_CHAPTER_HEADER_FONT_SIZE,
                EditorStyle.MAX_CHAPTER_HEADER_FONT_SIZE,
            )
        }
    }

    suspend fun setLineRuleStyle(style: EditorLineRuleStyle) {
        context.editorDataStore.edit { prefs -> prefs[KEY_LINE_RULE_STYLE] = style.name }
    }

    suspend fun setFocusMode(enabled: Boolean) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_FOCUS_MODE] = enabled
        }
    }

    suspend fun setChapterHeader(visible: Boolean) {
        context.editorDataStore.edit { prefs -> prefs[KEY_CHAPTER_HEADER] = visible }
    }

    suspend fun stepChapterHeaderColor() {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_CHAPTER_HEADER_COLOR] = parseTextColor(prefs[KEY_CHAPTER_HEADER_COLOR]).next().name
        }
    }

    /** 直接选中某个预设标题色。 */
    suspend fun setChapterHeaderColor(color: EditorTextColor) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_CHAPTER_HEADER_COLOR] = color.name
        }
    }

    /** 标题色改用自选色：记下色值并把档位切到自定义。 */
    suspend fun setChapterHeaderCustomColor(argb: Int) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_CHAPTER_HEADER_COLOR_CUSTOM] = argb
            prefs[KEY_CHAPTER_HEADER_COLOR] = EditorTextColor.Custom.name
        }
    }

    /** 正文字色改用自选色。 */
    suspend fun setTextCustomColor(argb: Int) {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_TEXT_COLOR_CUSTOM] = argb
            prefs[KEY_TEXT_COLOR] = EditorTextColor.Custom.name
        }
    }

    suspend fun setSentenceLead(enabled: Boolean) {
        context.editorDataStore.edit { prefs -> prefs[KEY_SENTENCE_LEAD] = enabled }
    }

    /** 句首强调是否用字重代替放大。 */
    suspend fun setSentenceLeadWeightOnly(enabled: Boolean) {
        context.editorDataStore.edit { prefs -> prefs[KEY_SENTENCE_LEAD_WEIGHT_ONLY] = enabled }
    }

    /** 进页排版预热开关，便于真机做开/关 A/B 对照。 */
    suspend fun setTextLayoutPrewarm(enabled: Boolean) {
        context.editorDataStore.edit { prefs -> prefs[KEY_TEXT_LAYOUT_PREWARM] = enabled }
    }

    suspend fun stepSentenceLeadScale(delta: Float) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_SENTENCE_LEAD_SCALE] ?: EditorStyle.DEFAULT_SENTENCE_LEAD_SCALE
            val rounded = Math.round((current + delta) * 100f) / 100f
            prefs[KEY_SENTENCE_LEAD_SCALE] = rounded.coerceIn(
                EditorStyle.MIN_SENTENCE_LEAD_SCALE,
                EditorStyle.MAX_SENTENCE_LEAD_SCALE,
            )
        }
    }

    suspend fun setLineRule(enabled: Boolean) {
        context.editorDataStore.edit { prefs -> prefs[KEY_LINE_RULE] = enabled }
    }

    suspend fun stepLineRulePercent(delta: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_LINE_RULE_PERCENT] ?: EditorStyle.DEFAULT_LINE_RULE_PERCENT
            prefs[KEY_LINE_RULE_PERCENT] = (current + delta).coerceIn(
                EditorStyle.MIN_LINE_RULE_PERCENT,
                EditorStyle.MAX_LINE_RULE_PERCENT,
            )
        }
    }

    suspend fun stepLineRuleColor() {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_LINE_RULE_COLOR] = parseLineRuleColor(prefs[KEY_LINE_RULE_COLOR]).next().name
        }
    }

    // ---- 输入内核 ----

    /** 开关换行智能缩进。 */
    suspend fun setSmartIndent(enabled: Boolean) {
        context.editorDataStore.edit { prefs -> prefs[KEY_INPUT_SMART_INDENT] = enabled }
    }

    /** 开关成对符号回车跳出。 */
    suspend fun setBracketEnterExit(enabled: Boolean) {
        context.editorDataStore.edit { prefs -> prefs[KEY_INPUT_BRACKET_EXIT] = enabled }
    }

    /** 按候选顺序循环切换自动缩进单位。 */
    suspend fun stepIndentUnit() {
        context.editorDataStore.edit { prefs ->
            val current = prefs[KEY_INPUT_INDENT_UNIT]
                ?: EditorInputSettings.INDENT_UNITS.indexOf(EditorInputSettings.DEFAULT_INDENT_UNIT)
            val next = (current + 1) % EditorInputSettings.INDENT_UNITS.size
            prefs[KEY_INPUT_INDENT_UNIT] = next
        }
    }

    /** 显示或隐藏正文下方的插入符号栏。 */
    suspend fun setSymbolBarVisible(visible: Boolean) {
        context.editorDataStore.edit { prefs -> prefs[KEY_SYMBOL_BAR] = visible }
    }

    /** 增加或移除快捷功能栏里的一项，立即持久化。 */
    suspend fun setQuickActionEnabled(action: EditorQuickAction, enabled: Boolean) {
        context.editorDataStore.edit { prefs ->
            val current = EditorQuickAction.parse(prefs[KEY_QUICK_ACTIONS])
            // 新加的功能排在末尾，顺序完全按用户自己排的来，不再按枚举重排
            val next = if (enabled) {
                (current + action).distinctBy { it.key }
            } else {
                current.filterNot { it == action }
            }
            prefs[KEY_QUICK_ACTIONS] = EditorQuickAction.encode(next)
        }
    }

    /**
     * 在快捷功能栏里前后移动一项。
     *
     * [delta] 为 -1 表示往左挪一格、1 表示往右挪一格，越界时保持原样。
     */
    suspend fun moveQuickAction(action: EditorQuickAction, delta: Int) {
        context.editorDataStore.edit { prefs ->
            val current = EditorQuickAction.parse(prefs[KEY_QUICK_ACTIONS])
            val from = current.indexOf(action)
            if (from < 0) return@edit
            val to = (from + delta).coerceIn(0, current.lastIndex)
            if (to == from) return@edit
            val next = current.toMutableList()
            next.removeAt(from)
            next.add(to, action)
            prefs[KEY_QUICK_ACTIONS] = EditorQuickAction.encode(next)
        }
    }

    suspend fun reset() {
        context.editorDataStore.edit { prefs ->
            prefs[KEY_FONT_SIZE] = EditorStyle.DEFAULT_FONT_SIZE
            prefs[KEY_LINE_HEIGHT] = EditorStyle.DEFAULT_LINE_HEIGHT
            prefs[KEY_LETTER_SPACING] = EditorStyle.DEFAULT_LETTER_SPACING
            prefs[KEY_TEXT_ALIGN] = EditorStyle.DEFAULT_TEXT_ALIGN.name
            prefs[KEY_INDENT_CHARS] = EditorStyle.DEFAULT_INDENT_CHARS
            prefs[KEY_PARAGRAPH_GAP_ENABLED] = EditorStyle.DEFAULT_PARAGRAPH_GAP_ENABLED
            prefs[KEY_PARAGRAPH_GAP_SP] = EditorStyle.DEFAULT_PARAGRAPH_GAP_SP
            prefs[KEY_HORIZONTAL_PADDING] = EditorStyle.DEFAULT_HORIZONTAL_PADDING
            prefs[KEY_BOTTOM_PADDING] = EditorStyle.DEFAULT_BOTTOM_PADDING
            prefs[KEY_TEXT_COLOR] = EditorStyle.DEFAULT_TEXT_COLOR.name
            prefs[KEY_DIALOGUE_HIGHLIGHT] = EditorStyle.DEFAULT_DIALOGUE_HIGHLIGHT_ENABLED; prefs[KEY_DIALOGUE_HIGHLIGHT_COLOR] = EditorStyle.DEFAULT_DIALOGUE_HIGHLIGHT_COLOR.name; prefs[KEY_FONT_ID] = EditorStyle.DEFAULT_FONT_ID
            prefs[KEY_FOCUS_MODE] = EditorStyle.DEFAULT_FOCUS_MODE_ENABLED
            prefs[KEY_CHAPTER_HEADER] = EditorStyle.DEFAULT_CHAPTER_HEADER_VISIBLE
            prefs[KEY_CHAPTER_HEADER_COLOR] = EditorStyle.DEFAULT_CHAPTER_HEADER_COLOR.name
            prefs[KEY_CHAPTER_HEADER_FONT_ID] = EditorStyle.DEFAULT_CHAPTER_HEADER_FONT_ID
            prefs[KEY_CHAPTER_HEADER_FONT_SIZE] = EditorStyle.DEFAULT_CHAPTER_HEADER_FONT_SIZE
            prefs[KEY_LINE_RULE_STYLE] = EditorStyle.DEFAULT_LINE_RULE_STYLE.name
            prefs[KEY_SENTENCE_LEAD] = EditorStyle.DEFAULT_SENTENCE_LEAD_ENABLED
            prefs[KEY_SENTENCE_LEAD_SCALE] = EditorStyle.DEFAULT_SENTENCE_LEAD_SCALE
            prefs[KEY_SENTENCE_LEAD_WEIGHT_ONLY] = EditorStyle.DEFAULT_SENTENCE_LEAD_WEIGHT_ONLY
            prefs[KEY_TEXT_LAYOUT_PREWARM] = EditorStyle.DEFAULT_TEXT_LAYOUT_PREWARM_ENABLED
            prefs[KEY_LINE_RULE] = EditorStyle.DEFAULT_LINE_RULE_ENABLED
            prefs[KEY_LINE_RULE_PERCENT] = EditorStyle.DEFAULT_LINE_RULE_PERCENT
            prefs[KEY_LINE_RULE_COLOR] = EditorStyle.DEFAULT_LINE_RULE_COLOR.name
            prefs[KEY_INPUT_SMART_INDENT] = EditorInputSettings.DEFAULT_SMART_INDENT_ENABLED
            prefs[KEY_INPUT_BRACKET_EXIT] = EditorInputSettings.DEFAULT_BRACKET_ENTER_EXIT_ENABLED
            prefs[KEY_INPUT_INDENT_UNIT] =
                EditorInputSettings.INDENT_UNITS.indexOf(EditorInputSettings.DEFAULT_INDENT_UNIT)
            prefs[KEY_SYMBOL_BAR] = EditorInputSettings.DEFAULT_SYMBOL_BAR_VISIBLE
            prefs.remove(KEY_QUICK_ACTIONS)
        }
    }

    private fun parseTextAlign(raw: String?): EditorTextAlign =
        EditorTextAlign.values().firstOrNull { it.name == raw } ?: EditorStyle.DEFAULT_TEXT_ALIGN

    private fun parseDialogueColor(raw: String?): EditorDialogueColor =
        EditorDialogueColor.entries.firstOrNull { it.name == raw } ?: EditorStyle.DEFAULT_DIALOGUE_HIGHLIGHT_COLOR

    private fun parseTextColor(raw: String?): EditorTextColor =
        EditorTextColor.values().firstOrNull { it.name == raw } ?: EditorStyle.DEFAULT_TEXT_COLOR

    private fun parseLineRuleColor(raw: String?): EditorLineRuleColor =
        EditorLineRuleColor.values().firstOrNull { it.name == raw } ?: EditorStyle.DEFAULT_LINE_RULE_COLOR

    /** 按下标取缩进单位，越界回落到默认值。 */
    private fun indentUnitOf(raw: Int?): String {
        val units = EditorInputSettings.INDENT_UNITS
        val index = raw ?: units.indexOf(EditorInputSettings.DEFAULT_INDENT_UNIT)
        if (index !in units.indices) return EditorInputSettings.DEFAULT_INDENT_UNIT
        return units[index]
    }
}

private fun parseLineRuleStyle(raw: String?): EditorLineRuleStyle =
    EditorLineRuleStyle.entries.firstOrNull { it.name == raw } ?: EditorStyle.DEFAULT_LINE_RULE_STYLE
