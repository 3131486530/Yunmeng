package com.Yunmeng.love.core.text

/**
 * 新建章节的默认标题规则。
 *
 * 创作台与章节编辑器都要新建章节，规则只能有一份：
 * 取现有标题里「第 N 章」的最大序号加一，末尾补一个全角空格方便直接接着写章节名。
 */
object ChapterTitleRule {

    private val PATTERN = Regex("第\\s*(\\d+)\\s*章")

    fun nextTitle(existingTitles: List<String>): String {
        val maxIndex = existingTitles
            .mapNotNull { title -> PATTERN.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull() }
            .maxOrNull()
        return "第" + ((maxIndex ?: 0) + 1) + "章\u3000"
    }
}
