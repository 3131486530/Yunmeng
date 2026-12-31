package com.Yunmeng.love.core.editor

/** 一处查找命中，区间为半开区间 [start, end)。 */
data class FindMatch(val start: Int, val end: Int)

/** 查找结果；命中数超过上限时 [truncated] 为 true。 */
data class FindMatches(
    val matches: List<FindMatch>,
    val truncated: Boolean,
) {
    val count: Int get() = matches.size

    companion object {
        val Empty = FindMatches(emptyList(), false)
    }
}

/**
 * 查找替换引擎：纯子串匹配，不解释正则元字符，避免用户输入「.」「*」时行为突变。
 * 单次查找命中数设上限，防止单字关键词在长篇正文里撑爆匹配表与内存。
 */
object FindReplaceEngine {

    const val MAX_MATCHES = 20_000

    fun findAll(
        text: CharSequence,
        query: String,
        caseSensitive: Boolean = true,
    ): FindMatches {
        if (query.isEmpty() || query.length > text.length) return FindMatches.Empty
        val queryLength = query.length
        val limit = text.length - queryLength
        val matches = ArrayList<FindMatch>()
        var index = 0
        var truncated = false
        while (index <= limit) {
            if (text.regionMatches(index, query, 0, queryLength, caseSensitive)) {
                matches += FindMatch(index, index + queryLength)
                if (matches.size >= MAX_MATCHES) {
                    truncated = index + queryLength < text.length
                    break
                }
                index += queryLength
            } else {
                index++
            }
        }
        return FindMatches(matches, truncated)
    }

    /**
     * 在一段正文里查找，命中坐标加上 [base] 平移。
     *
     * 供分片检索用：片与片之间留出 `query.length - 1` 的重叠区，跨片的命中不会漏；
     * 片内命中数同样受 [limit] 约束，避免单字关键词在某一小片里就把匹配表撑爆。
     */
    fun findInChunk(
        text: CharSequence,
        query: String,
        caseSensitive: Boolean,
        base: Int,
        limit: Int = MAX_MATCHES,
    ): List<FindMatch> {
        if (query.isEmpty() || query.length > text.length) return emptyList()
        val queryLength = query.length
        val last = text.length - queryLength
        val matches = ArrayList<FindMatch>()
        var index = 0
        while (index <= last) {
            if (text.regionMatches(index, query, 0, queryLength, caseSensitive)) {
                matches += FindMatch(base + index, base + index + queryLength)
                if (matches.size >= limit) break
                index += queryLength
            } else {
                index++
            }
        }
        return matches
    }

    /** 全部替换，返回替换后的正文；无命中时返回 null，交给调用方保持原状。 */
    fun replaceAll(
        text: CharSequence,
        query: String,
        replacement: String,
        caseSensitive: Boolean = true,
        matches: FindMatches? = null,
    ): String? {
        val hits = matches ?: findAll(text, query, caseSensitive)
        if (hits.matches.isEmpty()) return null
        val builder = StringBuilder(text.length + hits.count * replacement.length)
        var cursor = 0
        for (match in hits.matches) {
            if (match.start > cursor) builder.append(text, cursor, match.start)
            builder.append(replacement)
            cursor = match.end
        }
        if (cursor < text.length) builder.append(text, cursor, text.length)
        return builder.toString()
    }

    /** 替换当前一处命中，返回替换后的正文与新选区位置。 */
    fun replaceOne(
        text: CharSequence,
        match: FindMatch,
        replacement: String,
    ): Pair<String, Int> {
        val builder = StringBuilder(text.length + replacement.length)
        builder.append(text, 0, match.start)
        builder.append(replacement)
        builder.append(text, match.end, text.length)
        return builder.toString() to (match.start + replacement.length)
    }

    /**
     * 找出距离给定光标最近的下一个命中，用于「下一个」导航。
     * 光标已经停在命中上时返回其后的那一处。
     */
    fun nextAfter(matches: List<FindMatch>, caret: Int, includeCurrent: Boolean = false): FindMatch? {
        if (matches.isEmpty()) return null
        if (includeCurrent) {
            matches.firstOrNull { it.start <= caret && caret <= it.end }?.let { return it }
        }
        matches.firstOrNull { it.start >= caret }?.let { return it }
        if (matches.isNotEmpty()) {
            matches.firstOrNull { it.end >= caret }?.let { return it }
        }
        return matches.first()
    }

    /** 找出光标之前最近的一处命中，用于「上一个」导航。 */
    fun previousBefore(matches: List<FindMatch>, caret: Int): FindMatch? {
        if (matches.isEmpty()) return null
        return matches.lastOrNull { it.end < caret } ?: matches.last()
    }
}

