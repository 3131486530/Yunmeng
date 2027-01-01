package com.Yunmeng.love.core.editor

/**
 * 输入内核偏好：智能缩进、成对符号回车跳出、符号栏显隐。
 *
 * 这些规则全部在 Compose 的 InputTransformation 阶段生效，
 * 直接改写 TextFieldBuffer 与选区，不经过字符串重建，
 * 因此撤销粒度、光标位置与输入法行为仍由框架原生逻辑托管。
 */
data class EditorInputSettings(
    /**
     * 段落首行是否自动缩进。
     *
     * 缩进不在正文里写字：由 [EditorDisplayTransformation] 在渲染结果中插入全角空格，
     * 因此退格删不掉、字数统计也不算，切换设置立即还原。
     */
    val smartIndentEnabled: Boolean = DEFAULT_SMART_INDENT_ENABLED,
    /** 每个段落首行的缩进宽度，按该字符串的字符数折算成全角空格。 */
    val indentUnit: String = DEFAULT_INDENT_UNIT,
    /**
     * 排版面板的首行缩进是否已在显示层生效。
     *
     * 兼容旧调用保留；当前所有首行缩进都由 [EditorDisplayTransformation] 渲染，输入层不写空白。
     */
    val displayFirstLineIndent: Boolean = DEFAULT_DISPLAY_FIRST_LINE_INDENT,
    /** 在成对符号之间换行时，直接跳出到闭合符号之后另起一行。 */
    val bracketEnterExitEnabled: Boolean = DEFAULT_BRACKET_ENTER_EXIT_ENABLED,
    /** 正文下方是否常驻符号栏。 */
    val symbolBarVisible: Boolean = DEFAULT_SYMBOL_BAR_VISIBLE,
    /**
     * 段落开头按退格时并回上一段末尾。
     *
     * 自动空一行与段首缩进都是显示层插入的，正文里没有对应字符，
     * 退格时必须由输入层把上一段末尾的换行（含手打的空行）一并吃掉，
     * 否则删一下只会掉一行空白、光标仍停在空行上。
     */
    val paragraphStartBackspaceEnabled: Boolean = DEFAULT_PARAGRAPH_START_BACKSPACE_ENABLED,
    /**
     * 是否隐藏手机状态栏（时间、网络、Wi-Fi、电量等系统图标）。
     *
     * 改的是窗口这一层的系统栏可见性，作用范围是整个应用：书架、阅读、写稿各页一致，
     * 不随页面进出反复显隐。开关入口仍在编辑器的「更多」面板里，由根组合统一执行。
     */
    val hideSystemStatusBar: Boolean = DEFAULT_HIDE_SYSTEM_STATUS_BAR,
) {
    /** 当前缩进单位是否为空，为空表示关闭自动首行缩进。 */
    val hasIndentUnit: Boolean get() = indentUnit.isNotEmpty()

    companion object {
        const val DEFAULT_SMART_INDENT_ENABLED = true
        const val DEFAULT_BRACKET_ENTER_EXIT_ENABLED = true
        const val DEFAULT_DISPLAY_FIRST_LINE_INDENT = false
        const val DEFAULT_SYMBOL_BAR_VISIBLE = true
        const val DEFAULT_PARAGRAPH_START_BACKSPACE_ENABLED = true
        const val DEFAULT_HIDE_SYSTEM_STATUS_BAR = true

        /** 中文写作的首行缩进习惯是两个全角空格。 */
        const val DEFAULT_INDENT_UNIT = "\u3000\u3000"

        /** 缩进单位候选，界面上按顺序循环切换。 */
        val INDENT_UNITS: List<String> = listOf("", "\u3000", "\u3000\u3000", "  ", "    ", "\t")

        /** 参与缩进计算的空白字符，含全角空格。 */
        val INDENT_CHARS: Set<Char> = setOf(' ', '\t', '\u3000', '\u00a0')

        /** 成对符号映射，键为开符号，值为闭符号。 */
        val BRACKET_PAIRS: Map<Char, Char> = mapOf(
            '（' to '）',
            '「' to '」',
            '『' to '』',
            '“' to '”',
            '‘' to '’',
            '【' to '】',
            '《' to '》',
            '〈' to '〉',
            '〔' to '〕',
            '［' to '］',
            '(' to ')',
            '[' to ']',
            '{' to '}',
        )
    }
}

