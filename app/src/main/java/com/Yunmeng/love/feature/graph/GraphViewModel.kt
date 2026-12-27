package com.Yunmeng.love.feature.graph

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.GraphDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.GraphEdgeEntity
import com.Yunmeng.love.core.database.entity.GraphNodeEntity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

/** 连线时的一次性反馈，文案由界面层映射成字符串资源。 */
enum class GraphNotice {
    SameNode,
    Duplicate,
    Linked,
}

/**
 * 白板/图谱：自由摆放的人物、设定、地点卡片，用有向连线表达关系。
 *
 * 拖动过程中的坐标只存在内存里（[dragOverrides]），
 * 抬指才落一次库，避免拖动时每帧写一次 SQLite。
 */
class GraphViewModel(
    private val graphDao: GraphDao,
    private val chapterDao: ChapterDao,
    private val novelId: Long,
) : ViewModel() {

    /**
     * 读取单个节点的备注。
     *
     * SQLite 的 CursorWindow 上限 2MB，超长备注一次取出会抛 SQLiteBlobTooBigException，
     * 这里按分块 substr 拼接，块大小远小于上限。
     */
    suspend fun loadNodeBody(id: Long): String {
        val total = graphDao.bodyLength(id) ?: return ""
        if (total <= 0) return ""
        val out = StringBuilder(total)
        var start = 1
        while (start <= total) {
            val chunk = graphDao.bodyChunk(id, start, NODE_BODY_CHUNK) ?: break
            out.append(chunk)
            start += NODE_BODY_CHUNK
        }
        return out.toString()
    }


    private val dragOverrides = MutableStateFlow<Map<Long, Offset>>(emptyMap())

    private val persistedNodes: StateFlow<List<GraphNodeEntity>> = graphDao.observeNodes(novelId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    val nodes: StateFlow<List<GraphNodeEntity>> = combine(persistedNodes, dragOverrides) { list, drag ->
        if (drag.isEmpty()) {
            list
        } else {
            list.map { node -> drag[node.id]?.let { node.copy(x = it.x, y = it.y) } ?: node }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList(),
    )

    val edges: StateFlow<List<GraphEdgeEntity>> = graphDao.observeEdges(novelId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    val chapters: StateFlow<List<ChapterEntity>> = chapterDao.observeByNovel(novelId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    private val _camera = MutableStateFlow(GraphCamera.Identity)
    val camera: StateFlow<GraphCamera> = _camera.asStateFlow()

    private val _selectedNodeId = MutableStateFlow<Long?>(null)
    val selectedNodeId: StateFlow<Long?> = _selectedNodeId.asStateFlow()

    /** 连线起点：非空时，下一次点击节点会从它拉一条边过去。 */
    private val _linkSourceId = MutableStateFlow<Long?>(null)
    val linkSourceId: StateFlow<Long?> = _linkSourceId.asStateFlow()

    private val _editingNodeId = MutableStateFlow<Long?>(null)
    val editingNodeId: StateFlow<Long?> = _editingNodeId.asStateFlow()

    private val _notices = MutableSharedFlow<GraphNotice>(extraBufferCapacity = 4)
    val notices = _notices.asSharedFlow()

    // region 相机

    fun applyCamera(zoom: Float, pan: Offset, pivot: Offset) {
        _camera.update { current -> current.zoomBy(zoom, pivot).panBy(pan) }
    }

    fun zoomBy(factor: Float, pivot: Offset) {
        _camera.update { current -> current.zoomBy(factor, pivot) }
    }

    fun resetCamera() {
        _camera.value = GraphCamera.Identity
    }

    // endregion

    // region 节点

    /** 在 [centerWorld] 处新建一个节点并直接进入编辑。 */
    fun addNode(centerWorld: Offset) {
        val now = System.currentTimeMillis()
        val colorIndex = nodes.value.size % NODE_COLOR_COUNT
        val node = GraphNodeEntity(
            novelId = novelId,
            title = "",
            body = "",
            x = centerWorld.x - GraphMetrics.NODE_WIDTH / 2f,
            y = centerWorld.y - GraphMetrics.NODE_HEIGHT / 2f,
            colorIndex = colorIndex,
            chapterId = null,
            createdAt = now,
            updatedAt = now,
        )
        viewModelScope.launch {
            val id = graphDao.upsertNode(node)
            _selectedNodeId.value = id
            _editingNodeId.value = id
        }
    }

    fun selectNode(id: Long?) {
        _selectedNodeId.value = id
    }

    fun requestEdit(id: Long) {
        _editingNodeId.value = id
    }

    fun dismissEdit() {
        _editingNodeId.value = null
    }

    /** 拖动中：只更新内存坐标，卡片实时跟手。 */
    fun dragTo(id: Long, topLeftWorld: Offset) {
        dragOverrides.update { it + (id to topLeftWorld) }
    }

    /**
     * 抬指：把最终坐标写回数据库。
     *
     * 内存覆盖层必须留到 Room 真正回流为止 —— 先摘覆盖再等落库，
     * 中间会出现「覆盖已撤、数据库还是旧坐标」的一帧，
     * 卡片就先跳回起点再跳到落点，看起来就是闪烁残影。
     */
    fun commitDrag(id: Long) {
        val target = dragOverrides.value[id] ?: return
        viewModelScope.launch {
            graphDao.updateNodePosition(id, target.x, target.y, System.currentTimeMillis())
            withTimeoutOrNull(DRAG_SETTLE_TIMEOUT_MS) {
                persistedNodes.first { list ->
                    list.none { it.id == id } ||
                        list.any { it.id == id && it.x == target.x && it.y == target.y }
                }
            }
            dragOverrides.update { map -> if (map[id] == target) map - id else map }
        }
    }

    fun saveNode(id: Long, title: String, body: String, chapterId: Long?) {
        viewModelScope.launch {
            val current = graphDao.findNodeMeta(id) ?: return@launch
            graphDao.updateNode(
                current.copy(
                    title = title.trim(),
                    body = body.trim(),
                    chapterId = chapterId,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            _editingNodeId.value = null
        }
    }

    fun deleteNode(id: Long) {
        viewModelScope.launch {
            graphDao.deleteEdgesOfNode(novelId, id)
            graphDao.deleteNode(id)
            if (_selectedNodeId.value == id) _selectedNodeId.value = null
            if (_linkSourceId.value == id) _linkSourceId.value = null
        }
    }

    // endregion

    // region 连线

    fun startLinkFromSelected() {
        val selected = _selectedNodeId.value ?: return
        _linkSourceId.value = selected
    }

    fun cancelLink() {
        _linkSourceId.value = null
    }

    /**
     * 点击节点：平时是选中；处于连线状态时是连线的终点。
     *
     * 自连与重边都在这里拦掉，避免画出无效关系。
     */
    fun onNodeTapped(id: Long) {
        val source = _linkSourceId.value
        if (source == null) {
            _selectedNodeId.value = id
            return
        }
        if (source == id) {
            _notices.tryEmit(GraphNotice.SameNode)
            return
        }
        viewModelScope.launch {
            val forward = graphDao.findEdge(novelId, source, id)
            val backward = graphDao.findEdge(novelId, id, source)
            if (forward.isNotEmpty() || backward.isNotEmpty()) {
                _notices.tryEmit(GraphNotice.Duplicate)
                return@launch
            }
            graphDao.upsertEdge(
                GraphEdgeEntity(
                    novelId = novelId,
                    fromNodeId = source,
                    toNodeId = id,
                    label = "",
                    createdAt = System.currentTimeMillis(),
                ),
            )
            _linkSourceId.value = null
            _selectedNodeId.value = id
            _notices.tryEmit(GraphNotice.Linked)
        }
    }

    fun deleteEdge(id: Long) {
        viewModelScope.launch { graphDao.deleteEdge(id) }
    }

    // endregion

    /**
     * 自动整理：按连线的入度做分层（Kahn 拓扑剥离），
     * 第 0 层是最上游的节点，同层横向铺开，层与层纵向间隔。
     * 成环的节点最后兜底排到最底下一层，保证每个节点都有位置。
     */
    fun autoArrange() {
        viewModelScope.launch {
            val nodeList = graphDao.listNodes(novelId)
            if (nodeList.isEmpty()) return@launch
            val edgeList = graphDao.observeEdges(novelId).first()

            val indegree = nodeList.associate { it.id to 0 }.toMutableMap()
            val outgoing = HashMap<Long, MutableList<Long>>()
            edgeList.forEach { edge ->
                outgoing.getOrPut(edge.fromNodeId) { mutableListOf() }.add(edge.toNodeId)
                indegree[edge.toNodeId] = (indegree[edge.toNodeId] ?: 0) + 1
            }

            val placed = mutableSetOf<Long>()
            val layers = mutableListOf<List<Long>>()
            var frontier = nodeList.map { it.id }.filter { (indegree[it] ?: 0) <= 0 }
            while (frontier.isNotEmpty()) {
                layers += frontier
                placed += frontier
                val next = mutableListOf<Long>()
                frontier.forEach { id ->
                    outgoing[id].orEmpty().forEach { child ->
                        if (child !in placed) {
                            indegree[child] = (indegree[child] ?: 0) - 1
                            if ((indegree[child] ?: 0) <= 0) next += child
                        }
                    }
                }
                frontier = next
            }
            val leftovers = nodeList.map { it.id }.filter { it !in placed }
            if (leftovers.isNotEmpty()) layers += leftovers

            val now = System.currentTimeMillis()
            val nodeById = nodeList.associateBy { it.id }
            // 每一层按该层最高的卡片让位，卡片高度随内容变化也不会压到下一层
            var levelTop = 0f
            layers.forEach { ids ->
                val startX = -(ids.size - 1) * (GraphMetrics.NODE_WIDTH + 72f) / 2f
                var levelHeight = GraphMetrics.NODE_HEIGHT
                ids.forEachIndexed { index, id ->
                    val x = startX + index * (GraphMetrics.NODE_WIDTH + 72f)
                    graphDao.updateNodePosition(id, x, levelTop, now)
                    val height = nodeById[id]?.let(::estimateGraphNodeHeight) ?: GraphMetrics.NODE_HEIGHT
                    if (height > levelHeight) levelHeight = height
                }
                levelTop += levelHeight + 64f
            }
        }
    }

    companion object {
        /** 与界面配色表长度一致，保证色条循环使用。 */
        const val NODE_COLOR_COUNT = 6

        /** 抬指后等待数据库回流的兜底时长，超时也撤掉覆盖层，避免覆盖永久残留。 */
        private const val DRAG_SETTLE_TIMEOUT_MS = 1500L

        /** 备注分段读取的块大小，远小于 CursorWindow 的 2MB 上限。 */
        private const val NODE_BODY_CHUNK = 128 * 1024
    }
}
