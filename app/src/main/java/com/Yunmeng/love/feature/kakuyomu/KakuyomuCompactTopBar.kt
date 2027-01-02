package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.Yunmeng.love.feature.editor.EditorIconButton
import androidx.compose.ui.res.stringResource
import com.Yunmeng.love.R
import com.Yunmeng.love.ui.statusBarKeepHeight

/**
 * 普通页面顶栏标题行的统一高度。
 *
 * 各页 actions 里的图标按钮一律按这个高度给尺寸，图标一律 24dp：
 * 以前顶栏行高在不同页面之间是三种取值——只用 EditorIconButton(34dp) 的页面是 38dp，
 * 直接写裸 IconButton 的页面被 Material3 的最小交互尺寸撑到 52dp，还有传了 titleRowHeight
 * 的编辑器顶栏是 38dp。同一套顶栏在不同页面里高度、按钮大小、按下手感都不一样。
 * 现在普通页面统一 40dp：触摸区就是一整块 40dp 见方（比 34dp 好按），
 * 又比 Material3 默认的 48dp 省下 8dp 高度，页面切换时顶栏不再上下跳。
 *
 * 编辑器顶栏与目录侧滑栏书名行不取这个值，它们传 [titleRowHeight] 固定 38dp 与抽屉对齐。
 */
internal val COMPACT_TOP_BAR_ROW_HEIGHT = 40.dp

/** 额度牌浮层与屏幕右边缘的距离（它是独立浮层，这个值只影响它自己的位置）。 */
private val QUOTA_CHIP_END_PADDING = 8.dp

/**
 * 全站统一的紧凑自绘固定头：与底部 CompactBottomBar 使用同一套阴影与层次，
 * 普通页面标题行高度 [COMPACT_TOP_BAR_ROW_HEIGHT]（40dp），非滚动区域可通过 [content] 插槽整体纳入同一 Surface。
 *
 * @param onBack 为 null 时不显示返回按钮（根页面使用）
 * @param subtitle 可选的第二行小字说明
 * @param showQuotaChip 是否在标题行右侧显示翻译额度牌：书架、章节编辑器与阅读模式这些
 * 沉浸窗口里不看额度，用它们自己的动作按钮占满这一行。
 * @param titleRowHeight 标题行的固定高度。不给时取 [COMPACT_TOP_BAR_ROW_HEIGHT]（40dp）：
 * 行内不留垂直内边距，图标按钮直接吃满 40dp，触摸区与行高同值。给值时行内上下各留 2dp，
 * 按钮尺寸随之收到 34dp，两行文字的行高也会一起收紧（18sp / 12sp）以放进这个高度；
 * 章节编辑器顶栏与目录侧滑栏书名行都传同一个常量，抽屉拉开时两者等高对齐。
 * @param statusBarCover 状态栏同色盖块的高度。默认取全站统一的状态栏让位高度
 * （[statusBarKeepHeight]，隐藏状态栏图标时也保留真实高度），所以任何页面、任何路由下
 * 那一条的高度和同色都是恒定的；显式传值时以自己的为准。
 * @param shadowElevation 顶栏自身的投影。默认与全站头部一致取 8dp；面板内部再嵌一层顶栏时
 * （例如目录侧滑栏的书名行）传 0dp，那一层不要再压出一道横线，和面板背景连成一片。
 */
@Composable
internal fun KakuyomuCompactTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    actions: @Composable () -> Unit = {},
    showQuotaChip: Boolean = true,
    titleRowHeight: Dp? = null,
    statusBarCover: Dp? = null,
    shadowElevation: Dp = 8.dp,
    content: @Composable ColumnScope.() -> Unit = {},
    /**
     * 标题区自定义内容：给标题本身高频变化的页面用（例如章节编辑器的实时字数）。
     *
     * 传了它就用它代替 [title] 的默认文本。区别在于重组范围：字数每敲一个键都会变，
     * 若由页面在自身上下文里读字数再当字符串传进来，整页（正文区、工具栏、抽屉内容）
     * 都会跟着每一次按键重组；放进这个插槽后，只有插槽自己那一小块跟着数字变。
     */
    titleContent: (@Composable () -> Unit)? = null,
) {
    // 状态栏区域与顶栏同色：顶栏自身绘制完成后，再用同色块向上覆盖状态栏那一段。
    // 同色块必须渲染在顶栏之后，否则顶栏 8dp 阴影向上溢出的一截会露在状态栏里，形成一道阴影线。
    // 同色块只做绘制位移（offset），不参与布局测量，页面位置不发生任何变化。
    // 盖块高度默认取全站统一定义的状态栏让位高度：隐藏状态栏图标后普通 insets 会归零，
    // 若这里直接读 insets，书架上那一条同色会一起消失、顶栏阴影露到屏幕顶；
    // 更要紧的是路由之间不能出现两种取值，否则转场里状态栏那一条会一有一无。
    val statusBarTop = statusBarCover ?: statusBarKeepHeight()
    // 额度牌不再占顶栏的高度：它悬浮在顶部工具栏右下角，只在绘制层叠上去、不参与任何测量。
    // 早先是在标题行顶上让出一条 16dp 窄带给它，代价是整个顶栏厚一截；现在牌子挂在右下角，
    // 顶栏厚度回到只有标题行（外加各页自己的 content），标题与按钮的位置都不受它影响。
    val quotaShown = showQuotaChip && rememberTranslateQuotaShown()
    // 标题行高度与行内按钮尺寸只有这一份口径：页面只管给标题和 actions，不再各自传 34.dp。
    // 普通页面不留垂直内边距，按钮吃满 40dp 行高；传了 titleRowHeight 的编辑器顶栏仍留 2dp、
    // 按钮 34dp，与目录侧滑栏书名行保持原来的等高关系。
    val rowHeight = titleRowHeight ?: COMPACT_TOP_BAR_ROW_HEIGHT
    val rowVerticalPadding = if (titleRowHeight != null) 2.dp else 0.dp
    val actionSize = rowHeight - rowVerticalPadding * 2
    // 普通页面只给最小高度：行内按钮吃满 40dp，页面在 actions 里放多行芯片时整行可以跟着长高，
    // 不会被写死的高度裁掉一截（出版信息页的题材/种类芯片、赛事页的年份筛选都属于这一类）。
    // 传了 titleRowHeight 的编辑器顶栏与目录侧滑栏书名行必须严格等高，仍然写死高度。
    val rowHeightModifier = if (titleRowHeight != null) {
        Modifier.height(titleRowHeight)
    } else {
        Modifier.heightIn(min = rowHeight)
    }
    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = 0.dp,
            shadowElevation = shadowElevation,
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 行高给定时固定下来，按钮与标题在同一个高度里垂直居中；
                    // 章节编辑器顶栏与目录侧滑栏书名行传的是同一个常量，抽屉拉开时两者底边齐平。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(rowHeightModifier)
                            .padding(
                                start = 4.dp,
                                end = 4.dp,
                                top = rowVerticalPadding,
                                bottom = rowVerticalPadding,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onBack != null) {
                            EditorIconButton(
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                label = stringResource(R.string.action_back),
                                onClick = onBack,
                                buttonSize = actionSize,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            // 自定义标题走插槽：高频变化的标题只重组它自己，不会带整页一起重组
                            if (titleContent != null) {
                                titleContent()
                            } else {
                                CompactTopBarTitleText(title = title, titleRowHeight = titleRowHeight)
                            }
                            if (subtitle != null) {
                                Text(
                                    text = subtitle,
                                    // 标题与副标题之间只留 1dp：两行字的行高（20sp / 12sp）已经收紧，
                                    // 再拉开就成了两块互不相干的文字，标题也不再是这一行的主角。
                                    modifier = Modifier.padding(top = 1.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        // 高度跟随行内的按钮尺寸：普通页面 40dp，编辑器顶栏 34dp。
                        // 用 heightIn 而不是固定高度，页面在 actions 里放 ButtonGroup 之类的整块控件时自适应撑开，不裁切。
                        Box(
                            modifier = Modifier.heightIn(min = actionSize),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // 额度牌不再排在这里。它一进这条 Row 就必然占掉一截宽度，Title 的
                                // weight(1f) 就少一截——「返回 + 标题 + 评论 + 目录」本来就紧的轻小说
                                // 页面里，那就是标题被压短、按钮被挤扁。现在它彻底搬出顶栏，
                                // 变成窗口级独立浮层（Popup）挂在顶栏右下角外侧，这一行只剩标题与各页
                                // actions，宽度关系回到没有额度牌的样子。
                                actions()
                            }
                        }
                    }
                    content()
                }
            }
        }
        // 额度牌彻底脱离顶部工具栏：它不再是顶栏布局里的任何一层，而是独立的窗口级浮层
        // （Popup），锚定在顶栏右下角、压在顶栏下沿上，一半在顶栏内侧、一半探出到顶栏外面。
        // 这样做才真正独立：不参与顶栏测量、不被顶栏 Surface 的圆角与裁剪影响、
        // 不会被后面绘制的页面内容盖住，也不占用顶栏的任何宽度与高度。
        if (quotaShown) {
            val endPaddingPx = with(LocalDensity.current) { QUOTA_CHIP_END_PADDING.roundToPx() }
            val positionProvider = remember(endPaddingPx) {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect,
                        windowSize: IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: IntSize,
                    ): IntOffset {
                        // 右下角底部：右边缘留 QUOTA_CHIP_END_PADDING，底边压在顶栏下沿上（一半探出）。
                        val x = anchorBounds.right - popupContentSize.width - endPaddingPx
                        val y = anchorBounds.bottom - popupContentSize.height / 2
                        return IntOffset(x, y)
                    }
                }
            }
            Popup(
                popupPositionProvider = positionProvider,
                properties = PopupProperties(
                    focusable = false,
                    dismissOnClickOutside = false,
                    dismissOnBackPress = false,
                ),
            ) {
                TranslateQuotaChip()
            }
        }
        if (statusBarTop > 0.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTop)
                    .offset(y = -statusBarTop)
                    .background(containerColor),
            )
        }
    }
}

/**
 * 顶栏第一行的标题文本。
 *
 * 默认标题与页面自定义标题共用它，字形、行高收紧、单行省略都只有这一份口径：
 * 章节编辑器把实时字数放进 [KakuyomuCompactTopBar] 的 titleContent 插槽时直接调这里，
 * 才不会因为两处各写一个 Text 而让标题字号慢慢漂开。
 */
@Composable
internal fun CompactTopBarTitleText(title: String, titleRowHeight: Dp?) {
    Text(
        text = title,
        // 行高一律收紧到字形本身的高度：只有一行标题时它在 40dp 行里居中不显空，
        // 带副标题时两行（20sp + 12sp）合起来 33dp 也放得进 40dp，不会把行撑高、更不会被裁。
        style = if (titleRowHeight != null) {
            MaterialTheme.typography.titleMedium.copy(lineHeight = 18.sp)
        } else {
            MaterialTheme.typography.titleMedium.copy(lineHeight = 20.sp)
        },
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
