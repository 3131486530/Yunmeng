package com.Yunmeng.love.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.Yunmeng.love.R
import com.Yunmeng.love.core.database.entity.ChapterEntity

/** 目录里一行章节的高度：拖动让位的步长直接取自实测行高，所以这里只定排版。 */
private val ChapterRowHeight = 52.dp

/**
 * 书名行高度：与章节编辑器顶部工具栏的行高完全一致（34dp 按钮 + 上下各 2dp）。
 * 行高定死，书名行底部的 8dp 阴影才会落在和顶栏底边同一条水平线上，
 * 抽屉拉开时两块面板的底边对得齐。
 */
private val DrawerTitleRowHeight = 38.dp

/**
 * 编辑器右侧滑出的章节目录栏。
 *
 * 样式与顶部工具栏同一套：直角、surface 同色、无圆角色块，标题行照 KakuyomuCompactTopBar
 * 的排版做（作品名 + 统计小字 + 右侧图标动作），下面一行一个章节，用 1dp 分割线隔开。
 *
 * 长按拖动排序按「插入」语义走：拖动中实时算出指针落在哪一行，被拖行跟手、被跨过的行整段让位，
 * 松手时把被拖章节插到目标位置，其余章节顺移，不做两章对调。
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

    // 拖动期间只改这三个状态：被拖行下标、指针当前位置、目标插槽下标。全程不落库。
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragTargetIndex by remember { mutableIntStateOf(-1) }
    var dragStartY by remember { mutableStateOf(0f) }
    var dragPointerY by remember { mutableStateOf(0f) }
    var dragStepPx by remember { mutableStateOf(0f) }

    fun indexAtPointer(y: Float): Int {
        val items = listState.layoutInfo.visibleItemsInfo
        if (items.isEmpty()) return -1
        items.firstOrNull { y >= it.offset && y < it.offset + it.size }?.let { return it.index }
        // 指针越过首行/末行时贴边落位，避免拖出列表就丢掉目标
        return if (y < items.first().offset) items.first().index else items.last().index
    }

    fun resetDrag() {
        draggingIndex = -1
        dragTargetIndex = -1
        dragStartY = 0f
        dragPointerY = 0f
        dragStepPx = 0f
    }

    fun settleDrag() {
        val from = draggingIndex
        val to = dragTargetIndex
        resetDrag()
        if (from < 0 || to < 0 || from == to) return
        if (from > chapters.lastIndex || to > chapters.lastIndex) return
        onMoveChapter(from, to)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // 标题行照顶部工具栏：同样的 surface 底、8dp 阴影、直角，右侧只放一个图标动作。
        // 底铺到屏幕最顶，内容只避开状态栏，和章节编辑器顶栏一样与状态栏连成一体。
        // 下面的章节列表每一项都是不透明底色，同层按顺序绘制会把标题行底部的 8dp 阴影整个盖掉，
        // 所以这里把标题行提到列表之上绘制，底部阴影才和章节编辑器顶栏底部完全一致。
        Surface(
            modifier = Modifier.fillMaxWidth().zIndex(2f),
            shape = RectangleShape,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DrawerTitleRowHeight)
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = novelTitle.ifBlank { stringResource(R.string.novel_untitled) },
                        // 两行字要在 34dp 里一起站住，行高收到 18sp / 12sp，
                        // 总高才能和顶栏一样是 38dp
                        style = MaterialTheme.typography.titleMedium.copy(lineHeight = 18.sp),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.novel_meta, chapterCount, totalWords),
                        style = MaterialTheme.typography.labelSmall.copy(lineHeight = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                EditorIconButton(
                    icon = Icons.Filled.Add,
                    label = stringResource(R.string.writer_new_chapter),
                    onClick = onNewChapter,
                    buttonSize = 34.dp,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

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
                                if (hit != null && hit.index <= chapters.lastIndex) {
                                    draggingIndex = hit.index
                                    dragTargetIndex = hit.index
                                    dragStartY = offset.y
                                    dragPointerY = offset.y
                                    dragStepPx = hit.size.toFloat()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            },
                            onDrag = { change, amount ->
                                if (draggingIndex >= 0) {
                                    change.consume()
                                    dragPointerY += amount.y
                                    val target = indexAtPointer(dragPointerY)
                                    if (target >= 0) dragTargetIndex = target
                                }
                            },
                            onDragEnd = { settleDrag() },
                            onDragCancel = { resetDrag() },
                        )
                    },
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                itemsIndexed(items = chapters, key = { _, chapter -> chapter.id }) { index, chapter ->
                    ChapterDirectoryRow(
                        index = index,
                        chapter = chapter,
                        isCurrent = chapter.id == currentChapterId,
                        isDragging = index == draggingIndex,
                        // 位移与让位都在绘制阶段算，拖动过程中不触发重组
                        dragTranslationProvider = {
                            when {
                                draggingIndex < 0 -> 0f
                                index == draggingIndex -> dragPointerY - dragStartY
                                index > draggingIndex && index <= dragTargetIndex -> -dragStepPx
                                index < draggingIndex && index >= dragTargetIndex -> dragStepPx
                                else -> 0f
                            }
                        },
                        onClick = { onOpenChapter(chapter.id) },
                        onDelete = { onDeleteChapter(chapter) },
                    )
                }
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 8.dp, vertical = 2.dp),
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

/** 目录里的一行：序号、标题、删除入口；直角无圆角，行间用分割线隔开，长按后由外层列表接管拖动。 */
@Composable
private fun ChapterDirectoryRow(
    index: Int,
    chapter: ChapterEntity,
    isCurrent: Boolean,
    isDragging: Boolean,
    dragTranslationProvider: () -> Float,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(ChapterRowHeight)
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationY = dragTranslationProvider()
                shape = RectangleShape
                shadowElevation = if (isDragging) 8.dp.toPx() else 0f
            },
        shape = RectangleShape,
        color = if (isCurrent) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(onClick = onClick)
                    .padding(start = 16.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = (index + 1).toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(24.dp),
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
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )
        }
    }
}