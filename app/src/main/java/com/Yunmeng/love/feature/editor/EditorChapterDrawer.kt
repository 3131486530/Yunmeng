package com.Yunmeng.love.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.Yunmeng.love.R
import com.Yunmeng.love.core.database.entity.ChapterEntity
import kotlin.math.roundToInt

/** 目录里一行章节的固定高度：拖动落位按它换算行数，所以必须定死。 */
private val ChapterRowHeight = 46.dp

/** 行间距，拖动换算的步长是「行高 + 行距」。 */
private val ChapterRowGap = 4.dp

/**
 * 编辑器右侧滑出的章节目录栏。
 *
 * 结构照着纯纯写作的篇章面板做：顶部是作品名与统计，中间是章节列表，底部留大纲与白板入口。
 * 与旧目录页的区别只有两点：行尾不再挂阅读模式图标（阅读改由快捷功能栏进入），
 * 章节支持长按拖动排序——位置直接写回 position 列，创作台与阅读器看到的顺序立即一致。
 */
@Composable
fun EditorChapterDrawer(
    novelTitle: String,
    chapterCount: Int,
    totalWords: Int,
    chapters: List<ChapterEntity>,
    currentChapterId: Long,
    onOpenChapter: (Long) -> Unit,
    onDeleteChapter: (ChapterEntity) -> Unit,
    onMoveChapter: (fromIndex: Int, toIndex: Int) -> Unit,
    onNewChapter: () -> Unit,
    onOpenOutline: () -> Unit,
    onOpenGraph: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val stepPx = with(LocalDensity.current) { (ChapterRowHeight + ChapterRowGap).toPx() }

    // 拖动中的行下标与相对起始位置的累计位移：拖动全程只改这两个状态，不碰数据库
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableStateOf(0f) }

    fun settleDrag() {
        val from = draggingIndex
        val offset = dragOffset
        draggingIndex = -1
        dragOffset = 0f
        if (from < 0 || chapters.isEmpty() || stepPx <= 0f) return
        val target = (from + (offset / stepPx).roundToInt()).coerceIn(0, chapters.lastIndex)
        if (target != from) onMoveChapter(from, target)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 6.dp, top = 18.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = novelTitle.ifBlank { stringResource(R.string.novel_untitled) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.novel_meta, chapterCount, totalWords),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onNewChapter) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.writer_new_chapter),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Text(
            text = stringResource(R.string.editor_chapter_drag_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )

        if (chapters.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.writer_empty_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    // 长按整行才开始排序：按下先归列表滚动，超过长按时长才转成拖动
                    .pointerInput(chapters.size) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                    offset.y.toInt() in item.offset until (item.offset + item.size)
                                }
                                if (hit != null) {
                                    draggingIndex = hit.index
                                    dragOffset = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            },
                            onDrag = { change, amount ->
                                if (draggingIndex >= 0) {
                                    change.consume()
                                    dragOffset += amount.y
                                }
                            },
                            onDragEnd = { settleDrag() },
                            onDragCancel = {
                                draggingIndex = -1
                                dragOffset = 0f
                            },
                        )
                    },
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 8.dp),
            ) {
                itemsIndexed(items = chapters, key = { _, chapter -> chapter.id }) { index, chapter ->
                    ChapterDirectoryRow(
                        index = index,
                        chapter = chapter,
                        isCurrent = chapter.id == currentChapterId,
                        isDragging = index == draggingIndex,
                        // 位移只在绘制阶段读取，拖动过程中不触发重组
                        dragOffsetProvider = { if (index == draggingIndex) dragOffset else 0f },
                        onClick = { onOpenChapter(chapter.id) },
                        onDelete = { onDeleteChapter(chapter) },
                        spacing = ChapterRowGap,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            TextButton(onClick = onOpenOutline, modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.outline_entry), style = MaterialTheme.typography.labelLarge)
            }
            TextButton(onClick = onOpenGraph, modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.graph_entry), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** 目录里的一行：序号、标题、删除入口；长按后由外层列表接管拖动。 */
@Composable
private fun ChapterDirectoryRow(
    index: Int,
    chapter: ChapterEntity,
    isCurrent: Boolean,
    isDragging: Boolean,
    dragOffsetProvider: () -> Float,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    spacing: Dp,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = spacing)
            .height(ChapterRowHeight)
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationY = dragOffsetProvider()
                shadowElevation = if (isDragging) 8.dp.toPx() else 0f
            },
        shape = RoundedCornerShape(12.dp),
        color = if (isCurrent) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onClick)
                .padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = (index + 1).toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(20.dp),
            )
            Text(
                text = chapter.title.ifBlank { stringResource(R.string.novel_untitled) },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isCurrent) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 4.dp),
            )
            Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.writer_delete_chapter),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
