package com.Yunmeng.love.core.editor

/**
 * 插入符号栏里的一个符号。
 *
 * [close] 为空表示单符号（逗号、句号、省略号一类）；
 * 不为空表示成对符号，插入后光标落在两个符号中间，选中有文本时直接包裹选区。
 */
data class EditorSymbol(
    val label: String,
    val open: String,
    val close: String = "",
) {
    /** 是否成对符号。 */
    val paired: Boolean get() = close.isNotEmpty()

    /** 完整插入文本。 */
    val text: String get() = open + close
}

/** 一次符号插入的结果：新文本片段与替换后的选区。 */
data class SymbolInsertion(
    /** 需要写入的文本。 */
    val text: String,
    /** 写入后选区起点。 */
    val selectionStart: Int,
    /** 写入后选区终点。 */
    val selectionEnd: Int,
)

/** 插入符号栏的符号集合，按中文标点、成对符号、写作符号三组排列。 */
object EditorSymbols {

    /** 常用中文标点。 */
    val punctuation: List<EditorSymbol> = listOf(
        EditorSymbol(label = "，", open = "，"),
        EditorSymbol(label = "。", open = "。"),
        EditorSymbol(label = "、", open = "、"),
        EditorSymbol(label = "？", open = "？"),
        EditorSymbol(label = "！", open = "！"),
        EditorSymbol(label = "；", open = "；"),
        EditorSymbol(label = "：", open = "："),
        EditorSymbol(label = "…", open = "……"),
        EditorSymbol(label = "—", open = "——"),
        EditorSymbol(label = "·", open = "·"),
    )

    /** 成对符号，点一下直接成对出现。 */
    val brackets: List<EditorSymbol> = listOf(
        EditorSymbol(label = "“”", open = "“", close = "”"),
        EditorSymbol(label = "‘’", open = "‘", close = "’"),
        EditorSymbol(label = "「」", open = "「", close = "」"),
        EditorSymbol(label = "『』", open = "『", close = "』"),
        EditorSymbol(label = "（）", open = "（", close = "）"),
        EditorSymbol(label = "【】", open = "【", close = "】"),
        EditorSymbol(label = "《》", open = "《", close = "》"),
        EditorSymbol(label = "〈〉", open = "〈", close = "〉"),
        EditorSymbol(label = "〔〕", open = "〔", close = "〕"),
    )

    /** 写作辅助符号。 */
    val writing: List<EditorSymbol> = listOf(
        EditorSymbol(label = "～", open = "～"),
        EditorSymbol(label = "※", open = "※"),
        EditorSymbol(label = "★", open = "★"),
        EditorSymbol(label = "☆", open = "☆"),
        EditorSymbol(label = "○", open = "○"),
        EditorSymbol(label = "●", open = "●"),
        EditorSymbol(label = "△", open = "△"),
        EditorSymbol(label = "▲", open = "▲"),
        EditorSymbol(label = "◆", open = "◆"),
        EditorSymbol(label = "◇", open = "◇"),
    )

    /** 符号栏展示顺序。 */
    val all: List<EditorSymbol> = punctuation + brackets + writing

    /**
     * 计算把符号写入 [source] 的结果。
     *
     * 成对符号在有选区时包裹选区内容并保持选区；无选区时插入一对符号并把光标放在中间。
     * 单符号直接替换选区，光标落在插入文本之后。
     */
    fun insertionFor(
        symbol: EditorSymbol,
        source: CharSequence,
        selectionStart: Int,
        selectionEnd: Int,
    ): SymbolInsertion {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, source.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, source.length)
        if (!symbol.paired) {
            return SymbolInsertion(
                text = symbol.open,
                selectionStart = start + symbol.open.length,
                selectionEnd = start + symbol.open.length,
            )
        }
        if (start != end) {
            // 包裹选区，选区仍覆盖原有文字，方便连续操作
            val wrapped = symbol.open + source.subSequence(start, end) + symbol.close
            return SymbolInsertion(
                text = wrapped,
                selectionStart = start + symbol.open.length,
                selectionEnd = start + symbol.open.length + (end - start),
            )
        }
        return SymbolInsertion(
            text = symbol.text,
            selectionStart = start + symbol.open.length,
            selectionEnd = start + symbol.open.length,
        )
    }
}

