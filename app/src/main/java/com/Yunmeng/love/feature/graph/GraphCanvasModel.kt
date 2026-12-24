package com.Yunmeng.love.feature.graph

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.Yunmeng.love.core.database.entity.GraphNodeEntity
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/**
 * 画布相机：屏幕坐标 = 世界坐标 * [scale] + [offset]。
 *
 * 世界坐标与设备无关，节点存库的就是世界坐标，
 * 换设备、换缩放都不影响图谱的相对布局。
 */
data class GraphCamera(
    val scale: Float = 1f,
    val offset: Offset = Offset.Zero,
) {

    fun toScreen(world: Offset): Offset =
        Offset(world.x * scale + offset.x, world.y * scale + offset.y)

    fun toWorld(screen: Offset): Offset =
        Offset((screen.x - offset.x) / scale, (screen.y - offset.y) / scale)

    fun panBy(delta: Offset): GraphCamera = copy(offset = offset + delta)

    /**
     * 以 [pivot]（屏幕坐标，通常是双指中心）为锚点缩放：
     * 先反解出手指下的世界点，缩放后再把它摆回原来的屏幕位置。
     */
    fun zoomBy(factor: Float, pivot: Offset): GraphCamera {
        val nextScale = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        if (nextScale == scale) return this
        val world = toWorld(pivot)
        return GraphCamera(
            scale = nextScale,
            offset = Offset(pivot.x - world.x * nextScale, pivot.y - world.y * nextScale),
        )
    }

    companion object {
        const val MIN_SCALE = 0.3f
        const val MAX_SCALE = 2.4f

        val Identity = GraphCamera()
    }
}

/** 节点卡片的固定世界尺寸与交互阈值，绘制时统一乘相机缩放。 */
internal object GraphMetrics {
    const val NODE_WIDTH = 168f

    /** 卡片最小世界高度：内容很少时也保持这个高度。 */
    const val NODE_HEIGHT = 84f

    /** 卡片最大世界高度：正文再多也不超过，超出部分省略。 */
    const val NODE_MAX_HEIGHT = 248f

    const val NODE_RADIUS = 18f

    /** 卡片内边距与左侧色条宽度（世界单位）。 */
    const val NODE_PADDING = 12f
    const val NODE_BAR_WIDTH = 6f

    /** 标题与正文之间的世界间距。 */
    const val NODE_TEXT_GAP = 4f

    /** 文本可用的世界宽度：卡片宽度扣掉色条与左右内边距。 */
    const val NODE_TEXT_WIDTH = NODE_WIDTH - NODE_BAR_WIDTH - NODE_PADDING * 2f

    /** 相机缩放为 1 时的字号（世界单位）。 */
    const val NODE_TITLE_FONT = 13f
    const val NODE_BODY_FONT = 11f

    /** 标题与正文各自的最大行数，决定高度自适应的上限。 */
    const val NODE_TITLE_MAX_LINES = 3
    const val NODE_BODY_MAX_LINES = 7

    /** 背景网格的世界间距。 */
    const val GRID_STEP = 48f

    /** 命中分桶的世界边长：一个桶大约容纳 2×2 个节点。 */
    const val HIT_CELL = 384f

    /** 小于这个像素位移视为点击而不是拖动。 */
    const val TAP_SLOP = 10f

    /** 双击判定窗口。 */
    const val DOUBLE_TAP_MS = 260L

    /** 双击时两次落点的最大距离。 */
    const val DOUBLE_TAP_SLOP = 36f

    /** 缩到这个比例以下不再画正文，只保留色块与标题，保证大图谱滑动流畅。 */
    const val LOD_BODY_SCALE = 0.72f
    const val LOD_TITLE_SCALE = 0.42f
}

internal fun GraphNodeEntity.boundsWorld(height: Float = GraphMetrics.NODE_HEIGHT): Rect = Rect(
    left = x,
    top = y,
    right = x + GraphMetrics.NODE_WIDTH,
    bottom = y + height,
)

internal fun Offset.safeNormalized(): Offset {
    val distance = getDistance()
    return if (distance <= 0.0001f) Offset.Zero else this / distance
}

/**
 * 网格分桶命中检测。
 *
 * 节点世界坐标随用户自由摆放、可能稀疏也可能叠在一起，
 * 直接线性扫描在上千节点时会拖慢每一帧的手势判定；
 * 这里按 [GraphMetrics.HIT_CELL] 分桶，只检查落点命中的那一个桶，
 * 单次命中成本与节点总数无关。
 */
internal class GraphHitIndex(
    nodes: List<GraphNodeEntity>,
    private val nodeHeights: Map<Long, Float> = emptyMap(),
) {

    private val buckets = HashMap<Long, MutableList<GraphNodeEntity>>()

    init {
        nodes.forEach(::place)
    }

    private fun heightOf(node: GraphNodeEntity): Float =
        nodeHeights[node.id] ?: GraphMetrics.NODE_HEIGHT

    private fun bucketKey(cellX: Int, cellY: Int): Long =
        (cellX.toLong() shl 32) xor (cellY.toLong() and 0xFFFFFFFFL)

    private fun cellOf(value: Float): Int = floor(value / GraphMetrics.HIT_CELL).toInt()

    private fun place(node: GraphNodeEntity) {
        val rect = node.boundsWorld(heightOf(node))
        val left = cellOf(rect.left)
        val right = cellOf(rect.right)
        val top = cellOf(rect.top)
        val bottom = cellOf(rect.bottom)
        for (cellX in left..right) {
            for (cellY in top..bottom) {
                buckets.getOrPut(bucketKey(cellX, cellY)) { mutableListOf() }.add(node)
            }
        }
    }

    /** 返回命中节点；同一处有重叠时取最后绘制的那张卡片，与视觉层级一致。 */
    fun hit(world: Offset): GraphNodeEntity? {
        val bucket = buckets[bucketKey(cellOf(world.x), cellOf(world.y))] ?: return null
        var found: GraphNodeEntity? = null
        bucket.forEach { node ->
            if (node.boundsWorld(heightOf(node)).contains(world)) found = node
        }
        return found
    }
}

/**
 * 按内容量出卡片的世界高度：标题最多 [GraphMetrics.NODE_TITLE_MAX_LINES] 行、
 * 正文最多 [GraphMetrics.NODE_BODY_MAX_LINES] 行，结果落在
 * [GraphMetrics.NODE_HEIGHT] 与 [GraphMetrics.NODE_MAX_HEIGHT] 之间。
 *
 * 测量在「1 世界单位 = 1px」的虚拟空间里做，字号沿用绘制时的世界字号，
 * 因此量出来的高度与画布上的排版一一对应，卡片不会被裁切也不会留空。
 */
internal fun measureGraphNodeHeight(
    node: GraphNodeEntity,
    untitledLabel: String,
    textMeasurer: TextMeasurer,
): Float {
    val maxWidth = GraphMetrics.NODE_TEXT_WIDTH.toInt()
    val titleLayout = textMeasurer.measure(
        text = node.title.ifBlank { untitledLabel },
        style = TextStyle(
            fontWeight = FontWeight.Medium,
            fontSize = GraphMetrics.NODE_TITLE_FONT.sp,
        ),
        overflow = TextOverflow.Ellipsis,
        maxLines = GraphMetrics.NODE_TITLE_MAX_LINES,
        constraints = Constraints(maxWidth = maxWidth),
    )
    var height = GraphMetrics.NODE_PADDING * 2f + titleLayout.size.height
    if (node.body.isNotBlank()) {
        val bodyLayout = textMeasurer.measure(
            text = node.body,
            style = TextStyle(fontSize = GraphMetrics.NODE_BODY_FONT.sp),
            overflow = TextOverflow.Ellipsis,
            maxLines = GraphMetrics.NODE_BODY_MAX_LINES,
            constraints = Constraints(maxWidth = maxWidth),
        )
        height += GraphMetrics.NODE_TEXT_GAP + bodyLayout.size.height
    }
    return height.coerceIn(GraphMetrics.NODE_HEIGHT, GraphMetrics.NODE_MAX_HEIGHT)
}

/**
 * 自动整理时用不到 [TextMeasurer]（ViewModel 无 Compose 上下文），
 * 这里按字数粗估行数给排布留出高度，避免高卡片压到下一层。
 */
internal fun estimateGraphNodeHeight(node: GraphNodeEntity): Float {
    val titleChars = node.title.trim().length.coerceAtLeast(1)
    val titleLines = ceil(titleChars * GraphMetrics.NODE_TITLE_FONT * 1.05f / GraphMetrics.NODE_TEXT_WIDTH)
        .toInt()
        .coerceIn(1, GraphMetrics.NODE_TITLE_MAX_LINES)
    var height = GraphMetrics.NODE_PADDING * 2f + titleLines * GraphMetrics.NODE_TITLE_FONT * 1.32f
    val bodyChars = node.body.trim().length
    if (bodyChars > 0) {
        val bodyLines = ceil(bodyChars * GraphMetrics.NODE_BODY_FONT * 1.05f / GraphMetrics.NODE_TEXT_WIDTH)
            .toInt()
            .coerceIn(1, GraphMetrics.NODE_BODY_MAX_LINES)
        height += GraphMetrics.NODE_TEXT_GAP + bodyLines * GraphMetrics.NODE_BODY_FONT * 1.32f
    }
    return height.coerceIn(GraphMetrics.NODE_HEIGHT, GraphMetrics.NODE_MAX_HEIGHT)
}

/**
 * 两个卡片之间连线的起点：从 [from] 中心朝 [to] 中心走，
 * 与 [from] 边框相交的那个点。取两轴比例中较小者，
 * 因此上下左右各种相对位置都能落在边框上而不是卡片内部。
 */
internal fun edgeAnchor(from: Rect, to: Rect): Offset {
    val fromCenter = from.center
    val delta = to.center - fromCenter
    if (delta.getDistance() <= 0.0001f) return fromCenter
    val tX = if (abs(delta.x) > 0.0001f) (from.width / 2f) / abs(delta.x) else Float.MAX_VALUE
    val tY = if (abs(delta.y) > 0.0001f) (from.height / 2f) / abs(delta.y) else Float.MAX_VALUE
    return fromCenter + delta * min(tX, tY)
}
