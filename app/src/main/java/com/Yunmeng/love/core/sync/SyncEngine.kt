package com.Yunmeng.love.core.sync

import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.readChapterContent
import com.Yunmeng.love.core.database.dao.GeneratedNameDao
import com.Yunmeng.love.core.database.dao.GraphDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.dao.OutlineNodeDao
import com.Yunmeng.love.core.database.dao.ReadProgressDao
import com.Yunmeng.love.core.database.dao.WritingStatDao
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

/**
 * 本地库与 WebDAV 快照之间的同步引擎。
 *
 * 策略：整库快照 + 作品级后写胜出。同一作品在一台设备上改、另一台没改时，
 * 以修改时间较新的一端整块替换；两端都改则新的一端胜，旧的一端改动会丢，
 * 因此同步结果里会明确写出被覆盖的作品数。
 */
class SyncEngine(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val readProgressDao: ReadProgressDao,
    private val outlineNodeDao: OutlineNodeDao,
    private val graphDao: GraphDao,
    private val generatedNameDao: GeneratedNameDao,
    private val writingStatDao: WritingStatDao,
    private val webDav: WebDavClient = WebDavClient(),
) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** 一次同步的结果，供界面直接展示。 */
    data class Outcome(
        val headline: String,
        val detail: String,
        val localNovels: Int,
        val remoteNovels: Int,
    )

    suspend fun testConnection(config: WebDavClient.Config): Result<Unit> = webDav.testConnection(config)

    /** 把本地整库导成快照（含已删除作品的墓碑，避免另一端把删除当作缺失再推回来）。 */
    suspend fun exportLocal(deviceName: String): SyncSnapshot {
        val novels = novelDao.observeAllIncludingDeleted().first()
        val payload = novels.map { novel ->
            // 正文按 128KB 分块读：单行超 CursorWindow 上限时整行 SELECT 会直接抛 SQLiteBlobTooBigException。
            val chapters = chapterDao.listByNovel(novel.id).map { meta ->
                meta.copy(content = chapterDao.readChapterContent(meta.id))
            }
            val outline = outlineNodeDao.listByNovel(novel.id)
            val nodes = graphDao.listNodes(novel.id)
            val edges = graphDao.observeEdges(novel.id).first()
            val progress = readProgressDao.find(novel.id)
            val touchedAt = maxOf(
                novel.updatedAt,
                chapters.maxOfOrNull { it.updatedAt } ?: 0L,
                outline.maxOfOrNull { it.updatedAt } ?: 0L,
                nodes.maxOfOrNull { it.updatedAt } ?: 0L,
                progress?.updatedAt ?: 0L,
            )
            SyncNovel(
                novel = novel.toRow(),
                touchedAt = touchedAt,
                chapters = chapters.map { it.toRow() },
                progress = progress?.toRow(),
                outlineNodes = outline.map { it.toRow() },
                graphNodes = nodes.map { it.toRow() },
                graphEdges = edges.map { it.toRow() },
            )
        }
        return SyncSnapshot(
            exportedAt = System.currentTimeMillis(),
            deviceName = deviceName,
            novels = payload,
            names = generatedNameDao.observeAll().first().map { it.toRow() },
            stats = writingStatDao.listAll().map { it.toRow() },
        )
    }

    /** 本地覆盖远端。 */
    suspend fun uploadLocal(config: WebDavClient.Config, deviceName: String): Result<Outcome> = runCatching {
        val snapshot = exportLocal(deviceName)
        webDav.upload(config, json.encodeToString(SyncSnapshot.serializer(), snapshot)).getOrThrow()
        Outcome(
            headline = "已上传",
            detail = "共上传 ${snapshot.novels.size} 个作品，远端文件已更新",
            localNovels = snapshot.novels.size,
            remoteNovels = snapshot.novels.size,
        )
    }

    /** 远端覆盖本地。 */
    suspend fun downloadRemote(config: WebDavClient.Config): Result<Outcome> = runCatching {
        val text = webDav.download(config).getOrThrow()
            ?: throw SyncException("远端还没有同步文件，请先上传一次")
        val snapshot = json.decodeFromString(SyncSnapshot.serializer(), text)
        val imported = applySnapshot(snapshot, onlyWhenNewer = false)
        Outcome(
            headline = "已下载",
            detail = "远端 ${snapshot.novels.size} 个作品已写入本地，替换 ${imported} 个同名同源作品",
            localNovels = imported,
            remoteNovels = snapshot.novels.size,
        )
    }

    /** 双向同步：合并两端后写回本地与远端。 */
    suspend fun syncBoth(config: WebDavClient.Config, deviceName: String): Result<Outcome> = runCatching {
        val local = exportLocal(deviceName)
        val remoteText = webDav.download(config).getOrThrow()
        if (remoteText == null) {
            webDav.upload(config, json.encodeToString(SyncSnapshot.serializer(), local)).getOrThrow()
            return@runCatching Outcome(
                headline = "首次同步完成",
                detail = "远端暂无数据，已把本地 ${local.novels.size} 个作品上传",
                localNovels = local.novels.size,
                remoteNovels = local.novels.size,
            )
        }
        val remote = json.decodeFromString(SyncSnapshot.serializer(), remoteText)
        val merged = merge(local, remote, deviceName)
        val replaced = applySnapshot(merged, onlyWhenNewer = true)
        webDav.upload(config, json.encodeToString(SyncSnapshot.serializer(), merged)).getOrThrow()
        Outcome(
            headline = "双向同步完成",
            detail = "本地 ${local.novels.size} 个、远端 ${remote.novels.size} 个作品，" +
                "按修改时间合并后共 ${merged.novels.size} 个，本地更新 $replaced 个",
            localNovels = local.novels.size,
            remoteNovels = remote.novels.size,
        )
    }

    /* ------------------------------- 合并 ------------------------------- */

    private fun merge(local: SyncSnapshot, remote: SyncSnapshot, deviceName: String): SyncSnapshot {
        val novels = LinkedHashMap<String, SyncNovel>()
        remote.novels.forEach { novels[it.identity] = it }
        local.novels.forEach { localNovel ->
            val remoteNovel = novels[localNovel.identity]
            // 本地更新不早于远端时以本地为准，时间相同也取本地。
            if (remoteNovel == null || localNovel.touchedAt >= remoteNovel.touchedAt) {
                novels[localNovel.identity] = localNovel
            }
        }

        val names = LinkedHashMap<String, SyncNameRow>()
        (remote.names + local.names).forEach { name ->
            val key = name.name + "\u0000" + name.style
            val existing = names[key]
            names[key] = if (existing == null) {
                name
            } else {
                existing.copy(favorite = existing.favorite || name.favorite)
            }
        }

        val stats = LinkedHashMap<String, SyncStatRow>()
        (remote.stats + local.stats).forEach { stat ->
            val existing = stats[stat.dateKey]
            stats[stat.dateKey] = if (existing == null || stat.updatedAt >= existing.updatedAt) {
                stat
            } else {
                existing
            }
        }

        return SyncSnapshot(
            exportedAt = System.currentTimeMillis(),
            deviceName = deviceName,
            novels = novels.values.toList(),
            names = names.values.toList(),
            stats = stats.values.toList(),
        )
    }

    /* ------------------------------- 写入 ------------------------------- */

    /** 把快照写进本地库，返回实际被替换/新建的作品数。 */
    private suspend fun applySnapshot(snapshot: SyncSnapshot, onlyWhenNewer: Boolean): Int {
        val localByIdentity = if (onlyWhenNewer) {
            exportLocal(snapshot.deviceName).novels.associateBy { it.identity }
        } else {
            emptyMap()
        }

        var applied = 0
        snapshot.novels.forEach { remoteNovel ->
            val localNovel = localByIdentity[remoteNovel.identity]
            if (localNovel != null && localNovel.touchedAt >= remoteNovel.touchedAt) return@forEach
            importNovel(remoteNovel)
            applied++
        }

        mergeNames(snapshot.names)
        if (snapshot.stats.isNotEmpty()) {
            writingStatDao.upsertAll(snapshot.stats.map { it.toEntity() })
        }
        return applied
    }

    private suspend fun importNovel(source: SyncNovel) {
        val existing = novelDao.findByIdIncludingDeleted(source.novel.id)
        val sameNovel = existing != null && existing.createdAt == source.novel.createdAt

        val novelId: Long = when {
            // 同一个作品：先清空本地从属数据，再整块写回。
            sameNovel -> {
                val target = existing!!.id
                chapterDao.deleteByNovel(target)
                outlineNodeDao.deleteByNovel(target)
                graphDao.deleteNodesByNovel(target)
                graphDao.deleteEdgesByNovel(target)
                readProgressDao.delete(target)
                novelDao.upsert(source.novel.toEntity().copy(id = target))
                target
            }
            // 本地没有这个 id：沿用远端 id，便于两端一致。
            existing == null -> novelDao.upsert(source.novel.toEntity())
            // id 被另一个作品占用：重新分配 id，标题标注同步副本。
            else -> novelDao.upsert(
                source.novel.toEntity().copy(id = 0L, title = source.novel.title + "（同步副本）"),
            )
        }

        val keepIds = novelId == source.novel.id
        val chapterIdMap = HashMap<Long, Long>()
        source.chapters.forEach { chapter ->
            val occupied = chapterDao.findMetaIncludingDeleted(chapter.id)
            val id = if (keepIds && (occupied == null || occupied.novelId == novelId)) chapter.id else 0L
            // 覆盖同一章前先清掉旧块：正文以块表为准，留着旧块会把导入进来的正文挡住
            if (id != 0L && occupied != null) chapterDao.deleteBlocks(id)
            val inserted = chapterDao.upsert(chapter.toEntity(novelId = novelId, id = id))
            chapterIdMap[chapter.id] = inserted
        }

        val outlineIdMap = HashMap<Long, Long>()
        source.outlineNodes.forEach { node ->
            val chapterId = node.chapterId?.let { chapterIdMap[it] ?: it }
            val occupied = outlineNodeDao.findById(node.id)
            val id = if (keepIds && (occupied == null || occupied.novelId == novelId)) node.id else 0L
            val inserted = outlineNodeDao.insertReturningId(
                node.toEntity(novelId = novelId, id = id, parentId = null, chapterId = chapterId),
            )
            outlineIdMap[node.id] = inserted
        }
        // 父指针等全部节点落库后再连，避免父节点排在子节点之后时丢层级。
        source.outlineNodes.forEach { node ->
            val parentId = node.parentId?.let { outlineIdMap[it] } ?: return@forEach
            val targetId = outlineIdMap[node.id] ?: return@forEach
            val current = outlineNodeDao.findById(targetId) ?: return@forEach
            outlineNodeDao.update(current.copy(parentId = parentId))
        }

        val nodeIdMap = HashMap<Long, Long>()
        source.graphNodes.forEach { node ->
            val chapterId = node.chapterId?.let { chapterIdMap[it] ?: it }
            val occupied = graphDao.findNode(node.id)
            val id = if (keepIds && (occupied == null || occupied.novelId == novelId)) node.id else 0L
            val inserted = graphDao.upsertNode(
                node.toEntity(novelId = novelId, id = id, chapterId = chapterId),
            )
            nodeIdMap[node.id] = inserted
        }

        source.graphEdges.forEach { edge ->
            val from = nodeIdMap[edge.fromNodeId] ?: return@forEach
            val to = nodeIdMap[edge.toNodeId] ?: return@forEach
            val occupied = graphDao.findEdge(novelId, from, to).firstOrNull()
            val id = if (keepIds && occupied == null) edge.id else 0L
            graphDao.upsertEdge(edge.toEntity(novelId = novelId, id = id, fromNodeId = from, toNodeId = to))
        }

        source.progress?.let { progress ->
            val chapterId = chapterIdMap[progress.chapterId] ?: return@let
            val local = readProgressDao.find(novelId)
            if (local == null || local.updatedAt <= progress.updatedAt) {
                readProgressDao.upsert(progress.toEntity(novelId = novelId, chapterId = chapterId))
            }
        }
    }

    private suspend fun mergeNames(names: List<SyncNameRow>) {
        if (names.isEmpty()) return
        val existingKeys = generatedNameDao.observeAll().first()
            .map { it.name + "\u0000" + it.style }
            .toHashSet()
        val fresh = names
            .filter { existingKeys.add(it.name + "\u0000" + it.style) }
            .map { it.toEntity() }
        if (fresh.isNotEmpty()) {
            generatedNameDao.insertIgnore(fresh)
        }
    }
}
