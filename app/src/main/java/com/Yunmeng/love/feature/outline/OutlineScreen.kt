package com.Yunmeng.love.feature.outline

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.OutlineNodeEntity
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveFloatingDialog
import com.Yunmeng.love.ui.ExpressiveAlertDialog
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuGroupGap
import com.Yunmeng.love.ui.ExpressiveMenuItem
import com.Yunmeng.love.ui.ExpressiveMenuItemShape
import com.Yunmeng.love.ui.ExpressiveMenuSelectableItem
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow



/**
 * 大纲编辑器：作品下的一棵树，支持新建、编辑、删除、同级排序与层级升降。
 *
 * 入口在写作台顶部，节点可以绑定正文章节，点一下直接跳进该章。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutlineScreen(
    novelId: Long,
    onBack: () -> Unit,
    onOpenChapter: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val container = application.container
    val viewModel: OutlineViewModel = viewModel(
        key = "outline-$novelId",
        factory = viewModelFactory {
            initializer {
                OutlineViewModel(
                    outlineDao = container.outlineNodeDao,
                    chapterDao = container.chapterDao,
                    novelId = novelId,
                )
            }
        },
    )
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val nodeCount by viewModel.nodeCount.collectAsStateWithLifecycle()

    val defaultTitle = stringResource(R.string.outline_default_title)
    val untitledLabel = stringResource(R.string.novel_untitled)

    var editVisible by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<OutlineNodeEntity?>(null) }
    var editParentId by remember { mutableStateOf<Long?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editSummary by remember { mutableStateOf("") }
    var editChapterId by remember { mutableStateOf<Long?>(null) }
    var pendingDelete by remember { mutableStateOf<OutlineNodeEntity?>(null) }

    fun openCreate(parentId: Long?) {
        editTarget = null
        editParentId = parentId
        editTitle = ""
        editSummary = ""
        editChapterId = null
        editVisible = true
    }

    fun openEdit(node: OutlineNodeEntity) {
        editTarget = node
        editParentId = node.parentId
        editTitle = node.title
        editSummary = node.summary
        editChapterId = node.chapterId
        editVisible = true
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        floatingActionButton = {
            FloatingActionButton(onClick = { openCreate(null) }) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.outline_new_root),
                )
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.outline_title),
                subtitle = stringResource(R.string.outline_node_count, nodeCount),
                onBack = onBack,
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (rows.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .padding(innerPadding)
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.outline_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.outline_empty_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.padding(innerPadding).fillMaxSize(),
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        cacheWindow = LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp),
                    ) {
                        items(items = rows, key = { row -> row.node.id }) { row ->
                            OutlineNodeCard(
                                row = row,
                                onToggleCollapse = { viewModel.toggleCollapse(row.node) },
                                onEdit = { openEdit(row.node) },
                                onAddChild = { openCreate(row.node.id) },
                                onMoveUp = { viewModel.moveUp(row.node.id) },
                                onMoveDown = { viewModel.moveDown(row.node.id) },
                                onIndent = { viewModel.indent(row.node.id) },
                                onOutdent = { viewModel.outdent(row.node.id) },
                                onDelete = { pendingDelete = row.node },
                                onOpenChapter = {
                                    row.node.chapterId?.let(onOpenChapter)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (editVisible) {
        OutlineEditDialog(
            isNew = editTarget == null,
            title = editTitle,
            summary = editSummary,
            chapterId = editChapterId,
            chapters = chapters,
            untitledLabel = untitledLabel,
            onTitleChange = { editTitle = it },
            onSummaryChange = { editSummary = it },
            onChapterChange = { editChapterId = it },
            onDismiss = { editVisible = false },
            onConfirm = {
                val target = editTarget
                if (target == null) {
                    viewModel.addNode(
                        parentId = editParentId,
                        title = editTitle.ifBlank { defaultTitle },
                        summary = editSummary,
                        chapterId = editChapterId,
                    )
                } else {
                    viewModel.updateNode(
                        id = target.id,
                        title = editTitle.ifBlank { target.title },
                        summary = editSummary,
                        chapterId = editChapterId,
                    )
                }
                editVisible = false
            },
        )
    }

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        ExpressiveAlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(text = stringResource(R.string.outline_delete_node)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.outline_delete_message,
                        deleteTarget.title.takeIf { it.isNotBlank() } ?: untitledLabel,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    viewModel.deleteNode(deleteTarget.id)
                }) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/** 一行大纲：缩进表达层级，左侧箭头折叠子节点，右侧菜单做排序、层级与删除。 */
@Composable
private fun OutlineNodeCard(
    row: OutlineRow,
    onToggleCollapse: () -> Unit,
    onEdit: () -> Unit,
    onAddChild: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onIndent: () -> Unit,
    onOutdent: () -> Unit,
    onDelete: () -> Unit,
    onOpenChapter: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val node = row.node

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (row.depth * 16).dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onEdit)
                .padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                if (row.hasChildren) {
                    IconButton(onClick = onToggleCollapse, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (node.collapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                            contentDescription = stringResource(
                                if (node.collapsed) R.string.outline_expand else R.string.outline_collapse,
                            ),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    Box(modifier = Modifier.size(32.dp))
                }
            }
            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                Text(
                    text = node.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (row.depth == 0) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (node.summary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = node.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val chapterTitle = row.chapterTitle
                if (chapterTitle != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.outline_chapter_bound, chapterTitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onOpenChapter),
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.outline_node_actions),
                    )
                }
                // Expressive 菜单：结构操作与删除分成两组，删除项独立成块。
                ExpressiveMenuSheet(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 2)) {
                        ExpressiveMenuItem(
                            onClick = { menuOpen = false; onAddChild() },
                            text = { Text(text = stringResource(R.string.outline_action_add_child)) },
                            shape = ExpressiveMenuItemShape(0, 6),
                        )
                        ExpressiveMenuItem(
                            onClick = { menuOpen = false; onEdit() },
                            text = { Text(text = stringResource(R.string.outline_action_edit)) },
                            shape = ExpressiveMenuItemShape(1, 6),
                        )
                        ExpressiveMenuItem(
                            onClick = { menuOpen = false; onMoveUp() },
                            text = { Text(text = stringResource(R.string.outline_action_move_up)) },
                            shape = ExpressiveMenuItemShape(2, 6),
                        )
                        ExpressiveMenuItem(
                            onClick = { menuOpen = false; onMoveDown() },
                            text = { Text(text = stringResource(R.string.outline_action_move_down)) },
                            shape = ExpressiveMenuItemShape(3, 6),
                        )
                        ExpressiveMenuItem(
                            onClick = { menuOpen = false; onIndent() },
                            text = { Text(text = stringResource(R.string.outline_action_indent)) },
                            shape = ExpressiveMenuItemShape(4, 6),
                        )
                        ExpressiveMenuItem(
                            onClick = { menuOpen = false; onOutdent() },
                            text = { Text(text = stringResource(R.string.outline_action_outdent)) },
                            shape = ExpressiveMenuItemShape(5, 6),
                        )
                    }
                    ExpressiveMenuGroupGap()
                    ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(1, 2)) {
                        ExpressiveMenuItem(
                            onClick = { menuOpen = false; onDelete() },
                            text = {
                                Text(
                                    text = stringResource(R.string.outline_action_delete),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            shape = ExpressiveMenuItemShape(0, 1),
                        )
                    }
                }
            }
        }
    }
}

/** 新建与编辑共用：标题、梗概、可选的关联章节。 */
@Composable
private fun OutlineEditDialog(
    isNew: Boolean,
    title: String,
    summary: String,
    chapterId: Long?,
    chapters: List<ChapterEntity>,
    untitledLabel: String,
    onTitleChange: (String) -> Unit,
    onSummaryChange: (String) -> Unit,
    onChapterChange: (Long?) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    var chapterMenuOpen by remember { mutableStateOf(false) }
    val selectedChapterTitle = chapters.firstOrNull { it.id == chapterId }
        ?.title
        ?.takeIf { it.isNotBlank() }
        ?: untitledLabel

    ExpressiveFloatingDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (isNew) R.string.outline_new_node else R.string.outline_edit_node,
                ),
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.outline_field_title)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = summary,
                    onValueChange = onSummaryChange,
                    label = { Text(text = stringResource(R.string.outline_field_summary)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.outline_field_chapter),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box {
                    TextButton(onClick = { chapterMenuOpen = true }) {
                        Text(
                            text = if (chapterId == null) {
                                stringResource(R.string.outline_chapter_none)
                            } else {
                                selectedChapterTitle
                            },
                        )
                    }
                    // Expressive 菜单：不关联与各章节同组，当前绑定章节带选中态。
                    val chapterItemCount = chapters.size + 1
                    ExpressiveMenuSheet(expanded = chapterMenuOpen, onDismissRequest = { chapterMenuOpen = false }) {
                        ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                            ExpressiveMenuSelectableItem(
                                selected = chapterId == null,
                                onClick = {
                                    chapterMenuOpen = false
                                    onChapterChange(null)
                                },
                                text = { Text(text = stringResource(R.string.outline_chapter_none)) },
                                shapes = MenuDefaults.itemShape(0, chapterItemCount),
                            )
                            chapters.forEachIndexed { index, chapter ->
                                ExpressiveMenuSelectableItem(
                                    selected = chapterId == chapter.id,
                                    onClick = {
                                        chapterMenuOpen = false
                                        onChapterChange(chapter.id)
                                    },
                                    text = {
                                        Text(
                                            text = chapter.title.takeIf { it.isNotBlank() } ?: untitledLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    shapes = MenuDefaults.itemShape(index + 1, chapterItemCount),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}
