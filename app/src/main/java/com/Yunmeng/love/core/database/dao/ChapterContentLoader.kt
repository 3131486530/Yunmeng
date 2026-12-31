package com.Yunmeng.love.core.database.dao

/**
 * 正文分段读取。
 *
 * SQLite 的 CursorWindow 上限约 2MB，单行超过就会抛 SQLiteBlobTooBigException，
 * 所以正文一律按块 substr 拼接，绝不一次 SELECT 整段出来。
 */
private const val CHAPTER_CONTENT_CHUNK = 128 * 1024

/** 块化正文按页读，一块几千字，整章拼回也不会让单行超限。 */
private const val CHAPTER_BLOCK_PAGE = 200

suspend fun ChapterDao.readChapterContent(chapterId: Long): String {
    // 正文以块表为准：切过块的章节必须按块拼，否则会读到 content 列里过期的旧快照
    if (blockCount(chapterId) > 0) return readBlockContent(chapterId)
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

/** 按顺序键把块拼回整章正文。 */
suspend fun ChapterDao.readBlockContent(chapterId: Long): String {
    val out = StringBuilder()
    var after = Long.MIN_VALUE
    while (true) {
        val page = blocksAfter(chapterId, after, CHAPTER_BLOCK_PAGE)
        if (page.isEmpty()) break
        page.forEach { out.append(it.text) }
        after = page[page.lastIndex].pos
    }
    return out.toString()
}

/** 只取正文开头若干字符，用于搜索片段，不把整章读出来。 */
suspend fun ChapterDao.chapterContentHead(chapterId: Long, maxChars: Int): String {
    if (maxChars <= 0) return ""
    if (blockCount(chapterId) > 0) {
        val out = StringBuilder(maxChars)
        var after = Long.MIN_VALUE
        while (out.length < maxChars) {
            val page = blocksAfter(chapterId, after, CHAPTER_BLOCK_PAGE)
            if (page.isEmpty()) break
            for (block in page) {
                val room = maxChars - out.length
                if (room <= 0) break
                out.append(if (block.text.length <= room) block.text else block.text.substring(0, room))
            }
            after = page[page.lastIndex].pos
        }
        return out.toString()
    }
    return contentChunk(chapterId, 1, maxChars) ?: ""
}
