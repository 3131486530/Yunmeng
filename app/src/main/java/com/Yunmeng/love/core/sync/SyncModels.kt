package com.Yunmeng.love.core.sync

import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.GeneratedNameEntity
import com.Yunmeng.love.core.database.entity.GraphEdgeEntity
import com.Yunmeng.love.core.database.entity.GraphNodeEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.core.database.entity.OutlineNodeEntity
import com.Yunmeng.love.core.database.entity.ReadProgressEntity
import com.Yunmeng.love.core.database.entity.WritingStatEntity
import kotlinx.serialization.Serializable

/**
 * 云端同步快照：整个本地库的一份完整副本，序列化为一个 JSON 文件放到 WebDAV。
 *
 * 同步以「作品」为原子单位：同一作品在两端各自变动时，按 [SyncNovel.touchedAt]
 * 整块取新，避免逐行合并把章节 id 拼错。
 */
@Serializable
data class SyncSnapshot(
    val schema: Int = SCHEMA_VERSION,
    val exportedAt: Long = 0L,
    val deviceName: String = "",
    val novels: List<SyncNovel> = emptyList(),
    val names: List<SyncNameRow> = emptyList(),
    val stats: List<SyncStatRow> = emptyList(),
) {
    companion object {
        const val SCHEMA_VERSION = 1
    }
}

/** 一个作品及其全部从属数据。 */
@Serializable
data class SyncNovel(
    val novel: SyncNovelRow,
    val touchedAt: Long,
    val chapters: List<SyncChapterRow> = emptyList(),
    val progress: SyncProgressRow? = null,
    val outlineNodes: List<SyncOutlineRow> = emptyList(),
    val graphNodes: List<SyncGraphNodeRow> = emptyList(),
    val graphEdges: List<SyncGraphEdgeRow> = emptyList(),
) {
    /** 跨设备识别同一作品的键：自增 id 与创建时间同时相同才算同一个。 */
    val identity: String get() = "${novel.id}@${novel.createdAt}"
}

@Serializable
data class SyncNovelRow(
    val id: Long,
    val title: String,
    val author: String = "",
    val coverUrl: String? = null,
    val summary: String = "",
    val wordCount: Int = 0,
    val chapterCount: Int = 0,
    val isPinned: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long = 0L,
)

@Serializable
data class SyncChapterRow(
    val id: Long,
    val novelId: Long,
    val title: String,
    val content: String = "",
    val position: Int = 0,
    val wordCount: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long = 0L,
)

@Serializable
data class SyncProgressRow(
    val chapterId: Long,
    val paragraphIndex: Int,
    val updatedAt: Long,
)

@Serializable
data class SyncOutlineRow(
    val id: Long,
    val parentId: Long? = null,
    val title: String,
    val summary: String = "",
    val rank: String,
    val chapterId: Long? = null,
    val collapsed: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class SyncGraphNodeRow(
    val id: Long,
    val title: String,
    val body: String = "",
    val x: Float,
    val y: Float,
    val colorIndex: Int = 0,
    val chapterId: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class SyncGraphEdgeRow(
    val id: Long,
    val fromNodeId: Long,
    val toNodeId: Long,
    val label: String = "",
    val createdAt: Long,
)

@Serializable
data class SyncNameRow(
    val name: String,
    val style: String,
    val favorite: Boolean = false,
    val createdAt: Long = 0L,
)

@Serializable
data class SyncStatRow(
    val dateKey: String,
    val wordsAdded: Int = 0,
    val minutes: Int = 0,
    val updatedAt: Long = 0L,
)

/* ---------------------------- 实体与快照行互转 ---------------------------- */

internal fun NovelEntity.toRow() = SyncNovelRow(
    id = id,
    title = title,
    author = author,
    coverUrl = coverUrl,
    summary = summary,
    wordCount = wordCount,
    chapterCount = chapterCount,
    isPinned = isPinned,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

internal fun SyncNovelRow.toEntity() = NovelEntity(
    id = id,
    title = title,
    author = author,
    coverUrl = coverUrl,
    summary = summary,
    wordCount = wordCount,
    chapterCount = chapterCount,
    isPinned = isPinned,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

internal fun ChapterEntity.toRow() = SyncChapterRow(
    id = id,
    novelId = novelId,
    title = title,
    content = content,
    position = position,
    wordCount = wordCount,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

internal fun SyncChapterRow.toEntity(novelId: Long, id: Long = this.id) = ChapterEntity(
    id = id,
    novelId = novelId,
    title = title,
    content = content,
    position = position,
    wordCount = wordCount,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

internal fun ReadProgressEntity.toRow() = SyncProgressRow(
    chapterId = chapterId,
    paragraphIndex = paragraphIndex,
    updatedAt = updatedAt,
)

internal fun SyncProgressRow.toEntity(novelId: Long, chapterId: Long) = ReadProgressEntity(
    novelId = novelId,
    chapterId = chapterId,
    paragraphIndex = paragraphIndex,
    updatedAt = updatedAt,
)

internal fun OutlineNodeEntity.toRow() = SyncOutlineRow(
    id = id,
    parentId = parentId,
    title = title,
    summary = summary,
    rank = rank,
    chapterId = chapterId,
    collapsed = collapsed,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun SyncOutlineRow.toEntity(
    novelId: Long,
    id: Long = this.id,
    parentId: Long? = this.parentId,
    chapterId: Long? = this.chapterId,
) = OutlineNodeEntity(
    id = id,
    novelId = novelId,
    parentId = parentId,
    title = title,
    summary = summary,
    rank = rank,
    chapterId = chapterId,
    collapsed = collapsed,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun GraphNodeEntity.toRow() = SyncGraphNodeRow(
    id = id,
    title = title,
    body = body,
    x = x,
    y = y,
    colorIndex = colorIndex,
    chapterId = chapterId,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun SyncGraphNodeRow.toEntity(
    novelId: Long,
    id: Long = this.id,
    chapterId: Long? = this.chapterId,
) = GraphNodeEntity(
    id = id,
    novelId = novelId,
    title = title,
    body = body,
    x = x,
    y = y,
    colorIndex = colorIndex,
    chapterId = chapterId,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun GraphEdgeEntity.toRow() = SyncGraphEdgeRow(
    id = id,
    fromNodeId = fromNodeId,
    toNodeId = toNodeId,
    label = label,
    createdAt = createdAt,
)

internal fun SyncGraphEdgeRow.toEntity(
    novelId: Long,
    id: Long = this.id,
    fromNodeId: Long = this.fromNodeId,
    toNodeId: Long = this.toNodeId,
) = GraphEdgeEntity(
    id = id,
    novelId = novelId,
    fromNodeId = fromNodeId,
    toNodeId = toNodeId,
    label = label,
    createdAt = createdAt,
)

internal fun GeneratedNameEntity.toRow() = SyncNameRow(
    name = name,
    style = style,
    favorite = favorite,
    createdAt = createdAt,
)

internal fun SyncNameRow.toEntity() = GeneratedNameEntity(
    id = 0L,
    name = name,
    style = style,
    favorite = favorite,
    createdAt = createdAt,
)

internal fun WritingStatEntity.toRow() = SyncStatRow(
    dateKey = dateKey,
    wordsAdded = wordsAdded,
    minutes = minutes,
    updatedAt = updatedAt,
)

internal fun SyncStatRow.toEntity() = WritingStatEntity(
    dateKey = dateKey,
    wordsAdded = wordsAdded,
    minutes = minutes,
    updatedAt = updatedAt,
)
