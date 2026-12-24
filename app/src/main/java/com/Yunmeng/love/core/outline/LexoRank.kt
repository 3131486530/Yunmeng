package com.Yunmeng.love.core.outline

/**
 * 大纲排序键生成器（LexoRank）。
 *
 * 键是 base62 字符串，字符集与 ASCII 升序完全一致
 * （`0-9` < `A-Z` < `a-z`），所以 SQLite 的二进制比较、Kotlin 的字符串比较
 * 与这里的生成逻辑是同一套顺序，不需要额外的 collate。
 *
 * 生成规则：在两键之间按位取中；相邻位的差不足以取中时，沿用下界当前位并向后一位继续，
 * 因此任意两键之间总能再插一个键，无需重排已有行。
 *
 * 不变式：生成的键末尾不会是 `0`（最小位）。这是能在任意两键之间插值的前提——
 * 一旦出现以 `0` 结尾的键，它的下一个键下方就没有可插的空位了。
 */
object LexoRank {

    private const val DIGITS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"

    private const val BASE = 62

    /** 空区间的中位键，用作一棵树里第一个节点的排序键。 */
    val MIDDLE: String = DIGITS[BASE / 2].toString()

    /**
     * 生成一个严格落在 [prev] 与 [next] 之间的键。
     *
     * @param prev 前一节点的键，null 或空串表示这是首位
     * @param next 后一节点的键，null 或空串表示这是末位
     */
    fun between(prev: String?, next: String?): String {
        val low = prev.orEmpty()
        val high = next.orEmpty()
        if (low.isEmpty() && high.isEmpty()) return MIDDLE
        val builder = StringBuilder()
        var index = 0
        while (true) {
            val lowDigit = low.digitAt(index, 0)
            val highDigit = high.digitAt(index, BASE)
            if (highDigit - lowDigit > 1) {
                builder.append(DIGITS[(lowDigit + highDigit) / 2])
                return builder.toString()
            }
            builder.append(DIGITS[lowDigit])
            index++
            // 键长度上限保护：正常使用下不会触发，防御异常数据导致的死循环。
            if (index > 256) return builder.append(DIGITS[BASE / 2]).toString()
        }
    }

    /** 追加到末尾。 */
    fun after(prev: String?): String = between(prev, null)

    /** 插到最前。 */
    fun before(next: String?): String = between(null, next)

    private fun String.digitAt(index: Int, fallback: Int): Int =
        if (index < length) DIGITS.indexOf(this[index]).takeIf { it >= 0 } ?: fallback else fallback
}

