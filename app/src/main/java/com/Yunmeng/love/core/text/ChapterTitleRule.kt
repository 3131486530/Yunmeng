package com.Yunmeng.love.core.text

/**
 * 新建章节的默认标题规则。
 *
 * 创作台与章节编辑器都要新建章节，规则只能有一份：
 * 取现有标题里「第 N 章」的最大序号加一，末尾补一个普通英文空格，方便直接接着写章节名。
 *
 * 序号同时认阿拉伯数字与中文数字：已有章节写成「第十二章」时，新章节接着写成
 * 「第十三章」而不是永远回到「第1章」；两种写法混用时一律按阿拉伯数字续号。
 */
object ChapterTitleRule {

    /** 标题末尾的占位空格：普通英文空格，不再用全角空格。 */
    const val SEPARATOR: String = " "

    private val ARABIC_PATTERN = Regex("第\\s*(\\d+)\\s*章")

    private val CHINESE_PATTERN = Regex("第\\s*([零〇一二三四五六七八九十百两]+)\\s*章")

    /** 中文数字字符到数值的映射，用于解析已有标题。 */
    private val CHINESE_DIGITS: Map<Char, Int> = mapOf(
        '零' to 0,
        '〇' to 0,
        '一' to 1,
        '二' to 2,
        '两' to 2,
        '三' to 3,
        '四' to 4,
        '五' to 5,
        '六' to 6,
        '七' to 7,
        '八' to 8,
        '九' to 9,
    )

    private val DIGITS_TEXT: List<String> =
        listOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")

    fun nextTitle(existingTitles: List<String>): String {
        val arabicIndexes = ArrayList<Int>()
        val chineseIndexes = ArrayList<Int>()
        existingTitles.forEach { title ->
            ARABIC_PATTERN.find(title)
                ?.groupValues
                ?.getOrNull(1)
                ?.toIntOrNull()
                ?.let { arabicIndexes += it }
            CHINESE_PATTERN.find(title)
                ?.groupValues
                ?.getOrNull(1)
                ?.let { raw -> parseChineseNumber(raw)?.let { chineseIndexes += it } }
        }
        // 只有全部标题都用中文数字时，续号才继续用中文数字，字数风格保持与全文一致
        val useChineseNumerals = arabicIndexes.isEmpty() && chineseIndexes.isNotEmpty()
        val maxIndex = (arabicIndexes + chineseIndexes).maxOrNull() ?: 0
        val nextIndex = maxIndex + 1
        val numeral = if (useChineseNumerals) chineseNumberOf(nextIndex) ?: nextIndex.toString() else nextIndex.toString()
        return "第" + numeral + "章" + SEPARATOR
    }

    /** 解析「十二」「二十三」「一百零五」这类中文数字，超出千位返回 null。 */
    private fun parseChineseNumber(raw: String): Int? {
        if (raw.isEmpty()) return null
        var total = 0
        var pending = 0
        var parsed = false
        for (char in raw) {
            val unit = when (char) {
                '十' -> 10
                '百' -> 100
                else -> 0
            }
            if (unit != 0) {
                total += (if (pending == 0) 1 else pending) * unit
                pending = 0
                parsed = true
                continue
            }
            val digit = CHINESE_DIGITS[char] ?: return null
            pending = digit
            parsed = true
        }
        if (!parsed) return null
        return total + pending
    }

    /** 把序号写成中文数字，超过 999 交给阿拉伯数字。 */
    private fun chineseNumberOf(value: Int): String? {
        if (value <= 0 || value > 999) return null
        if (value < 10) return DIGITS_TEXT[value]
        if (value < 20) {
            val ones = value % 10
            return "十" + if (ones == 0) "" else DIGITS_TEXT[ones]
        }
        if (value < 100) {
            val tens = value / 10
            val ones = value % 10
            return DIGITS_TEXT[tens] + "十" + if (ones == 0) "" else DIGITS_TEXT[ones]
        }
        val hundreds = value / 100
        val rest = value % 100
        val head = DIGITS_TEXT[hundreds] + "百"
        return when {
            rest == 0 -> head
            rest < 10 -> head + "零" + DIGITS_TEXT[rest]
            else -> {
                val tens = rest / 10
                val ones = rest % 10
                head + DIGITS_TEXT[tens] + "十" + if (ones == 0) "" else DIGITS_TEXT[ones]
            }
        }
    }
}
