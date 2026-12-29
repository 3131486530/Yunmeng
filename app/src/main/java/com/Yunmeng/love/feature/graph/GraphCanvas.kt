/**
 * 图谱画布的手势与绘制层：节点配色、视口中心、拖拽/缩放手势，以及网格、连线、节点的绘制。
 * 只存放无状态的绘制与手势代码，页面状态与交互编排仍在 GraphScreen。
 */

package com.Yunmeng.love.feature.graph

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.Yunmeng.love.core.database.entity.GraphNodeEntity
import kotlin.math.max
import kotlin.math.min

/** 节点色条配色，与 [GraphViewModel.NODE_COLOR_COUNT] 对应循环。 */
internal val graphNodeAccents = listOf(
    Color(0xFF7C6BF2),
    Color(0xFF2FA8A0),
    Color(0xFFE08A3C),
    Color(0xFFD6557A),
    Color(0xFF4C86D9),
    Color(0xFF8A9B3D),
)


internal fun viewportCenter(size: IntSize): Offset = Offset(size.width / 2f, size.height / 2f)


/**
 * 画布手势：一次按下先做命中判定，
 * 命中节点就拖动那张卡片（抬指不移动则算点击），
 * 空白处则交给相机做平移与双指缩放，并且识别空白双击新建。
 */
internal fun Modifier.graphCanvasGestures(
    cameraState: State<GraphCamera>,
    hitIndexState: State<GraphHitIndex>,
    onTapNode: (Long) -> Unit,
    onTapEmpty: () -> Unit,
    onDoubleTapEmpty: (Offset) -> Unit,
    onDoubleTapNode: (Long) -> Unit,
    onDrag: (Long, Offset) -> Unit,
    onDragEnd: (Long) -> Unit,
    onTransform: (zoom: Float, pan: Offset, pivot: Offset) -> Unit,
): Modifier = pointerInput(Unit) {
    var lastTapAt = 0L
    var lastTapPosition = Offset.Zero
    // 节点上的双击单独计时：同一张卡片连续两次点击才算双击
    var lastNodeTapAt = 0L
    var lastNodeTapPosition = Offset.Zero
    var lastNodeTapId = 0L
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val camera = cameraState.value
        val hitNode = hitIndexState.value.hit(camera.toWorld(down.position))
        if (hitNode != null) {
            val grabOffset = camera.toWorld(down.position) - Offset(hitNode.x, hitNode.y)
            var dragging = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (!dragging && (change.position - down.position).getDistance() > GraphMetrics.TAP_SLOP) {
                    dragging = true
                }
                if (dragging) {
                    onDrag(hitNode.id, cameraState.value.toWorld(change.position) - grabOffset)
                }
                change.consume()
            }
            if (dragging) {
                onDragEnd(hitNode.id)
            } else {
                val now = System.currentTimeMillis()
                val doubleTap = lastNodeTapAt != 0L &&
                    lastNodeTapId == hitNode.id &&
                    now - lastNodeTapAt <= GraphMetrics.DOUBLE_TAP_MS &&
                    (down.position - lastNodeTapPosition).getDistance() <= GraphMetrics.DOUBLE_TAP_SLOP
                if (doubleTap) {
                    lastNodeTapAt = 0L
                    onDoubleTapNode(hitNode.id)
                } else {
                    lastNodeTapAt = now
                    lastNodeTapPosition = down.position
                    lastNodeTapId = hitNode.id
                    onTapNode(hitNode.id)
                }
            }
        } else {
            var maxPointers = 1
            var totalPan = Offset.Zero
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                maxPointers = max(maxPointers, pressed.size)
                if (pressed.size >= 2) {
                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    val centroid = event.calculateCentroid(useCurrent = true)
                    if (centroid != Offset.Unspecified) {
                        onTransform(zoom, pan, centroid)
                    }
                    totalPan += pan
                    event.changes.forEach { it.consume() }
                } else {
                    val change = pressed.first()
                    val delta = change.positionChange()
                    onTransform(1f, delta, change.position)
                    totalPan += delta
                    change.consume()
                }
            }
            if (maxPointers == 1 && totalPan.getDistance() <= GraphMetrics.TAP_SLOP) {
                val now = System.currentTimeMillis()
                val doubleTap = lastTapAt != 0L &&
                    now - lastTapAt <= GraphMetrics.DOUBLE_TAP_MS &&
                    (down.position - lastTapPosition).getDistance() <= GraphMetrics.DOUBLE_TAP_SLOP
                if (doubleTap) {
                    lastTapAt = 0L
                    onDoubleTapEmpty(cameraState.value.toWorld(down.position))
                } else {
                    lastTapAt = now
                    lastTapPosition = down.position
                    onTapEmpty()
                }
            }
        }
    }
}


/** 背景网格：按相机缩放换算出像素间距，间距太密时跳级，避免糊成一片。 */
internal fun DrawScope.drawGraphGrid(camera: GraphCamera, color: Color) {
    var step = GraphMetrics.GRID_STEP * camera.scale
    while (step < 18f) step *= 4f
    var x = camera.offset.x % step
    if (x > 0f) x -= step
    while (x < size.width) {
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = camera.offset.y % step
    if (y > 0f) y -= step
    while (y < size.height) {
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}


/** 有向连线：沿两点法线方向弯出一段弧，末端加箭头，方向一眼可辨。 */
internal fun DrawScope.drawGraphEdge(from: Rect, to: Rect, camera: GraphCamera, color: Color) {
    val start = camera.toScreen(edgeAnchor(from, to))
    val end = camera.toScreen(edgeAnchor(to, from))
    val span = end - start
    if (span.getDistance() < 8f) return
    val normal = Offset(-span.y, span.x).safeNormalized()
    val bend = span.getDistance() * 0.16f
    val control = (start + end) / 2f + normal * bend
    val path = Path().apply {
        moveTo(start.x, start.y)
        cubicTo(control.x, control.y, control.x, control.y, end.x, end.y)
    }
    drawPath(path = path, color = color, style = Stroke(width = max(1.2f, 1.6f * camera.scale)))
    val direction = (end - control).safeNormalized()
    val side = Offset(-direction.y, direction.x)
    val head = max(6f, 11f * camera.scale)
    val arrow = Path().apply {
        moveTo(end.x, end.y)
        val left = end - direction * head + side * head * 0.55f
        val right = end - direction * head - side * head * 0.55f
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(path = arrow, color = color)
}


/**
 * 画一张节点卡片：左侧色条区分主题，缩得越小画的细节越少，
 * 缩到 [GraphMetrics.LOD_TITLE_SCALE] 以下只留色块，保证大图谱拖动时不掉帧。
 */
internal fun DrawScope.drawGraphNode(
    node: GraphNodeEntity,
    heightWorld: Float,
    camera: GraphCamera,
    selected: Boolean,
    linking: Boolean,
    textMeasurer: TextMeasurer,
    untitledLabel: String,
    accent: Color,
    surface: Color,
    outline: Color,
    shadow: Color,
    titleColor: Color,
    bodyColor: Color,
    titleStyle: TextStyle,
) {
    val scale = camera.scale
    val topLeft = camera.toScreen(Offset(node.x, node.y))
    val nodeSize = Size(GraphMetrics.NODE_WIDTH * scale, heightWorld * scale)
    if (topLeft.x > size.width || topLeft.y > size.height ||
        topLeft.x + nodeSize.width < 0f || topLeft.y + nodeSize.height < 0f
    ) {
        return
    }
    val radius = GraphMetrics.NODE_RADIUS * scale
    val corner = CornerRadius(radius, radius)
    // 卡片右半圈保持圆角，左边改成直边：这条直边本身就是带颜色的边框，不再往里叠一条色带。
    val cardShape = Path().apply {
        addRoundRect(
            RoundRect(
                left = topLeft.x,
                top = topLeft.y,
                right = topLeft.x + nodeSize.width,
                bottom = topLeft.y + nodeSize.height,
                topLeftCornerRadius = CornerRadius.Zero,
                topRightCornerRadius = corner,
                bottomRightCornerRadius = corner,
                bottomLeftCornerRadius = CornerRadius.Zero,
            ),
        )
    }
    translate(top = 3f * scale) {
        drawPath(path = cardShape, color = shadow)
    }
    drawPath(path = cardShape, color = surface)
    val barWidth = min(nodeSize.width, max(2f, GraphMetrics.NODE_BAR_WIDTH * scale))
    drawRect(color = accent, topLeft = topLeft, size = Size(barWidth, nodeSize.height))
    if (selected || linking) {
        drawPath(
            path = cardShape,
            color = accent,
            style = Stroke(width = max(1.5f, 2.4f * scale)),
        )
    } else {
        drawPath(
            path = cardShape,
            color = outline,
            style = Stroke(width = max(0.8f, 1f * scale)),
        )
    }
    if (scale < GraphMetrics.LOD_TITLE_SCALE) return

    val padding = GraphMetrics.NODE_PADDING * scale
    // 标题居中铺满整卡，色带只作底色，文字可压在色带上
    val contentLeft = topLeft.x + padding
    val contentRight = topLeft.x + nodeSize.width - padding
    val contentWidth = (contentRight - contentLeft).toInt().coerceAtLeast(16)
    val contentTop = topLeft.y + padding
    val contentBottom = topLeft.y + nodeSize.height - padding
    val titleText = node.title.ifBlank { untitledLabel }
    val titleLayout = textMeasurer.measure(
        text = titleText,
        style = titleStyle.copy(
            fontSize = max(6f, GraphMetrics.NODE_TITLE_FONT * scale).sp,
            color = titleColor,
        ),
        overflow = TextOverflow.Ellipsis,
        maxLines = GraphMetrics.NODE_TITLE_MAX_LINES,
        constraints = Constraints(maxWidth = contentWidth),
    )
    // 标题水平与垂直都居中；备注不再画在卡片上，改由双击后的底部面板展示
    val titleX = topLeft.x + (nodeSize.width - titleLayout.size.width) / 2f
    val titleY = topLeft.y + (nodeSize.height - titleLayout.size.height) / 2f
    clipRect(
        left = topLeft.x,
        top = topLeft.y,
        right = topLeft.x + nodeSize.width,
        bottom = topLeft.y + nodeSize.height,
    ) {
        drawText(titleLayout, topLeft = Offset(titleX, titleY))
    }
}
