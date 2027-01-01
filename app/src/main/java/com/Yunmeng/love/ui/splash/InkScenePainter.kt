package com.Yunmeng.love.ui.splash

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 参考 HTML 里那张 SVG 场景在 Canvas 上的还原层。
 *
 * 场景元素、嵌套关系、变换、描边宽度全部由 [InkSceneData] 描述，这里只做三件事：
 * 1. 把紧凑文本解析成一棵节点树（Path 只解析一次，之后每帧复用）；
 * 2. 按参考文件 CSS 里的 keyframes 给带动画类的节点算相位变换；
 * 3. 按幕次控制整组显隐（鲤鱼阿姨、乌龟、青蛙妈妈、小蛙、荷花）。
 */
internal object InkScene {

    val roots: List<InkNode> by lazy { parseNodes(InkSceneData.NODES) }

    private val gradients: Map<String, InkGradient> by lazy { parseGradients(InkSceneData.GRADIENTS) }

    /** 该顶层组在当前幕次下的目标不透明度。参考文件用 `#scene[data-stage="N"]` 切可见性。 */
    fun targetAlpha(top: String, stage: Int): Float = when (top) {
        "carp" -> if (stage == 1) 1f else 0f
        "turtle" -> if (stage == 2) 1f else 0f
        "mama", "lotus" -> if (stage >= 3) 1f else 0f
        "froglets" -> if (stage >= 4) 1f else 0f
        else -> 1f
    }

    private fun parseGradients(text: String): Map<String, InkGradient> {
        val map = HashMap<String, InkGradient>()
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val f = line.split('|')
            if (f.size < 4) continue
            val name = f[0]
            if (f[1] == "solid") {
                map[name] = InkGradient.solid(argbOf(f[2]), f[3].toFloatOrNull() ?: 1f)
            } else {
                val c = f[2].split(':')
                val stops = ArrayList<Pair<Float, Int>>()
                for (s in f[3].split(';')) {
                    val p = s.split(':')
                    if (p.size < 3) continue
                    val rgb = argbOf(p[1])
                    val a = (p[2].toFloatOrNull() ?: 1f) * 255f
                    val alpha = (rgb ushr 24) and 0xFF
                    val merged = (rgb and 0x00FFFFFF) or ((alpha * a / 255f).toInt().coerceIn(0, 255) shl 24)
                    stops.add((p[0].toFloatOrNull() ?: 0f) to merged)
                }
                map[name] = InkGradient.radial(
                    center = Offset(c[0].toFloat(), c[1].toFloat()),
                    radius = c[2].toFloat(),
                    stops = stops,
                )
            }
        }
        return map
    }

    private fun argbOf(s: String): Int {
        val hex = s.trim().removePrefix("#")
        return if (hex.length == 6) (0xFF000000.toInt()) or hex.toLong(16).toInt() else 0
    }

    private fun parseNodes(text: String): List<InkNode> {
        val roots = ArrayList<InkNode>()
        val stack = ArrayList<InkNode>()
        var index = 0
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val f = line.split('|')
            if (f.size < 16) continue
            val depth = f[0].toIntOrNull() ?: continue
            val isGroup = f[1] == "g"
            val path = if (isGroup) null else parsePath(f[4])
            if (!isGroup && path == null) continue
            val fill = fillOf(f[5])
            val stroke = f[7]
            val bounds = Rect(
                f[11].toFloatOrNull() ?: 0f,
                f[12].toFloatOrNull() ?: 0f,
                f[13].toFloatOrNull() ?: 0f,
                f[14].toFloatOrNull() ?: 0f,
            )
            val node = InkNode(
                isGroup = isGroup,
                anim = f[2],
                animIndex = index++,
                ops = parseOps(f[3]),
                path = path,
                fillColor = fill,
                fillBrush = if (f[5].startsWith("g:")) gradients[f[5].substring(2)]?.brush() else null,
                fillAlpha = f[6].toFloatOrNull() ?: 1f,
                strokeColor = colorOrNull(stroke),
                strokeWidth = f[8].toFloatOrNull() ?: 0f,
                strokeAlpha = f[9].toFloatOrNull() ?: 1f,
                opacity = f[10].toFloatOrNull() ?: 1f,
                bounds = bounds,
                top = f[15],
            )
            // 深度就是父链长度，直接按栈回退到父节点
            while (stack.size > depth) stack.removeAt(stack.lastIndex)
            if (stack.isEmpty()) roots.add(node) else stack[stack.lastIndex].children.add(node)
            if (isGroup) stack.add(node)
        }
        return roots
    }

    private fun parsePath(d: String): Path? = try {
        PathParser().parsePathString(d).toPath()
    } catch (t: Throwable) {
        null
    }

    private fun fillOf(raw: String): Color? {
        if (raw.startsWith("g:")) {
            val g = gradients[raw.substring(2)] ?: return null
            return if (g.solidArgb != 0) Color(g.solidArgb) else null
        }
        return colorOrNull(raw)
    }

    private fun colorOrNull(raw: String): Color? {
        val argb = argbOf(raw)
        return if (argb == 0) null else Color(argb)
    }

    private fun parseOps(raw: String): List<TfOp> {
        if (raw.isBlank()) return emptyList()
        val out = ArrayList<TfOp>(2)
        for (part in raw.split(';')) {
            if (part.isBlank()) continue
            val p = part.split(':')
            when (p[0]) {
                "t" -> out.add(TfOp('t', p[1].toFloat(), p[2].toFloat(), 0f, 0f, 0f, 0f))
                "r" -> out.add(TfOp('r', p[1].toFloat(), 0f, 0f, 0f, 0f, 0f))
                // 绕点旋转拆成「平移到支点 → 旋转 → 平移回来」，Canvas 上等价
                "rc" -> {
                    val deg = p[1].toFloat()
                    val cx = p[2].toFloat()
                    val cy = p[3].toFloat()
                    out.add(TfOp('t', cx, cy, 0f, 0f, 0f, 0f))
                    out.add(TfOp('r', deg, 0f, 0f, 0f, 0f, 0f))
                    out.add(TfOp('t', -cx, -cy, 0f, 0f, 0f, 0f))
                }

                "s" -> out.add(TfOp('s', p[1].toFloat(), p[2].toFloat(), 0f, 0f, 0f, 0f))
            }
        }
        return out
    }
}

/** 一个场景节点：容器或一条路径。 */
internal class InkNode(
    val isGroup: Boolean,
    val anim: String,
    val animIndex: Int,
    val ops: List<TfOp>,
    val path: Path?,
    val fillColor: Color?,
    val fillBrush: Brush?,
    val fillAlpha: Float,
    val strokeColor: Color?,
    val strokeWidth: Float,
    val strokeAlpha: Float,
    val opacity: Float,
    val bounds: Rect,
    val top: String,
) {
    val children = ArrayList<InkNode>(4)
    val state = AnimState()
}

/** 一个变换指令，按 SVG transform 列表的顺序压栈。 */
internal class TfOp(
    val kind: Char,
    val a: Float,
    val b: Float,
    val c: Float,
    val d: Float,
    val e: Float,
    val f: Float,
)

/** 渐变：linear 在参考文件里退化成末色，这里只保留 solid 与 radial 两种。 */
internal class InkGradient private constructor(
    val solidArgb: Int,
    private val center: Offset,
    private val radius: Float,
    private val stops: List<Pair<Float, Int>>,
) {
    private var cached: Brush? = null

    fun brush(): Brush? {
        if (solidArgb != 0) return null
        cached?.let { return it }
        if (stops.isEmpty()) return null
        val colors = stops.map { Color(it.second) }
        val positions = stops.map { it.first }
        return Brush.radialGradient(
            colorStops = Array(colors.size) { positions[it] to colors[it] },
            center = center,
            radius = if (radius > 0f) radius else 1f,
        ).also { cached = it }
    }

    companion object {
        fun solid(argb: Int, alpha: Float): InkGradient {
            val a = ((argb ushr 24) and 0xFF) * alpha
            val merged = (argb and 0x00FFFFFF) or (a.toInt().coerceIn(0, 255) shl 24)
            return InkGradient(merged, Offset.Zero, 0f, emptyList())
        }

        fun radial(center: Offset, radius: Float, stops: List<Pair<Float, Int>>): InkGradient =
            InkGradient(0, center, radius, stops)
    }
}

/** 动画相位的结果，逐帧复用，避免每帧新建对象。 */
internal class AnimState {
    var rot = 0f
    var pivotX = 0f
    var pivotY = 0f
    var scaleX = 1f
    var scaleY = 1f
    var dx = 0f
    var dy = 0f
    var alphaMul = 1f
}

private val TwoPi = (PI * 2.0).toFloat()

/** 参考文件里的 keyframes 频率偏慢，这里按动画本身的比例做轻微提速，观感更灵动。 */
internal fun DrawTransform.applyInkOps(ops: List<TfOp>) {
    for (op in ops) {
        when (op.kind) {
            't' -> translate(op.a, op.b)
            'r' -> rotate(op.a, Offset.Zero)
            's' -> scale(op.a, op.b, Offset.Zero)
        }
    }
}

/** 算出某个节点在当前时刻的动画相位（旋转、缩放、位移、透明度系数）。 */
internal fun inkAnimState(node: InkNode, elapsed: Long): AnimState {
    val s = node.state
    s.rot = 0f
    s.scaleX = 1f
    s.scaleY = 1f
    s.dx = 0f
    s.dy = 0f
    s.alphaMul = 1f
    val b = node.bounds
    val seed = (node.animIndex % 7) * 0.61f
    fun pivot(fx: Float, fy: Float) {
        s.pivotX = b.left + b.width * fx
        s.pivotY = b.top + b.height * fy
    }
    when (node.anim) {
        // 水波：横向来回漂，四条波长周期不同
        "wave" -> {
            s.dx = 16f * sin(TwoPi * elapsed / (17000f + seed * 900f) + seed)
        }
        // 鲤鱼尾鳍/背鳍：绕根部前后扇动
        "fin" -> {
            pivot(0f, 0.5f)
            val k = TwoPi * elapsed / 620f
            s.rot = 8.5f * sin(k)
            s.scaleY = 1f + 0.04f * sin(k + 1f)
        }
        "finSoft" -> {
            pivot(0.5f, 1f)
            val k = TwoPi * elapsed / 980f
            s.rot = 3.4f * sin(k)
            s.scaleY = 1f + 0.015f * sin(k)
        }
        // 划水的四肢：绕肩部摆动
        "paddle" -> {
            pivot(0.5f, 0f)
            s.rot = 6.5f * sin(TwoPi * elapsed / 1700f + seed)
        }
        "paddle_slow" -> {
            pivot(0.5f, 0f)
            s.rot = 5.4f * sin(TwoPi * elapsed / 2100f + seed)
        }
        // 呼吸：整组纵向微胀
        "breathe" -> {
            pivot(0.5f, 1f)
            s.scaleY = 1f + 0.035f * (0.5f - 0.5f * cos(TwoPi * elapsed / 3600f))
        }
        "sway" -> {
            pivot(0.5f, 1f)
            s.rot = 2.8f * sin(TwoPi * elapsed / 4200f + seed)
        }
        "sway_late" -> {
            pivot(0.5f, 1f)
            s.rot = 2.2f * sin(TwoPi * elapsed / 6000f + seed)
        }
        // 伸头张望
        "headBob" -> {
            pivot(0f, 0.5f)
            val k = TwoPi * elapsed / 3400f
            s.rot = 1.9f * sin(k)
            s.dy = -1.6f * (0.5f - 0.5f * cos(k))
        }
        // 眨眼：绝大多数时间是闭着的，到周期后段才睁开一条缝
        "blink" -> {
            pivot(0.5f, 0f)
            s.scaleY = blinkCurve(((elapsed / 5400f) + seed) % 1f)
        }
        "blink_late" -> {
            pivot(0.5f, 0f)
            s.scaleY = blinkCurve(((elapsed / 6600f) + seed + 0.37f) % 1f)
        }
        // 鸣囊一鼓一瘪，同时整组透一点
        "throat" -> {
            pivot(0.5f, 0f)
            val k = 0.5f - 0.5f * cos(TwoPi * elapsed / 1150f)
            val sc = 0.9f + 0.22f * k
            s.scaleX = sc
            s.scaleY = sc
            s.alphaMul = 0.4f + 0.32f * k
        }
        // 小青蛙轻跳
        "hop" -> {
            pivot(0.5f, 1f)
            val k = 0.5f - 0.5f * cos(TwoPi * elapsed / 3800f + seed)
            s.dy = -2.2f * k
            s.scaleY = 1f + 0.025f * k
        }
        "hop_late" -> {
            pivot(0.5f, 1f)
            val k = 0.5f - 0.5f * cos(TwoPi * elapsed / 4600f + seed)
            s.dy = -2f * k
            s.scaleY = 1f + 0.02f * k
        }
        // 荷苞张开一点
        "petal" -> {
            pivot(0.5f, 1f)
            s.scaleX = 1f + 0.022f * sin(TwoPi * elapsed / 4600f)
        }
        // 啄食
        "nibble" -> {
            pivot(1f, 0.5f)
            s.scaleY = 0.95f + 0.2f * sin(TwoPi * elapsed / 520f)
        }
        // 气泡上浮到顶就淡掉
        "bub" -> {
            val p = ((elapsed / 5200f) + seed * 0.7f) % 1f
            s.dy = -26f * p
            s.alphaMul = 0.7f * sin(PI.toFloat() * p)
        }
    }
    return s
}

private fun blinkCurve(p: Float): Float = when {
    p < 0.90f -> 0f
    p < 0.93f -> (p - 0.90f) / 0.03f
    p <= 0.96f -> 1f
    p < 0.99f -> 1f - (p - 0.96f) / 0.03f
    else -> 0f
}

/** 递归绘制。alpha 是「顶层组不透明度 × 整幅淡出 × 祖先累积」。 */
internal fun DrawScope.drawInkNode(node: InkNode, elapsed: Long, alpha: Float) {
    if (alpha <= 0.004f) return
    val nodeAlpha = alpha * node.opacity
    if (nodeAlpha <= 0.004f) return
    // 带动画类的不只是容器：鱼鳍、荷苞、气泡、眼睛这些都在叶子路径上，一并算
    val st = if (node.anim.isNotEmpty()) inkAnimState(node, elapsed) else null
    withTransform({
        applyInkOps(node.ops)
        if (st != null) {
            if (st.dx != 0f || st.dy != 0f) translate(st.dx, st.dy)
            if (st.rot != 0f) rotate(st.rot, Offset(st.pivotX, st.pivotY))
            if (st.scaleX != 1f || st.scaleY != 1f) {
                scale(st.scaleX, st.scaleY, Offset(st.pivotX, st.pivotY))
            }
        }
    }) {
        if (node.isGroup) {
            val childAlpha = nodeAlpha * (st?.alphaMul ?: 1f)
            for (child in node.children) drawInkNode(child, elapsed, childAlpha)
        } else {
            val p = node.path ?: return@withTransform
            // 鸣囊、气泡这类叶子节点的动画靠 alphaMul 淡入淡出
            val leafAlpha = nodeAlpha * (st?.alphaMul ?: 1f)
            val brush = node.fillBrush
            val fillColor = node.fillColor
            if (brush != null) {
                drawPath(p, brush, alpha = leafAlpha * node.fillAlpha)
            } else if (fillColor != null) {
                drawPath(p, fillColor, alpha = leafAlpha * node.fillAlpha)
            }
            val stroke = node.strokeColor
            if (stroke != null && node.strokeWidth > 0f) {
                drawPath(
                    path = p,
                    color = stroke,
                    alpha = leafAlpha * node.strokeAlpha,
                    style = Stroke(
                        width = node.strokeWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
    }
}