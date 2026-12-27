package com.Yunmeng.love.core.database.dao

/**
 * 正文分段读取。
 *
 * SQLite 的 CursorWindow 上限约 2MB，单行超过就会抛 SQLiteBlobTooBigException，
 * 所以正文一律按块 substr 拼接，绝不一次 SELECT 整段出来。
 */
private const val CHAPTER_CONTENT_CHUNK = 128 * 1024

/** 一次能安全读出的最大正文长度，超过就认定为大章节。 */
const val OVERSIZED_CHAPTER_THRESHOLD = 1_000_000

suspend fun ChapterDao.readChapterContent(chapterId: Long): String {
    val total = contentLength(chapterId) ?: return ""
    if (total <= 0) return ""
    val out = StringBuilder(total)
    var start = 1
    while (start <= total) {
        val chunk = contentChunk(chapterId, start, CHAPTER_CONTENT_CHUNK) ?: break
        out.append(chunk)
        start += CHAPTER_CONTENT_CHUNK
    }
    return out.toString()
}

/** 只取正文开头若干字符，用于搜索片段，不把整章读出来。 */
suspend fun ChapterDao.chapterContentHead(chapterId: Long, maxChars: Int): String =
    contentChunk(chapterId, 1, maxChars) ?: ""
