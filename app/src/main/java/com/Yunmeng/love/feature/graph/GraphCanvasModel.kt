package com.Yunmeng.love.feature.graph

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.Yunmeng.love.core.database.entity.GraphNodeEntity
import kotlin.math.abs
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
    const val NODE_HEIGHT = 84f
    const val NODE_RADIUS = 18f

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

internal fun GraphNodeEntity.boundsWorld(): Rect = Rect(
    left = x,
    top = y,
    right = x + GraphMetrics.NODE_WIDTH,
    bottom = y + GraphMetrics.NODE_HEIGHT,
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
internal class GraphHitIndex(nodes: List<GraphNodeEntity>) {

    private val buckets = HashMap<Long, MutableList<GraphNodeEntity>>()

    init {
        nodes.forEach(::place)
    }

    private fun bucketKey(cellX: Int, cellY: Int): Long =
        (cellX.toLong() shl 32) xor (cellY.toLong() and 0xFFFFFFFFL)

    private fun cellOf(value: Float): Int = floor(value / GraphMetrics.HIT_CELL).toInt()

    private fun place(node: GraphNodeEntity) {
        val rect = node.boundsWorld()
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
            if (node.boundsWorld().contains(world)) found = node
        }
        return found
    }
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
