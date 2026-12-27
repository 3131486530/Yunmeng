package com.Yunmeng.love.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.GraphNodeEntity
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveFloatingDialog
import com.Yunmeng.love.ui.ExpressiveAlertDialog
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuItem
import com.Yunmeng.love.ui.ExpressiveMenuItemShape
import com.Yunmeng.love.ui.ExpressiveMenuSelectableItem
import kotlin.math.max
import kotlin.math.min
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.drawscope.translate
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.editor.EditorStyle
import androidx.compose.runtime.saveable.rememberSaveable
import com.Yunmeng.love.ui.ExpressiveModalBottomSheet
import com.Yunmeng.love.feature.editor.EditorIconButton



/** 节点色条配色，与 [GraphViewModel.NODE_COLOR_COUNT] 对应循环。 */
private val graphNodeAccents = listOf(
    Color(0xFF7C6BF2),
    Color(0xFF2FA8A0),
    Color(0xFFE08A3C),
    Color(0xFFD6557A),
    Color(0xFF4C86D9),
    Color(0xFF8A9B3D),
)

/**
 * 白板/图谱：把人物、设定、地点铺在无限画布上，用有向连线表达关系。
 *
 * 画布交互全部走同一套指针处理：命中节点就是拖动节点，
 * 否则就是平移/双指缩放；双击空白在落点新建节点。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphScreen(
    novelId: Long,
    onBack: () -> Unit,
    onOpenChapter: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val container = application.container
    val viewModel: GraphViewModel = viewModel(
        key = "graph-$novelId",
        factory = viewModelFactory {
            initializer {
                GraphViewModel(
                    graphDao = container.graphDao,
                    chapterDao = container.chapterDao,
                    novelId = novelId,
                )
            }
        },
    )

    val nodes by viewModel.nodes.collectAsStateWithLifecycle()
    val edges by viewModel.edges.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val camera by viewModel.camera.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedNodeId.collectAsStateWithLifecycle()
    val linkSourceId by viewModel.linkSourceId.collectAsStateWithLifecycle()
    val editingId by viewModel.editingNodeId.collectAsStateWithLifecycle()

    // 节点标题跟随章节标题字体，备注在底部面板里跟随章节正文字体
    val appContext = LocalContext.current
    val editorPreferences = remember(appContext) { EditorPreferences(appContext) }
    val editorStyle by editorPreferences.style.collectAsStateWithLifecycle(initialValue = EditorStyle())
    val chapterHeaderFontFamily = remember(appContext, editorStyle.chapterHeaderFontId) {
        EditorFontCatalog.familyOf(appContext, editorStyle.chapterHeaderFontId)
    }
    val bodyFontFamily = remember(appContext, editorStyle.fontId) {
        EditorFontCatalog.familyOf(appContext, editorStyle.fontId)
    }

    // 卡片高度按标题量出来：只随标题变化重算，拖动时坐标变化不触发重新测量
    val textMeasurer = rememberTextMeasurer()
    val untitledLabel = stringResource(R.string.graph_untitled)
    val nodeHeights = remember(nodes.map { it.id to it.title }, untitledLabel, chapterHeaderFontFamily) {
        nodes.associate { node ->
            node.id to measureGraphNodeHeight(node, untitledLabel, textMeasurer, chapterHeaderFontFamily)
        }
    }
    val hitIndex = remember(nodes, nodeHeights) { GraphHitIndex(nodes, nodeHeights) }
    val cameraState = rememberUpdatedState(camera)
    val hitIndexState = rememberUpdatedState(hitIndex)

    val snackbarHostState = remember { SnackbarHostState() }
    val noticeSame = stringResource(R.string.graph_notice_same_node)
    val noticeDuplicate = stringResource(R.string.graph_notice_duplicate)
    val noticeLinked = stringResource(R.string.graph_notice_linked)
    LaunchedEffect(Unit) {
        viewModel.notices.collect { notice ->
            val message = when (notice) {
                GraphNotice.SameNode -> noticeSame
                GraphNotice.Duplicate -> noticeDuplicate
                GraphNotice.Linked -> noticeLinked
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    val titleLabel = stringResource(R.string.graph_title)
    val summaryLabel = stringResource(R.string.graph_node_summary, nodes.size, edges.size)
    val linkModeLabel = stringResource(R.string.graph_link_mode)
    val arrangeLabel = stringResource(R.string.graph_auto_arrange)
    val resetViewLabel = stringResource(R.string.graph_reset_view)

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var arrangeMenuOpen by remember { mutableStateOf(false) }
    // 双击节点后弹出备注面板的节点 id
    var noteNodeId by rememberSaveable { mutableStateOf<Long?>(null) }

    val selectedNode = nodes.firstOrNull { it.id == selectedId }
    val editingNode = nodes.firstOrNull { it.id == editingId }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            KakuyomuCompactTopBar(
                title = titleLabel,
                subtitle = summaryLabel,
                onBack = onBack,
                actions = {
                                        EditorIconButton(
                        icon = Icons.Filled.Share,
                        label = linkModeLabel,
                        onClick = { viewModel.startLinkFromSelected() },
                        tint = if (linkSourceId != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                    )
                                        EditorIconButton(
                        icon = Icons.Filled.AutoAwesome,
                        label = arrangeLabel,
                        onClick = { viewModel.autoArrange() },
                    )
                    Box {
                                                EditorIconButton(
                            icon = Icons.Filled.MoreVert,
                            label = stringResource(R.string.graph_more_actions),
                            onClick = { arrangeMenuOpen = true },
                        )
                        // Expressive 菜单：单项菜单取独立圆角面板。
                        ExpressiveMenuSheet(
                            expanded = arrangeMenuOpen,
                            onDismissRequest = { arrangeMenuOpen = false },
                        ) {
                            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                                ExpressiveMenuItem(
                                    onClick = {
                                        arrangeMenuOpen = false
                                        viewModel.resetCamera()
                                    },
                                    text = { Text(resetViewLabel) },
                                    shape = ExpressiveMenuItemShape(0, 1),
                                )
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            // 选中节点时让出底部空间，新建与缩放都先收起来，避免和节点操作条抢位置
            if (selectedNode == null) {
            FloatingActionButton(
                onClick = {
                    val center = camera.toWorld(
                        Offset(
                            (canvasSize.width / 2f) + ((nodes.size % 4) - 1.5f) * 30f,
                            (canvasSize.height / 2f) + (((nodes.size / 4) % 4) - 1.5f) * 30f,
                        ),
                    )
                    viewModel.addNode(center)
                },
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.graph_new_node),
                )
            }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surface),
        ) {
            val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            val edgeColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            val cardSurface = MaterialTheme.colorScheme.surfaceContainerLow
            val cardOutline = MaterialTheme.colorScheme.outlineVariant
            val titleColor = MaterialTheme.colorScheme.onSurface
            val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant
            val shadowColor = Color.Black.copy(alpha = 0.10f)
            val titleStyle = TextStyle(fontWeight = FontWeight.Medium, fontFamily = chapterHeaderFontFamily)

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasSize = it }
                    .graphCanvasGestures(
                        cameraState = cameraState,
                        hitIndexState = hitIndexState,
                        onTapNode = viewModel::onNodeTapped,
                        onTapEmpty = {
                            viewModel.selectNode(null)
                            viewModel.cancelLink()
                        },
                        onDoubleTapEmpty = viewModel::addNode,
                        onDoubleTapNode = { id -> noteNodeId = id },
                        onDrag = viewModel::dragTo,
                        onDragEnd = viewModel::commitDrag,
                        onTransform = viewModel::applyCamera,
                    ),
            ) {
                drawGraphGrid(camera = camera, color = gridColor)
                val nodeById = nodes.associateBy { it.id }
                edges.forEach { edge ->
                    val from = nodeById[edge.fromNodeId] ?: return@forEach
                    val to = nodeById[edge.toNodeId] ?: return@forEach
                    drawGraphEdge(
                        from = from.boundsWorld(nodeHeights[from.id] ?: GraphMetrics.NODE_HEIGHT),
                        to = to.boundsWorld(nodeHeights[to.id] ?: GraphMetrics.NODE_HEIGHT),
                        camera = camera,
                        color = edgeColor,
                    )
                }
                nodes.forEach { node ->
                    drawGraphNode(
                        node = node,
                        heightWorld = nodeHeights[node.id] ?: GraphMetrics.NODE_HEIGHT,
                        camera = camera,
                        selected = node.id == selectedId,
                        linking = node.id == linkSourceId,
                        textMeasurer = textMeasurer,
                        untitledLabel = untitledLabel,
                        accent = graphNodeAccents[((node.colorIndex % graphNodeAccents.size) + graphNodeAccents.size) % graphNodeAccents.size],
                        surface = cardSurface,
                        outline = cardOutline,
                        shadow = shadowColor,
                        titleColor = titleColor,
                        bodyColor = bodyColor,
                        titleStyle = titleStyle,
                    )
                }
            }

            if (nodes.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.graph_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.graph_empty_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (linkSourceId != null) {
                LinkHintBar(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                    onCancel = viewModel::cancelLink,
                )
            }

            if (selectedNode == null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 92.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ZoomControls(
                        scale = camera.scale,
                        onZoomIn = { viewModel.zoomBy(1.25f, viewportCenter(canvasSize)) },
                        onZoomOut = { viewModel.zoomBy(1f / 1.25f, viewportCenter(canvasSize)) },
                        onReset = viewModel::resetCamera,
                    )
                }
            }

            if (selectedNode != null) {
                SelectionPanel(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    node = selectedNode,
                    chapterTitle = chapters.firstOrNull { it.id == selectedNode.chapterId }?.title,
                    edgeCount = edges.count { it.fromNodeId == selectedNode.id || it.toNodeId == selectedNode.id },
                    onEdit = { viewModel.requestEdit(selectedNode.id) },
                    onLink = viewModel::startLinkFromSelected,
                    onDelete = { viewModel.deleteNode(selectedNode.id) },
                    onOpenChapter = selectedNode.chapterId?.let { chapterId -> { onOpenChapter(chapterId) } },
                    onClose = { viewModel.selectNode(null) },
                )
            }
        }
    }

    val noteNode = nodes.firstOrNull { it.id == noteNodeId }
    var noteBody by remember(noteNodeId) { mutableStateOf<String?>(null) }
    LaunchedEffect(noteNodeId) {
        noteBody = noteNodeId?.let { viewModel.loadNodeBody(it) }
    }
    if (noteNode != null) {
        ExpressiveModalBottomSheet(onDismissRequest = { noteNodeId = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            ) {
                Text(
                    text = noteNode.title.ifBlank { untitledLabel },
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = chapterHeaderFontFamily),
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = noteBody?.ifBlank { stringResource(R.string.graph_note_empty) }
                        ?: stringResource(R.string.graph_note_loading),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = bodyFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (editingNode != null) {
        NodeEditorDialog(
            node = editingNode,
            chapters = chapters,
            onDismiss = viewModel::dismissEdit,
            onConfirm = { title, body, chapterId ->
                viewModel.saveNode(editingNode.id, title, body, chapterId)
            },
            loadBody = { id -> viewModel.loadNodeBody(id) },
        )
    }
}

private fun viewportCenter(size: IntSize): Offset = Offset(size.width / 2f, size.height / 2f)

/**
 * 画布手势：一次按下先做命中判定，
 * 命中节点就拖动那张卡片（抬指不移动则算点击），
 * 空白处则交给相机做平移与双指缩放，并且识别空白双击新建。
 */
private fun Modifier.graphCanvasGestures(
    cameraState: State<GraphCamera>,
    hitIndexState: State<GraphHitIndex>,
    onTapNode: (Long) -> Unit,
    onTapEmpty: () -> Unit,
    onDoubleTapEmpty: (Offset) -> Unit,
    onDoubleTapNode: (Long) -> Unit,
    onDrag: (Long, Offset) -> Unit,
    onDragEnd: (Long) -> Unit,
    onTransform: (zoom: Float, pan: Offset, pivot: Offset) -> Unit,
): Modifier = pointerInput(Unit) {
    var lastTapAt = 0L
    var lastTapPosition = Offset.Zero
    // 节点上的双击单独计时：同一张卡片连续两次点击才算双击
    var lastNodeTapAt = 0L
    var lastNodeTapPosition = Offset.Zero
    var lastNodeTapId = 0L
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val camera = cameraState.value
        val hitNode = hitIndexState.value.hit(camera.toWorld(down.position))
        if (hitNode != null) {
            val grabOffset = camera.toWorld(down.position) - Offset(hitNode.x, hitNode.y)
            var dragging = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (!dragging && (change.position - down.position).getDistance() > GraphMetrics.TAP_SLOP) {
                    dragging = true
                }
                if (dragging) {
                    onDrag(hitNode.id, cameraState.value.toWorld(change.position) - grabOffset)
                }
                change.consume()
            }
            if (dragging) {
                onDragEnd(hitNode.id)
            } else {
                val now = System.currentTimeMillis()
                val doubleTap = lastNodeTapAt != 0L &&
                    lastNodeTapId == hitNode.id &&
                    now - lastNodeTapAt <= GraphMetrics.DOUBLE_TAP_MS &&
                    (down.position - lastNodeTapPosition).getDistance() <= GraphMetrics.DOUBLE_TAP_SLOP
                if (doubleTap) {
                    lastNodeTapAt = 0L
                    onDoubleTapNode(hitNode.id)
                } else {
                    lastNodeTapAt = now
                    lastNodeTapPosition = down.position
                    lastNodeTapId = hitNode.id
                    onTapNode(hitNode.id)
                }
            }
        } else {
            var maxPointers = 1
            var totalPan = Offset.Zero
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                maxPointers = max(maxPointers, pressed.size)
                if (pressed.size >= 2) {
                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    val centroid = event.calculateCentroid(useCurrent = true)
                    if (centroid != Offset.Unspecified) {
                        onTransform(zoom, pan, centroid)
                    }
                    totalPan += pan
                    event.changes.forEach { it.consume() }
                } else {
                    val change = pressed.first()
                    val delta = change.positionChange()
                    onTransform(1f, delta, change.position)
                    totalPan += delta
                    change.consume()
                }
            }
            if (maxPointers == 1 && totalPan.getDistance() <= GraphMetrics.TAP_SLOP) {
                val now = System.currentTimeMillis()
                val doubleTap = lastTapAt != 0L &&
                    now - lastTapAt <= GraphMetrics.DOUBLE_TAP_MS &&
                    (down.position - lastTapPosition).getDistance() <= GraphMetrics.DOUBLE_TAP_SLOP
                if (doubleTap) {
                    lastTapAt = 0L
                    onDoubleTapEmpty(cameraState.value.toWorld(down.position))
                } else {
                    lastTapAt = now
                    lastTapPosition = down.position
                    onTapEmpty()
                }
            }
        }
    }
}

/** 背景网格：按相机缩放换算出像素间距，间距太密时跳级，避免糊成一片。 */
private fun DrawScope.drawGraphGrid(camera: GraphCamera, color: Color) {
    var step = GraphMetrics.GRID_STEP * camera.scale
    while (step < 18f) step *= 4f
    var x = camera.offset.x % step
    if (x > 0f) x -= step
    while (x < size.width) {
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = camera.offset.y % step
    if (y > 0f) y -= step
    while (y < size.height) {
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

/** 有向连线：沿两点法线方向弯出一段弧，末端加箭头，方向一眼可辨。 */
private fun DrawScope.drawGraphEdge(from: Rect, to: Rect, camera: GraphCamera, color: Color) {
    val start = camera.toScreen(edgeAnchor(from, to))
    val end = camera.toScreen(edgeAnchor(to, from))
    val span = end - start
    if (span.getDistance() < 8f) return
    val normal = Offset(-span.y, span.x).safeNormalized()
    val bend = span.getDistance() * 0.16f
    val control = (start + end) / 2f + normal * bend
    val path = Path().apply {
        moveTo(start.x, start.y)
        cubicTo(control.x, control.y, control.x, control.y, end.x, end.y)
    }
    drawPath(path = path, color = color, style = Stroke(width = max(1.2f, 1.6f * camera.scale)))
    val direction = (end - control).safeNormalized()
    val side = Offset(-direction.y, direction.x)
    val head = max(6f, 11f * camera.scale)
    val arrow = Path().apply {
        moveTo(end.x, end.y)
        val left = end - direction * head + side * head * 0.55f
        val right = end - direction * head - side * head * 0.55f
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(path = arrow, color = color)
}

/**
 * 画一张节点卡片：左侧色条区分主题，缩得越小画的细节越少，
 * 缩到 [GraphMetrics.LOD_TITLE_SCALE] 以下只留色块，保证大图谱拖动时不掉帧。
 */
private fun DrawScope.drawGraphNode(
    node: GraphNodeEntity,
    heightWorld: Float,
    camera: GraphCamera,
    selected: Boolean,
    linking: Boolean,
    textMeasurer: TextMeasurer,
    untitledLabel: String,
    accent: Color,
    surface: Color,
    outline: Color,
    shadow: Color,
    titleColor: Color,
    bodyColor: Color,
    titleStyle: TextStyle,
) {
    val scale = camera.scale
    val topLeft = camera.toScreen(Offset(node.x, node.y))
    val nodeSize = Size(GraphMetrics.NODE_WIDTH * scale, heightWorld * scale)
    if (topLeft.x > size.width || topLeft.y > size.height ||
        topLeft.x + nodeSize.width < 0f || topLeft.y + nodeSize.height < 0f
    ) {
        return
    }
    val radius = GraphMetrics.NODE_RADIUS * scale
    val corner = CornerRadius(radius, radius)
    // 卡片右半圈保持圆角，左边改成直边：这条直边本身就是带颜色的边框，不再往里叠一条色带。
    val cardShape = Path().apply {
        addRoundRect(
            RoundRect(
                left = topLeft.x,
                top = topLeft.y,
                right = topLeft.x + nodeSize.width,
                bottom = topLeft.y + nodeSize.height,
                topLeftCornerRadius = CornerRadius.Zero,
                topRightCornerRadius = corner,
                bottomRightCornerRadius = corner,
                bottomLeftCornerRadius = CornerRadius.Zero,
            ),
        )
    }
    translate(top = 3f * scale) {
        drawPath(path = cardShape, color = shadow)
    }
    drawPath(path = cardShape, color = surface)
    val barWidth = min(nodeSize.width, max(2f, GraphMetrics.NODE_BAR_WIDTH * scale))
    drawRect(color = accent, topLeft = topLeft, size = Size(barWidth, nodeSize.height))
    if (selected || linking) {
        drawPath(
            path = cardShape,
            color = accent,
            style = Stroke(width = max(1.5f, 2.4f * scale)),
        )
    } else {
        drawPath(
            path = cardShape,
            color = outline,
            style = Stroke(width = max(0.8f, 1f * scale)),
        )
    }
    if (scale < GraphMetrics.LOD_TITLE_SCALE) return

    val padding = GraphMetrics.NODE_PADDING * scale
    // 标题居中铺满整卡，色带只作底色，文字可压在色带上
    val contentLeft = topLeft.x + padding
    val contentRight = topLeft.x + nodeSize.width - padding
    val contentWidth = (contentRight - contentLeft).toInt().coerceAtLeast(16)
    val contentTop = topLeft.y + padding
    val contentBottom = topLeft.y + nodeSize.height - padding
    val titleText = node.title.ifBlank { untitledLabel }
    val titleLayout = textMeasurer.measure(
        text = titleText,
        style = titleStyle.copy(
            fontSize = max(6f, GraphMetrics.NODE_TITLE_FONT * scale).sp,
            color = titleColor,
        ),
        overflow = TextOverflow.Ellipsis,
        maxLines = GraphMetrics.NODE_TITLE_MAX_LINES,
        constraints = Constraints(maxWidth = contentWidth),
    )
    // 标题水平与垂直都居中；备注不再画在卡片上，改由双击后的底部面板展示
    val titleX = topLeft.x + (nodeSize.width - titleLayout.size.width) / 2f
    val titleY = topLeft.y + (nodeSize.height - titleLayout.size.height) / 2f
    clipRect(
        left = topLeft.x,
        top = topLeft.y,
        right = topLeft.x + nodeSize.width,
        bottom = topLeft.y + nodeSize.height,
    ) {
        drawText(titleLayout, topLeft = Offset(titleX, titleY))
    }
}

@Composable
private fun LinkHintBar(modifier: Modifier = Modifier, onCancel: () -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.graph_link_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.graph_link_cancel),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun ZoomControls(
    scale: Float,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onReset: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IconButton(onClick = onZoomIn, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.graph_zoom_in),
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = "${(scale * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = onZoomOut, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = stringResource(R.string.graph_zoom_out),
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onReset, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.CenterFocusStrong,
                    contentDescription = stringResource(R.string.graph_reset_view),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** 选中节点后的操作条：编辑、连线、跳章节、删除都在这里，不额外占顶栏。 */
@Composable
private fun SelectionPanel(
    node: GraphNodeEntity,
    chapterTitle: String?,
    edgeCount: Int,
    onEdit: () -> Unit,
    onLink: () -> Unit,
    onDelete: () -> Unit,
    onOpenChapter: (() -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.title.ifBlank { stringResource(R.string.graph_untitled) },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (chapterTitle != null) {
                            stringResource(R.string.graph_chapter_bound, chapterTitle)
                        } else {
                            stringResource(R.string.graph_chapter_none)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.graph_close_panel),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = stringResource(R.string.graph_action_edit))
                }
                TextButton(onClick = onLink) {
                    Icon(
                        imageVector = Icons.Filled.Link,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = stringResource(R.string.graph_action_link))
                }
                if (onOpenChapter != null) {
                    TextButton(onClick = onOpenChapter) {
                        Icon(
                            imageVector = Icons.Filled.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.graph_action_delete),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text(
                text = stringResource(R.string.graph_edge_count, edgeCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
            )
        }
    }
}

/** 节点编辑：标题、备注、关联章节，保存后立即回到画布。 */
@Composable
private fun NodeEditorDialog(
    node: GraphNodeEntity,
    chapters: List<ChapterEntity>,
    onDismiss: () -> Unit,
    onConfirm: (title: String, body: String, chapterId: Long?) -> Unit,
    loadBody: suspend (Long) -> String,
) {
    var title by remember(node.id) { mutableStateOf(node.title) }
    // 画布列表不携带备注（大字段会撑爆游标窗口），备注在这里单独分段取出
    var body by remember(node.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(node.id) { body = loadBody(node.id) }
    var chapterId by remember(node.id) { mutableStateOf(node.chapterId) }
    var chapterMenuOpen by remember { mutableStateOf(false) }
    val chapterLabel = chapters.firstOrNull { it.id == chapterId }?.title
        ?: stringResource(R.string.graph_chapter_none)

    ExpressiveFloatingDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.graph_edit_node)) },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.graph_field_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))
                val bodyValue = body
                if (bodyValue == null) {
                    Text(
                        text = stringResource(R.string.graph_note_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp),
                    )
                } else {
                    OutlinedTextField(
                        value = bodyValue,
                        onValueChange = { body = it },
                        label = { Text(stringResource(R.string.graph_field_body)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 88.dp),
                        maxLines = 4,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box {
                    TextButton(onClick = { chapterMenuOpen = true }) {
                        Icon(
                            imageVector = Icons.Filled.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = chapterLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // Expressive 菜单：不关联与各章节同组，当前绑定章节带选中态。
                    val chapterItemCount = chapters.size + 1
                    ExpressiveMenuSheet(
                        expanded = chapterMenuOpen,
                        onDismissRequest = { chapterMenuOpen = false },
                    ) {
                        ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                            ExpressiveMenuSelectableItem(
                                selected = chapterId == null,
                                onClick = {
                                    chapterId = null
                                    chapterMenuOpen = false
                                },
                                text = { Text(stringResource(R.string.graph_chapter_none)) },
                                shapes = MenuDefaults.itemShape(0, chapterItemCount),
                            )
                            chapters.forEachIndexed { index, chapter ->
                                ExpressiveMenuSelectableItem(
                                    selected = chapterId == chapter.id,
                                    onClick = {
                                        chapterId = chapter.id
                                        chapterMenuOpen = false
                                    },
                                    text = { Text(chapter.title) },
                                    shapes = MenuDefaults.itemShape(index + 1, chapterItemCount),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(title, body.orEmpty(), chapterId) }) {
                Text(text = stringResource(R.string.graph_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.graph_cancel))
            }
        },
    )
}
