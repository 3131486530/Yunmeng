/**
 * 图谱页的浮层与弹窗：连线提示条、缩放控件、选中面板、节点编辑对话框。
 * 各组件只通过参数与回调对外通信，不持有页面状态。
 */

package com.Yunmeng.love.feature.graph

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.GraphNodeEntity
import com.Yunmeng.love.ui.ExpressiveFloatingDialog
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuSelectableItem
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import kotlin.math.min

@Composable
internal fun LinkHintBar(modifier: Modifier = Modifier, onCancel: () -> Unit) {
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
internal fun ZoomControls(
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
internal fun SelectionPanel(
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
internal fun NodeEditorDialog(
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
