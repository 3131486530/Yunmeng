

package com.Yunmeng.love.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.feature.kakuyomu.COMPACT_TOP_BAR_ROW_HEIGHT
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.feature.editor.EditorIconButton
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuItem
import com.Yunmeng.love.ui.ExpressiveMenuItemShape
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveModalBottomSheet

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
                                            buttonSize = COMPACT_TOP_BAR_ROW_HEIGHT,
                                        )
                                        EditorIconButton(
                        icon = Icons.Filled.AutoAwesome,
                        label = arrangeLabel,
                        onClick = { viewModel.autoArrange() },
                                            buttonSize = COMPACT_TOP_BAR_ROW_HEIGHT,
                                        )
                    Box {
                                                EditorIconButton(
                            icon = Icons.Filled.MoreVert,
                            label = stringResource(R.string.graph_more_actions),
                            onClick = { arrangeMenuOpen = true },
                                                    buttonSize = COMPACT_TOP_BAR_ROW_HEIGHT,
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
