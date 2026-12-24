package com.Yunmeng.love.feature.outline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.OutlineNodeDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.OutlineNodeEntity
import com.Yunmeng.love.core.outline.LexoRank
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 展开成可见行之后的大纲节点：depth 为缩进层级，hasChildren 决定是否画折叠箭头。 */
data class OutlineRow(
    val node: OutlineNodeEntity,
    val depth: Int,
    val hasChildren: Boolean,
    val chapterTitle: String?,
)

/**
 * 作品大纲：一棵可增删改、可调整层级与同级顺序的树。
 *
 * 树在内存里由扁平列表还原：数据库只存 parent_id 与 sort_rank，
 * 每次变更都只写受影响的那一行的排序键，不做整段重排。
 */
class OutlineViewModel(
    private val outlineDao: OutlineNodeDao,
    private val chapterDao: ChapterDao,
    private val novelId: Long,
) : ViewModel() {

    val chapters: StateFlow<List<ChapterEntity>> = chapterDao.observeByNovel(novelId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    /** 节点总数，折叠状态不影响这个数，顶栏用它做说明。 */
    val nodeCount: StateFlow<Int> = outlineDao.observeByNovel(novelId)
        .map { it.size }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = 0,
        )

    val rows: StateFlow<List<OutlineRow>> = combine(
        outlineDao.observeByNovel(novelId),
        chapterDao.observeByNovel(novelId),
    ) { nodes, chapterList ->
        buildRows(nodes, chapterList)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList(),
    )

    /** 扁平列表还原成树并按折叠状态展开成行；同一父节点下保持数据库返回的排序键顺序。 */
    private fun buildRows(
        nodes: List<OutlineNodeEntity>,
        chapterList: List<ChapterEntity>,
    ): List<OutlineRow> {
        val chapterTitles = chapterList.associate { it.id to it.title }
        val childrenByParent = nodes.groupBy { it.parentId }
        val result = ArrayList<OutlineRow>(nodes.size)

        fun walk(parentId: Long?, depth: Int) {
            val siblings = childrenByParent[parentId].orEmpty()
            siblings.forEach { node ->
                val children = childrenByParent[node.id].orEmpty()
                result += OutlineRow(
                    node = node,
                    depth = depth,
                    hasChildren = children.isNotEmpty(),
                    chapterTitle = node.chapterId?.let { id -> chapterTitles[id] },
                )
                if (children.isNotEmpty() && !node.collapsed) {
                    walk(node.id, depth + 1)
                }
            }
        }

        walk(null, 0)
        return result
    }

    /** 在 [parentId] 下追加节点，排在同级末尾。 */
    fun addNode(
        parentId: Long?,
        title: String,
        summary: String = "",
        chapterId: Long? = null,
        onCreated: (Long) -> Unit = {},
    ) {
        viewModelScope.launch {
            val siblings = outlineDao.siblings(novelId, parentId)
            val rank = if (siblings.isEmpty()) LexoRank.MIDDLE else LexoRank.after(siblings.last().rank)
            val now = System.currentTimeMillis()
            val createdId = outlineDao.upsert(
                OutlineNodeEntity(
                    novelId = novelId,
                    parentId = parentId,
                    title = title.trim(),
                    summary = summary.trim(),
                    rank = rank,
                    chapterId = chapterId,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            // 父节点若处于折叠状态，新子节点会被藏起来，这里顺手展开。
            if (parentId != null) {
                outlineDao.setCollapsed(parentId, false)
            }
            onCreated(createdId)
        }
    }

    fun updateNode(id: Long, title: String, summary: String, chapterId: Long?) {
        viewModelScope.launch {
            val node = outlineDao.findById(id) ?: return@launch
            outlineDao.update(
                node.copy(
                    title = title.trim().ifBlank { node.title },
                    summary = summary.trim(),
                    chapterId = chapterId,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun toggleCollapse(node: OutlineNodeEntity) {
        viewModelScope.launch { outlineDao.setCollapsed(node.id, !node.collapsed) }
    }

    /** 删除节点及其所有后代。 */
    fun deleteNode(id: Long) {
        viewModelScope.launch {
            val all = outlineDao.listByNovel(novelId)
            val childrenByParent = all.groupBy { it.parentId }
            val targets = ArrayList<Long>()
            fun collect(targetId: Long) {
                targets += targetId
                childrenByParent[targetId].orEmpty().forEach { collect(it.id) }
            }
            collect(id)
            if (targets.isNotEmpty()) {
                outlineDao.deleteByIds(targets)
            }
        }
    }

    fun moveUp(id: Long) {
        move(id, -1)
    }

    fun moveDown(id: Long) {
        move(id, 1)
    }

    /** 同一父节点内上下移动一格：只改本行的排序键。 */
    private fun move(id: Long, delta: Int) {
        viewModelScope.launch {
            val node = outlineDao.findById(id) ?: return@launch
            val siblings = outlineDao.siblings(novelId, node.parentId)
            val index = siblings.indexOfFirst { it.id == id }
            val target = index + delta
            if (index < 0 || target < 0 || target >= siblings.size) return@launch
            val now = System.currentTimeMillis()
            val rank = if (delta < 0) {
                val before = siblings.getOrNull(target - 1)
                if (before == null) {
                    LexoRank.before(siblings[target].rank)
                } else {
                    LexoRank.between(before.rank, siblings[target].rank)
                }
            } else {
                val after = siblings.getOrNull(target + 1)
                if (after == null) {
                    LexoRank.after(siblings[target].rank)
                } else {
                    LexoRank.between(siblings[target].rank, after.rank)
                }
            }
            outlineDao.moveNode(id, node.parentId, rank, now)
        }
    }

    /** 降一级：挂到上一个兄弟下面，排在它现有子节点的末尾。 */
    fun indent(id: Long) {
        viewModelScope.launch {
            val node = outlineDao.findById(id) ?: return@launch
            val siblings = outlineDao.siblings(novelId, node.parentId)
            val index = siblings.indexOfFirst { it.id == id }
            if (index <= 0) return@launch
            val newParent = siblings[index - 1]
            val children = outlineDao.siblings(novelId, newParent.id)
            val rank = if (children.isEmpty()) LexoRank.MIDDLE else LexoRank.after(children.last().rank)
            outlineDao.moveNode(id, newParent.id, rank, System.currentTimeMillis())
            outlineDao.setCollapsed(newParent.id, false)
        }
    }

    /** 升一级：脱离父节点，排到父节点后面。 */
    fun outdent(id: Long) {
        viewModelScope.launch {
            val node = outlineDao.findById(id) ?: return@launch
            val parentId = node.parentId ?: return@launch
            val parent = outlineDao.findById(parentId) ?: return@launch
            val grandSiblings = outlineDao.siblings(novelId, parent.parentId)
            val parentIndex = grandSiblings.indexOfFirst { it.id == parent.id }
            val next = grandSiblings.getOrNull(parentIndex + 1)
            val rank = if (next == null) {
                LexoRank.after(parent.rank)
            } else {
                LexoRank.between(parent.rank, next.rank)
            }
            outlineDao.moveNode(id, parent.parentId, rank, System.currentTimeMillis())
        }
    }
}
