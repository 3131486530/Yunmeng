package com.Yunmeng.love.feature.editor

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
 * 底部阴影带的高度。
 *
 * 章节行之间是紧贴的，Surface 的 elevation 投影一投出来就被下一行的不透明底色整段盖掉，
 * 所以静止时只有末章行看得见底部阴影。这条带改成按需绘制：静止时只挂在末章行下沿
 * （上沿最深、下沿完全透明，渐隐融进下面的留白，不是实心长方块），
 * 拖动时被拎起的那一行才补上同一条带，跟着行走；其余章节平时不画、也不占高度，
 * 行距与加阴影之前一致。
 */
private val ChapterRowShadowHeight = 8.dp

/**
 * 拖动到列表上下边缘多少距离之内，列表开始自己滚。
 *
 * 章节多到一屏装不下时，光靠手指拖是拖不到屏幕外那几章的，必须让列表跟着走。
 */
private val ChapterDragAutoScrollEdge = 72.dp

/**
 * 贴到最边缘时每帧最多滚多远。
 *
 * 按指针深入边缘区的比例在 0 到这个值之间取，越靠边滚得越快，不会一贴边就窜一大段。
 */
private val ChapterDragAutoScrollStep = 6.dp

/**
 * 跨行反馈的最小间隔。快拖时一路跨很多行，不节流会连成一串震动。
 */
private const val ChapterDragHapticIntervalMillis = 70L

/**
 * 落位改判的滞回带。
 *
 * 指针正好压在两行交界处时，手指一两像素的浮动就会让命中的行在上下两行之间来回翻，
 * 目标槽位跟着来回改，整列让位的行就在「让」和「回来」之间反复跳——这是最容易被看成
 * 晃动闪烁的一处。改判必须越过当前目标行的边界这么远才算数，交界附近的小抖动直接被吃掉。
 */
private val ChapterDragHysteresis = 10.dp

/**
 * 指针贴到边缘之后，等这么久才开始让列表滚。
 *
 * 快速划过边缘、或者只是把某一行往边上带一下就松手，不该让列表跟着跑一段。
 */
private const val ChapterDragAutoScrollDelayNanos = 80_000_000L

/**
 * 让位行从原位滑到让出的那格要用的时长。
 *
 * 以前让位是一帧的事：指针跨过一行，那一行瞬间错开一整行高。整列在几十毫秒里"哔"地跳一格，
 * 看着就是闪。这里给让位补一小段插值，手指推动、行被推开的顺序感是连续的。
 * 只影响绘制（translationY），不影响布局与落位判定，所以动画再慢也不会算错槽位。
 */
private const val ChapterShiftAnimNanos = 110_000_000L

/**
 * 松手后把被拖行滑进目标槽位要用的时长。
 *
 * 之前松手是当场把位移校到槽位（等于瞬移半行），再立刻提交顺序；位置是对的，
 * 但看着像被"啪"一下贴上去。这里改成从松手位置滑到槽位，滑完再提交顺序，
 * 顺序一生效、位移同时清零，视觉正好接在动画终点上，中间没有跳。
 */
private const val ChapterDragSettleAnimNanos = 130_000_000L

/**
 * 拎起/放下时那道 8dp 投影的渐变时长。投影从 0 直接变到 8dp 会硬闪一下。
 */
private const val ChapterDragLiftMillis = 100

/**
 * 落位动画之后等新顺序回来的上限。超过就无条件收尾，不让列表卡在过渡态。
 */
private const val ChapterSettleWatchdogMillis = 600L

/**
 * 收尾时把落位行补进可见范围的那段滚动时长。走 tween 而不是默认 spring，
 * 避免贴边时先冲过一点再弹回来——那一下回吐很容易被看成抖动。
 */
private const val ChapterScrollFinishMillis = 180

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
    val density = LocalDensity.current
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
    // 被拖行当前相对自己布局位置的位移（像素）。跟手与边缘滚动补偿都只改这一个值。
    // 之前用「指针位 - 起点位」现算平移量、滚动时去改起点位做补偿，一帧内要写两处状态，
    // 两笔写入不保证同时可见，绘制那一帧会拿到半新半旧的组合，行看着就是抖一下。
    var dragTranslateY by remember { mutableStateOf(0f) }
    var dragPointerY by remember { mutableStateOf(0f) }
    var dragStepPx by remember { mutableStateOf(0f) }

    // 拖动回调要读「当下」的章节顺序：pointerInput 的闭包只在 key（章节数）变化时重建，
    // 列表内容变了而数量没变时，闭包里引用的 chapters 还是首次组合那一份旧列表，
    // 长按命中的下标套到 id 上就落到别的章节去（按住第 9 章却第 6 章浮起来）。
    // 统一从这个状态读最新顺序。
    val latestChapters = rememberUpdatedState(chapters)

    // 松手之后、新顺序推上来之前的过渡态：拖行保持停在目标槽位、其余行保持让位，
    // 等 ViewModel 把重排后的顺序发过来再一次性收尾。直接复位会先弹回原位再被重排，
    // 中间那一两帧回弹就是「晃一下」的来源。
    var settlingId by remember { mutableStateOf(-1L) }
    var settlingFrom by remember { mutableIntStateOf(-1) }
    // 松手那一刻的落位动画参数：滑到哪、以及滑完再提交给谁
    var settleAnimTarget by remember { mutableStateOf(0f) }
    var settlePendingTo by remember { mutableIntStateOf(-1) }

    fun indexAtPointer(y: Float): Int {
        val items = listState.layoutInfo.visibleItemsInfo
        if (items.isEmpty()) return -1
        val lastIndex = latestChapters.value.lastIndex.coerceAtLeast(0)
        // 章节列表只装章节，没有额外的末端占位项，落位直接夹回真实的章节下标
        val hit = items.firstOrNull { y >= it.offset && y < it.offset + it.size }
        // 指针越过首行/末行时贴边落位，避免拖出列表就丢掉目标
        val raw = (hit?.index ?: if (y < items.first().offset) items.first().index else items.last().index)
            .coerceIn(0, lastIndex)
        // 还没有目标（刚拎起来）时直接采用；已经有一个目标之后，改判要越过它的边界一段才算数，
        // 交界处一两像素的浮动不会让目标来回翻，让位的那些行就不会自己一上一下地跳。
        val current = dragTargetIndex
        if (current < 0 || raw == current) return raw
        val currentItem = items.firstOrNull { it.index == current } ?: return raw
        val hysteresisPx = with(density) { ChapterDragHysteresis.toPx() }
        val movingDown = raw > current
        val boundary = if (movingDown) currentItem.offset + currentItem.size else currentItem.offset
        val crossed = if (movingDown) y > boundary + hysteresisPx else y < boundary - hysteresisPx
        return if (crossed) raw else current
    }

    // 落位只在指针下的行换了的时候才更新一次；跨过一行给一次很轻的反馈，
    // 手指上能感觉到插到第几章之间了，快拖时按 70ms 节流，不会连成一串嗡嗡响。
    var lastHapticAt by remember { mutableStateOf(0L) }

    fun updateDragTarget(y: Float) {
        val target = indexAtPointer(y)
        if (target < 0 || target == dragTargetIndex) return
        dragTargetIndex = target
        val now = System.currentTimeMillis()
        if (now - lastHapticAt >= ChapterDragHapticIntervalMillis) {
            lastHapticAt = now
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun resetDrag() {
        draggingIndex = -1
        draggingId = -1L
        dragTargetIndex = -1
        dragTranslateY = 0f
        dragPointerY = 0f
        dragStepPx = 0f
        settlingId = -1L
        settlingFrom = -1
        settleAnimTarget = 0f
        settlePendingTo = -1
    }

    // 松手：先算清要滑到哪，剩下的交给下面的落位动画。
    // 一路改过三版：最早是悬在指针处等新顺序推上来，中间几十毫秒「悬空」再被拽到槽位；
    // 上一版反过来，当场把位移校到槽位再立刻提交，位置对了但那半行是瞬移过去的，像被「啪」地贴上；
    // 这一版补上中间这段：从松手位置滑到槽位，滑到位再把顺序交给 ViewModel。
    // 新顺序一生效，布局位置本来就在这个槽位，位移清零与换位同帧，视觉正好接在动画终点。
    fun settleDrag() {
        val from = draggingIndex
        val to = dragTargetIndex
        val last = latestChapters.value.lastIndex
        if (from < 0 || to < 0 || from == to) {
            resetDrag()
            return
        }
        if (from > last || to > last) {
            resetDrag()
            return
        }
        val info = listState.layoutInfo
        val startOffset = info.visibleItemsInfo.firstOrNull { it.index == from }?.offset
        val targetOffset = info.visibleItemsInfo.firstOrNull { it.index == to }?.offset
        settleAnimTarget = if (startOffset != null && targetOffset != null) {
            // 两端都还看得见就按实测位置对齐顶边，行高不等（章节名折行）也不会错位
            (targetOffset - startOffset).toFloat()
        } else {
            // 目标行已经滚出视口时按让位步长估算，至少不会缩回原位
            (to - from) * dragStepPx
        }
        settlePendingTo = to
        settlingId = draggingId
        settlingFrom = from
    }

    // 新顺序到位后收尾：被拖行已经落到新槽位，这时再把拖动位移清零，位置是接上的，看不出跳。
    // 顺带兜一下可见性：拖到边缘自动滚过之后，落位的那一行可能刚好卡在视口边上，
    // 收尾把它滚进来，松手就能直接确认最终插到了第几章。
    LaunchedEffect(chapters) {
        if (settlingId < 0L) return@LaunchedEffect
        val landed = chapters.indexOfFirst { it.id == settlingId }
        if (landed < 0 || landed == settlingFrom) return@LaunchedEffect
        val info = listState.layoutInfo
        val visible = info.visibleItemsInfo.firstOrNull { it.index == landed }
        resetDrag()
        // 落位那一行卡在视口边上时（边缘自动滚过之后常见）把它补齐进来看得见就行。
        // 这里以前一律 animateScrollToItem，等于把这行顶到列表最上面：本来只差几像素，
        // 松手瞬间列表也要整段滑一下，那一下突兀的滑动很扎眼。改成只补最短的距离。
        val shortfall = when {
            visible == null -> 0
            visible.offset < info.viewportStartOffset -> visible.offset - info.viewportStartOffset
            visible.offset + visible.size > info.viewportEndOffset ->
                visible.offset + visible.size - info.viewportEndOffset
            else -> 0
        }
        when {
            // 整行都滚没了，只能按槽位把它拉回来
            visible == null -> listState.animateScrollToItem(landed)
            // 默认的 spring 收尾会带一点回弹，落位行贴边时那一小段回吐看着像抖，这里换成匀速减速
            shortfall != 0 -> listState.animateScrollBy(
                shortfall.toFloat(),
                tween(durationMillis = ChapterScrollFinishMillis, easing = LinearOutSlowInEasing),
            )
        }
    }

    // 落位动画：松手之后把被拖行从当前位置滑进目标槽位，滑完再把顺序交给 ViewModel。
    // 顺序一换、位移清零，两者同帧，视觉正好接在动画终点上，所以看不到跳。
    // 提交后还要兜一手：万一顺序没变（落库失败、或这次移动被忽略），不能让列表一直停在过渡态。
    LaunchedEffect(settlingId, settlingFrom) {
        if (settlingId < 0L) return@LaunchedEffect
        val to = settlePendingTo
        if (to < 0) {
            resetDrag()
            return@LaunchedEffect
        }
        // 松手时的手势已经结束，这里读到的就是抬手指那一刻的位移，中途不会再有别的写入
        val from = dragTranslateY
        val target = settleAnimTarget
        if (from != target) {
            val start = withFrameNanos { it }
            while (true) {
                val frame = withFrameNanos { it }
                val t = ((frame - start) / ChapterDragSettleAnimNanos.toFloat()).coerceIn(0f, 1f)
                // 先快后慢：抬手那一下行还有惯性，收尾要软，不能急停
                val eased = 1f - (1f - t) * (1f - t) * (1f - t)
                dragTranslateY = from + (target - from) * eased
                if (t >= 1f) break
            }
            dragTranslateY = target
        }
        onMoveChapter(settlingFrom, to)
        delay(ChapterSettleWatchdogMillis)
        // 走到这里说明新顺序没回来（顺序没变就不会触发下面的收尾），直接复位
        if (settlingId >= 0L) resetDrag()
    }

    // 拖动途中抽屉被关掉（点遮罩、返回键、右滑收起）时把拖动状态清干净：
    // 手势中断不一定走 onDragCancel，留着 draggingId 下次拉开目录会有一行凭空浮着。
    LaunchedEffect(isOpen) {
        if (!isOpen) resetDrag()
    }

    // 指针贴到列表上下边缘就让列表自己滚：章节多到一屏放不下时，只靠手指是拖不到屏幕外那几章的。
    // 滚动只在「被拖行本身还在可见项里」的时候做——它的原槽位一旦被滚出视口，LazyColumn 会把这一行
    // 回收掉，拎起来的那一行就凭空消失。拿这个条件当天然的刹车：既能把后面的章节一段段滚进视野，
    // 又不会把被拖行弄丢。列表滚了多少，就给拖行的位移补回多少，拖行才始终黏在手指下面。
    LaunchedEffect(draggingId, settlingId) {
        // 松手之后（settlingId 已置）立刻停手：这时指针多半还压在边缘区里，
        // 继续滚会让列表在等落库的那几十毫秒里接着往下跑，看上去就是松开手指列表自己还在动。
        if (draggingId < 0L || settlingId >= 0L) return@LaunchedEffect
        val edgePx = with(density) { ChapterDragAutoScrollEdge.toPx() }
        val maxStepPx = with(density) { ChapterDragAutoScrollStep.toPx() }
        var edgeSince = -1L
        while (true) {
            // 取当帧时间戳，用来算贴边已经按住多久
            val frame = withFrameNanos { it }
            val info = listState.layoutInfo
            val viewportHeight = info.viewportSize.height
            if (viewportHeight <= 0) continue
            val y = dragPointerY
            // 越往边缘深入滚得越快，离开边缘区立刻停，手感是渐进的而不是开关式
            val step = when {
                y < edgePx -> -maxStepPx * ((edgePx - y) / edgePx).coerceIn(0f, 1f)
                y > viewportHeight - edgePx ->
                    maxStepPx * ((y - (viewportHeight - edgePx)) / edgePx).coerceIn(0f, 1f)
                else -> 0f
            }
            if (step == 0f) {
                edgeSince = -1L
                continue
            }
            // 贴边先按住一小会儿：快速擦过边缘不该让列表跟着窜
            if (edgeSince < 0L) edgeSince = frame
            if (frame - edgeSince < ChapterDragAutoScrollDelayNanos) continue
            if (info.visibleItemsInfo.none { it.index == draggingIndex }) continue
            val scrolled = listState.scrollBy(step)
            if (scrolled != 0f) {
                // 列表往上滚了 scrolled，行的布局位置就上移了这么多，位移补回同样的量，
                // 行在屏幕上才纹丝不动地黏在手指下面
                dragTranslateY += scrolled
                // 列表滚过之后指针底下换了一行，落位要跟着重算，否则松手插到旧位置去
                updateDragTarget(dragPointerY)
            }
        }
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
                                val current = latestChapters.value
                                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                    offset.y.toInt() in item.offset until (item.offset + item.size)
                                }
                                // 只有一章时排序没有意义，长按不接管，免得拎起来又放回原处
                                if (hit != null && hit.index <= current.lastIndex && current.size > 1) {
                                    // 新的一次拖动直接覆盖上一次的过渡态，避免旧收尾把新拖动清掉
                                    settlingId = -1L
                                    settlingFrom = -1
                                    draggingIndex = hit.index
                                    draggingId = current.getOrNull(hit.index)?.id ?: -1L
                                    dragTargetIndex = hit.index
                                    dragTranslateY = 0f
                                    dragPointerY = offset.y
                                    dragStepPx = hit.size.toFloat()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            },
                            onDrag = { change, amount ->
                                if (draggingIndex >= 0) {
                                    change.consume()
                                    dragPointerY += amount.y
                                    dragTranslateY += amount.y
                                    updateDragTarget(dragPointerY)
                                }
                            },
                            onDragEnd = { settleDrag() },
                            onDragCancel = { resetDrag() },
                        )
                    },
                // 列表底部给导航条留白。每行的阴影带只在行内，不会漏到这一段留白上。
                contentPadding = PaddingValues(bottom = navBarBottom),
            ) {
                itemsIndexed(items = chapters, key = { _, chapter -> chapter.id }) { index, chapter ->
                    ChapterDirectoryRow(
                        chapter = chapter,
                        isCurrent = chapter.id == currentChapterId,
                        // 按 id 判定被拖行：顺序换过之后下标会变，id 不会
                        isDragging = draggingId >= 0L && chapter.id == draggingId,
                        // 手上有没有拎着行。false 时位移必须同帧归零：那时顺序已经换过，
                        // 行的布局位置本身就在新槽位，再补一段动画就是多出来的一跳
                        dragActive = draggingId >= 0L,
                        // 只有末章静止时带底部阴影，其余章节只在自己被拖动时才显示
                        isLast = index == chapters.lastIndex,
                        // 拖行跟手的位移放绘制期读，拖动过程中不触发任何一行重组
                        dragTranslateProvider = { dragTranslateY },
                        // 让位目标准入组合参数：它只在指针跨行时变，那本来就是该动的行
                        shiftTarget = when {
                            draggingIndex < 0 -> 0f
                            index == draggingIndex -> 0f
                            index > draggingIndex && index <= dragTargetIndex -> -dragStepPx
                            index < draggingIndex && index >= dragTargetIndex -> dragStepPx
                            else -> 0f
                        },
                        onClick = { onOpenChapter(chapter.id) },
                        onDelete = { onDeleteChapter(chapter) },
                    )
                }

            }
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
    // 手上有没有拎着行。为 false 时本行位移必须同帧归零
    dragActive: Boolean,
    isLast: Boolean,
    // 被拖行跟手位移，绘制期读取，不重组
    dragTranslateProvider: () -> Float,
    // 让位目标：0、让开一格；拖动开始/结束时整体归零
    shiftTarget: Float,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    // 让位不再是一帧的事：指针跨过一行时，这一行从当前位移滑到让出的那格。
    // 以前是瞬间错开一整行高，整列"哔"地跳一格，最容易被看成闪；补上这一小段之后，
    // 手指推动、行被推开的顺序感是连着的。动画只作用在 translationY 上、不动布局，
    // 所以落位判定（读 layoutInfo）与滞回边界完全不受它影响，两者不会互相追着抖。
    val shiftValue = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(dragActive, shiftTarget) {
        if (!dragActive) {
            // 这时的顺序已经换过了，本行的布局位置本身就在新槽位，位移直接归零才是对的；
            // 这里再补一段动画，等于在正确位置上多滑一下，反而是一跳
            shiftValue.floatValue = 0f
            return@LaunchedEffect
        }
        val start = shiftValue.floatValue
        if (start == shiftTarget) return@LaunchedEffect
        val first = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            val t = ((frame - first) / ChapterShiftAnimNanos.toFloat()).coerceIn(0f, 1f)
            val eased = 1f - (1f - t) * (1f - t)
            shiftValue.floatValue = start + (shiftTarget - start) * eased
            if (t >= 1f) break
        }
        shiftValue.floatValue = shiftTarget
    }

    // 拎起、放下时那道 8dp 投影渐入渐出：从 0 直接跳到 8dp 会硬闪一下
    val dragShadow by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 0.dp,
        animationSpec = tween(durationMillis = ChapterDragLiftMillis),
    )

    // 底部渐隐暗带只挂在末章下沿（融进下方留白）；其余章节静止时没有这道带，
    // 拖动时靠 Surface 的 8dp elevation 投影露出上沿与下沿阴影。
    // 带的高度只跟 isLast 走、不跟 isDragging 变，拖动开始时行高不会突然多 8dp，
    // 让位步长（实测 hit.size）与实际行距始终一致，不会抖。
    val showBottomShadow = isLast
    val shadowTop = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // 拖动中的行压过邻行，投影才不会被下一行盖住
            .zIndex(if (isDragging) 1f else 0f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 行和它下面那条阴影带一起搬：拖动时阴影跟着行走，不会留在原位
                .graphicsLayer {
                    translationY = when {
                        // 拖动结束：布局位置已经是新槽位，位移必须当场为 0
                        !dragActive -> 0f
                        isDragging -> dragTranslateProvider()
                        // 让位行走平滑插值，不再一帧错位
                        else -> shiftValue.floatValue
                    }
                }
                // 末章底部那条渐隐暗带画在行下沿之外，不占布局高度：
                // 所有章节行等高，拖动让位步长（实测行高）与实际行距一致，跨章拖动不累积误差。
                .drawWithContent {
                    drawContent()
                    if (showBottomShadow) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(shadowTop, shadowTop.copy(alpha = 0f)),
                            ),
                            topLeft = Offset(0f, size.height),
                            size = Size(size.width, ChapterRowShadowHeight.toPx()),
                        )
                    }
                },
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    // 只定下限：章节名折行时行高跟着文字涨，分割线不会压到第二行上
                    .heightIn(min = ChapterRowHeight),
                shape = RectangleShape,
                // 拎起来的那一行单独换个底色：它此刻既不在原来的槽位，
                // 也不代表正在读的那一章，与「当前章」的 primaryContainer 分开，一眼能看出手上拎的是谁
                color = when {
                    isDragging -> if (isCurrent) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                    isCurrent -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surface
                },
                tonalElevation = 0.dp,
                // 被拎起来的行用真正的 8dp 投影，环绕整行、上沿下沿各露一道；
                // 平时的底部阴影交给下面那条渐变带，走 elevation 只会投出一块硬边方块
                shadowElevation = dragShadow,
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
}
