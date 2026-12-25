package com.Yunmeng.love.core.editor

/**
 * 编辑器快捷功能栏可摆放的功能。
 *
 * 全部映射到编辑器与作品层级已有的能力，不新增独立入口；
 * [key] 是写进 DataStore 的稳定标识，改枚举名不影响用户已保存的配置。
 */
enum class EditorQuickAction(val key: String) {
    NameGen("name_gen"),
    Reader("reader"),
    Outline("outline"),
    Graph("graph"),
    NewChapter("new_chapter"),
    CopyAll("copy_all"),
    Undo("undo"),
    Redo("redo"),
    Find("find"),
    Style("style"),
    SymbolBar("symbol_bar"),
    LineSelect("line_select"),
    LineDelete("line_delete"),
    LineMoveUp("line_move_up"),
    LineMoveDown("line_move_down"),
    FormatParagraph("format_paragraph"),
    ;

    companion object {
        /** 未配置时的默认组合：覆盖取名、阅读、大纲、白板、新建章节、复制全文。 */
        val DEFAULT_ORDER: List<EditorQuickAction> =
            listOf(NameGen, Reader, Outline, Graph, NewChapter, CopyAll)

        fun fromKey(key: String): EditorQuickAction? = EditorQuickAction.entries.firstOrNull { it.key == key }

        /**
         * 解析持久化字符串：null 表示用户从未配置过，走默认组合；空串表示用户全部关闭。
         *
         * 顺序严格按存储顺序还原，用户在配置面板里怎么排、功能栏就怎么显示，
         * 不再按枚举声明顺序重排。
         */
        fun parse(raw: String?): List<EditorQuickAction> {
            if (raw == null) return DEFAULT_ORDER
            if (raw.isBlank()) return emptyList()
            val result = ArrayList<EditorQuickAction>()
            raw.split(',').forEach { key ->
                val action = fromKey(key.trim()) ?: return@forEach
                if (!result.contains(action)) result += action
            }
            return result
        }

        fun encode(actions: List<EditorQuickAction>): String = actions.joinToString(",") { it.key }
    }
}
