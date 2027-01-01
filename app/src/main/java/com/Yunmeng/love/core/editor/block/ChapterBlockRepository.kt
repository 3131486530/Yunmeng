package com.Yunmeng.love.core.editor.block

import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.readChapterContent
import com.Yunmeng.love.core.database.entity.ChapterBlockEntity

/** 每页读多少块：一块几千字，一页几十万字，分批读不会顶到游标窗口上限。 */
private const val BLOCK_PAGE = 200

/**
 * 章节块表读写。
 *
 * 打开一章时优先按块读；旧章节还没有块数据，就把 content 列整章读一次切片入库
 * （每章只发生一次）。此后正文以块表为准，content 列退回成导入导出的快照列。
 */
class ChapterBlockRepository(private val chapterDao: ChapterDao) {

    /** 装载一章的块模型。调用方从块模型直接读字数与块数，不再要一份整章字符串。 */
    suspend fun open(chapterId: Long, document: BlockDocument) {
        if (chapterDao.blockCount(chapterId) > 0) {
            val all = ArrayList<ChapterBlockEntity>()
            var after = Long.MIN_VALUE
            while (true) {
                val page = chapterDao.blocksAfter(chapterId, after, BLOCK_PAGE)
                if (page.isEmpty()) break
                all.addAll(page)
                after = page[page.lastIndex].pos
            }
            document.load(all)
            // 装载完不再顺手拼一份整章字符串：单章一千万字时这一步要拼出两千万字节的临时串，
            // 进页面就白付一次大对象分配与一次全量拷贝，而调用方从来不用它（字数、块数直接读块模型）
            return
        }
        // 首次打开：整章只读这一次，切块入库后再也不整章读
        val content = chapterDao.readChapterContent(chapterId)
        document.reset(content)
        if (content.isNotEmpty()) {
            val batch = document.takeBatch()
            persist(chapterId, batch)
            // 回填新块主键：不回填的话下次保存会把同一块再插一遍，撞上 (chapter_id, pos) 唯一索引
            document.applyBatch(batch)
        }
    }

    /**
     * 写一批改动：只写动过的块。
     *
     * 整章重写只在 [BlockBatch.fullReplace] 时发生（首次切片、整理段落、替换全部），
     * 常规输入一般只有一到两块，单次写库成本与章节总字数无关。
     */
    suspend fun persist(chapterId: Long, batch: BlockBatch) {
        val now = System.currentTimeMillis()
        if (batch.fullReplace) {
            chapterDao.deleteBlocks(chapterId)
        } else if (batch.deletedIds.isNotEmpty()) {
            chapterDao.deleteBlocksByIds(batch.deletedIds)
        }
        if (batch.writes.isEmpty()) return
        val fresh = batch.writes.filter { it.id == 0L }
        if (fresh.isNotEmpty()) {
            val ids = chapterDao.insertBlocks(
                fresh.map { write ->
                    ChapterBlockEntity(
                        chapterId = chapterId,
                        pos = write.block.pos,
                        text = write.text,
                        charCount = write.text.length,
                        wordCount = write.wordCount,
                        updatedAt = now,
                    )
                },
            )
            fresh.forEachIndexed { index, write -> write.assignedId = ids.getOrElse(index) { 0L } }
        }
        batch.writes.forEach { write ->
            if (write.id != 0L) {
                chapterDao.updateBlockText(write.id, write.text, write.text.length, write.wordCount, now)
            }
        }
    }
}
