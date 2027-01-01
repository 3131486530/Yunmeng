package com.Yunmeng.love.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.Yunmeng.love.R
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.statusBarKeepHeight
import kotlinx.coroutines.delay

/**
 * 目录里一行章节的最小行高。
 *
 * 章节名允许折行，实际行高由文字行数撑开，这里只兜住一行的情况；
 * 拖动让位的步长取实测行高（`hit.size`），所以不再需要给每行定死高度。
 */
private val ChapterRowHeight = 52.dp

/**
 * 编辑器右侧滑出的章节目录栏。
 *
 * 样式与顶部工具栏同一套：直角、surface 同色、无圆角色块，标题行照 KakuyomuCompactTopBar
 * 的排版做（作品名 + 右侧图标动作，不再放章节数、字数那行统计小字），下面一行一个章节，用 1dp 分割线隔开。
 *
 * 长按拖动排序按「插入」语义走：拖动中实时算出指针落在哪一行，被拖行跟手、被跨过的行整段让位，
 * 松手时把被拖章节插到目标位置，其余章节顺移，不做两章对调。
 */
@Composable
fun EditorChapterDrawer(
    novelTitle: String,
    chapters: List<ChapterEntity>,
    currentChapterId: Long,
    onOpenChapter: (Long) -> Unit,
    onDeleteChapter: (ChapterEntity) -> Unit,
    onMoveChapter: (fromIndex: Int, toIndex: Int) -> Unit,
    onNewChapter: () -> Unit,
    modifier: Modifier = Modifier,
    isOpen: Boolean = false,
) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    // 最后一行章节下面留出系统导航条的高度：末章底部那道投影落在这一段留白上，不压在导航条上
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 状态栏那一条的高度：隐藏开关只把时间、电量这些信息隐掉，高度留着，
    // 书名行照旧从状态栏下面开始，和章节编辑器顶栏保持同一条基线
    val statusBarTop = statusBarKeepHeight()

    // 每次拉开目录都落在当前章节上：从书架续写回到上次那一章之后，侧滑栏一拉就能直接看到它，
    // 不用从头往下翻。已经在可见范围内的不动，免得每次打开都平白跳一下；
    // 列表还没测量出可见项时 scrollToItem 只记下目标下标，等首屏布局出来自己生效。
    LaunchedEffect(isOpen, currentChapterId, chapters.size) {
        if (!isOpen) return@LaunchedEffect
        val index = chapters.indexOfFirst { it.id == currentChapterId }
        if (index < 0) return@LaunchedEffect
        val info = listState.layoutInfo
        val visible = info.visibleItemsInfo.firstOrNull { it.index == index }
        val fullyVisible = visible != null &&
            visible.offset >= info.viewportStartOffset &&
            visible.offset + visible.size <= info.viewportEndOffset
        if (!fullyVisible) listState.scrollToItem(index)
    }

    // 拖动期间只改这几个状态：被拖行下标、被拖行 id、指针当前位置、目标插槽下标。全程不落库。
    // 拖行身份用 id 记而不是只用下标：松手落库后列表顺序会换一遍，下标跟着变，
    // 只认下标的话重排后的那一帧会把别的行当成被拖行，看上去就是闪。
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var draggingId by remember { mutableStateOf(-1L) }
    var dragTargetIndex by remember { mutableIntStateOf(-1) }
    var dragStartY by remember { mutableStateOf(0f) }
    var dragPointerY by remember { mutableStateOf(0f) }
    var dragStepPx by remember { mutableStateOf(0f) }

    // 松手之后、新顺序推上来之前的过渡态：拖行保持停在目标槽位、其余行保持让位，
    // 等 ViewModel 把重排后的顺序发过来再一次性收尾。直接复位会先弹回原位再被重排，
    // 中间那一两帧回弹就是「晃一下」的来源。
    var settlingId by remember { mutableStateOf(-1L) }
    var settlingFrom by remember { mutableIntStateOf(-1) }

    fun indexAtPointer(y: Float): Int {
        val items = listState.layoutInfo.visibleItemsInfo
        if (items.isEmpty()) return -1
        // 章节列表只装章节，没有额外的末端占位项，落位直接夹回真实的章节下标
        items.firstOrNull { y >= it.offset && y < it.offset + it.size }?.let {
            return it.index.coerceIn(0, chapters.lastIndex.coerceAtLeast(0))
        }
        // 指针越过首行/末行时贴边落位，避免拖出列表就丢掉目标
        val edge = if (y < items.first().offset) items.first().index else items.last().index
        return edge.coerceIn(0, chapters.lastIndex.coerceAtLeast(0))
    }

    fun resetDrag() {
        draggingIndex = -1
        draggingId = -1L
        dragTargetIndex = -1
        dragStartY = 0f
        dragPointerY = 0f
        dragStepPx = 0f
        settlingId = -1L
        settlingFrom = -1
    }

    // 松手：先把目标顺序交给 ViewModel 去落库，视觉上原地钉住不再动，等新顺序生效再收尾。
    fun settleDrag() {
        val from = draggingIndex
        val to = dragTargetIndex
        if (from < 0 || to < 0 || from == to) {
            resetDrag()
            return
        }
        if (from > chapters.lastIndex || to > chapters.lastIndex) {
            resetDrag()
            return
        }
        settlingId = draggingId
        settlingFrom = from
        onMoveChapter(from, to)
    }

    // 新顺序到位后收尾：被拖行已经落到新槽位，这时再把拖动位移清零，位置是接上的，看不出跳。
    LaunchedEffect(chapters) {
        if (settlingId < 0L) return@LaunchedEffect
        val landed = chapters.indexOfFirst { it.id == settlingId }
        if (landed >= 0 && landed != settlingFrom) resetDrag()
    }

    // 落库失败或顺序没变化时的兜底：最多钉 800ms，之后无条件收尾，不让列表卡在过渡态。
    LaunchedEffect(settlingId, settlingFrom) {
        if (settlingId < 0L) return@LaunchedEffect
        delay(800L)
        if (settlingId >= 0L) resetDrag()
    }

    Column(modifier = modifier.fillMaxSize()) {
        // 标题行直接复用章节编辑器那根顶栏组件：行高、内边距、按钮尺寸、文字排版全同源，
        // 抽屉拉开时书名行和编辑器顶栏必然等高对齐。
        // 这一层保留底部投影：书名行和下面的章节列表之间靠一道 8dp 阴影分开，和章节编辑器顶栏
        // 底部那一道完全同源。向上溢出的一截由 statusBarCover 那层同色盖块压住（盖块画在顶栏
        // 之后、高度取固定状态栏高度），所以抽屉顶边不会出现横线；左右两侧的溢出落在面板内部，
        // 面板本身同色，看不出接缝。书名行带 zIndex(2f)，列表首行的不透明底色盖不掉这道阴影。
        // 书名行也不再显示「共 N 章 · M 字」那行小字：目录里要的是书名和章节，统计数字挤在书名下
        // 只会把标题行撑成两层，去掉之后书名行是干净的单行。
        KakuyomuCompactTopBar(
            title = novelTitle.ifBlank { stringResource(R.string.novel_untitled) },
            subtitle = null,
            // 目录里不看翻译额度，右侧只留一个新建章节
            showQuotaChip = false,
            titleRowHeight = EDITOR_TOP_BAR_ROW_HEIGHT,
            // 书名行上方那一截状态栏同色块也用固定高度，和编辑器顶栏完全一样
            statusBarCover = statusBarTop,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth().zIndex(2f),
            actions = {
                EditorIconButton(
                    icon = Icons.Filled.Add,
                    label = stringResource(R.string.writer_new_chapter),
                    onClick = onNewChapter,
                    buttonSize = 34.dp,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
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
                    // 列表压到书名行下面再画：书名行那层 8dp 投影是向下投的，只有书名行
                    // 后画（层级高于列表）时，这道阴影才落在章节列表首行之上看得见。
                    // 之前把 zIndex 挂在书名行组件传进去的 modifier 上没起作用——它落在组件
                    // 内部的 Surface 上，对列表这个兄弟节点无效，列表照样盖掉了这道阴影。
                    .zIndex(-1f)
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
                                    // 新的一次拖动直接覆盖上一次的过渡态，避免旧收尾把新拖动清掉
                                    settlingId = -1L
                                    settlingFrom = -1
                                    draggingIndex = hit.index
                                    draggingId = chapters.getOrNull(hit.index)?.id ?: -1L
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
                // 末章下面那段留给导航条的空白交回列表自己让：末章行的 8dp 投影落在这一段留白上，
                // 不压在导航条上。下面那段不透明遮断块再把溢出到留白里的投影盖掉，只留一条窄带。
                contentPadding = PaddingValues(bottom = navBarBottom),
            ) {
                itemsIndexed(items = chapters, key = { _, chapter -> chapter.id }) { index, chapter ->
                    ChapterDirectoryRow(
                        chapter = chapter,
                        isCurrent = chapter.id == currentChapterId,
                        // 按 id 判定被拖行：顺序换过之后下标会变，id 不会
                        isDragging = draggingId >= 0L && chapter.id == draggingId,
                        // 最底一章下沿要有一道和书名行同款的 8dp 分界阴影，只有末行带投影
                        isLast = index == chapters.lastIndex,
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

            // 末章行下沿那道光带：末章行的 8dp 投影整段落在列表底部的空白上（列表自己的
            // contentPadding 让出来的那一段），空白里没有文字、分割线、高亮去稀释它，
            // 同样是 8dp，看着就比书名行底部那道重。
            // 这里照书名行上面 statusBarCover 的做法反着来——在列表下方补一段不透明同色遮断块：
            // 它压在列表之上，把末章行向下溢出的投影整段盖掉；它自己再以 8dp 向上投影，
            // 只在末章行下沿露出一条窄带。于是末章这道光带变成「书名行投到列表首行」的镜像，
            // 参数同为 8dp，观感一致。高度取导航条那截，块与面板同色，不新增色块。
            // 空目录走上面的分支，这里不会在空态提示上多出孤立阴影。
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(navBarBottom.coerceAtLeast(8.dp))
                    .zIndex(1f),
                shape = RectangleShape,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                // 它只负责把导航条那截铺成不透明同色（顶栏上面 statusBarCover 的角色），
                // 自己不带投影——带了自己会再往上投一道，和末章行的窄带叠在一起又变重。
                shadowElevation = 0.dp,
            ) {}
        }
    }
}

/**
 * 目录里的一行：标题、删除入口；直角无圆角，行间用分割线隔开，长按后由外层列表接管拖动。
 *
 * 行首不再显示序号：章节标题本身已经带「第 N 章」，左边再挂一个数字既重复又挤掉标题宽度。
 */
@Composable
private fun ChapterDirectoryRow(
    chapter: ChapterEntity,
    isCurrent: Boolean,
    isDragging: Boolean,
    isLast: Boolean,
    dragTranslationProvider: () -> Float,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    // 末章行下沿的投影裁成一条窄带：外层先留出 8dp 余量（阴影就画在这 8dp 里），
    // 再把超出 8dp 的部分裁掉。这样它和顶栏下面那道一样，只在行下沿露出一条 8dp 的光带，
    // 不再整段铺在列表底部的空白上。拖动中的行不裁，上沿和下沿都要露出来。
    val rowWrapper = if (isLast && !isDragging) {
        Modifier.fillMaxWidth().clipToBounds().padding(bottom = 8.dp)
    } else {
        Modifier.fillMaxWidth()
    }

    Box(modifier = rowWrapper) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                // 只定下限：章节名折行时行高跟着文字涨，分割线不会压到第二行上
                .heightIn(min = ChapterRowHeight)
                .zIndex(if (isDragging) 1f else 0f)
                // 绘制阶段只搬位置：阴影、形状统一交给下面的 Surface，
                // 两处都设会在拖动起落时叠出双层投影，看上去是行自己在闪。
                .graphicsLayer {
                    translationY = dragTranslationProvider()
                },
            shape = RectangleShape,
            color = if (isCurrent) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
            // 两种行带投影，其余行不带：
            // 1) 末行：下沿 8dp，和书名行底部、编辑器顶栏底部同一个参数，章节不满一屏时也贴着这一行；
            // 2) 正被拖动的行：同样 8dp，投影环绕整行，上沿和下沿各露一道，行就像从列表里被拎起来。
            // 投影只在这一处设（Surface），拖动行的 graphicsLayer 里不再设第二层，
            // 两层叠在一起会在拖动起落时错位，看着就是行自己在闪。
            tonalElevation = 0.dp,
            shadowElevation = if (isDragging || isLast) 8.dp else 0.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 与分割线合起来正好是一行的高度；文字折行时这行自己往下长
                        .heightIn(min = ChapterRowHeight - 1.dp)
                        .clickable(onClick = onClick)
                        .padding(start = 16.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = chapter.title.ifBlank { stringResource(R.string.novel_untitled) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        // 长章节名折行显示，不再一行就砍断；行高由文字行数撑开
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 9.dp)
                            .padding(end = 4.dp),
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
}