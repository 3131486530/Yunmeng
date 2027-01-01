package com.Yunmeng.love.ui.splash

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 一群小蝌蚪：路线、编队、变态过程照参考文件里那段脚本搬过来。
 *
 * 五幕走完就是「找到妈妈」的过程：
 * 0 池塘里游；1 遇到鲤鱼阿姨（长后腿）；2 遇到乌龟（长前腿）；3 尾巴变短；4 换上绿皮聚到荷叶边。
 * 位置逐帧插值追目标点，朝向跟着速度转，摆尾幅度随尾长衰减——和网页版是同一套参数。
 */
internal class InkTadpoleField {

    /** 每幕的参考路线，三个点连成来回走的曲线。 */
    private val stages = arrayOf(
        floatArrayOf(230f, 790f, 330f, 720f, 420f, 770f),
        floatArrayOf(430f, 730f, 500f, 680f, 520f, 650f),
        floatArrayOf(470f, 760f, 480f, 840f, 470f, 880f),
        floatArrayOf(420f, 700f, 460f, 560f, 440f, 470f),
        floatArrayOf(400f, 620f, 430f, 570f, 460f, 530f),
    )

    /** 每幕收尾时的尾巴长度比例。 */
    private val stageTail = floatArrayOf(1f, 1f, 0.95f, 0.55f, 0.15f)

    private val offsets = arrayOf(
        floatArrayOf(0f, 0f), floatArrayOf(-58f, -42f), floatArrayOf(52f, -30f),
        floatArrayOf(-76f, 34f), floatArrayOf(66f, 46f), floatArrayOf(-14f, 72f),
        floatArrayOf(28f, -78f),
    )

    private val tadpoles = Array(offsets.size) { i -> Tadpole(i) }

    fun reset() {
        for (t in tadpoles) t.reset()
    }

    /** 推进一帧：位置、朝向、腿、尾巴、变色。 */
    fun update(elapsed: Long, stage: Int) {
        val index = min(stage, stages.size)
        val isEnd = index >= stages.size
        val local = (elapsed - index.toLong() * StageMillis) / StageMillis.toFloat()
        val center = if (isEnd) floatArrayOf(406f, 556f) else targetCenter(index, local * 3.2f + index * 0.7f)
        for (t in tadpoles) {
            // 编队：找到妈妈之后整群往荷叶边收，越靠后收得越紧
            val shrink = if (isEnd) 0.6f else if (index >= 4) 0.95f else 1f
            var tx = center[0] + t.offX * shrink + sin(elapsed / 430f + t.phase) * 10f
            var ty = center[1] + t.offY * shrink + cos(elapsed / 610f + t.phase * 1.7f) * 7f
            if (index >= 4) {
                tx += sin(t.phase * 3f + elapsed / 900f) * 14f
                ty += cos(t.phase * 2f + elapsed / 1100f) * 9f
            }
            // 逐帧向目标点靠，不是直接贴上去，才有一群各自游的感觉
            val nx = t.x + (tx - t.x) * 0.035f
            val ny = t.y + (ty - t.y) * 0.035f
            val vx = nx - t.x
            val vy = ny - t.y
            if (abs(vx) + abs(vy) > 0.15f) {
                val target = atan2(vy, vx) * 180f / PI.toFloat()
                var delta = ((target - t.ang + 540f) % 360f) - 180f
                if (delta > 180f) delta -= 360f
                t.ang += delta * 0.08f
            }
            if (index >= 4) t.ang += (-55f - t.ang) * 0.02f
            t.x = nx
            t.y = ny

            // 形态：后腿、前腿、墨底泛青、尾巴缩短
            val wantB = if (index >= 1) 1f else 0f
            val wantF = if (index >= 2) 1f else 0f
            val wantFrog = if (index >= 4) 1f else 0f
            t.legB += (wantB - t.legB) * 0.045f
            t.legF += (wantF - t.legF) * 0.045f
            t.frog += (wantFrog - t.frog) * 0.038f
            val wantTail = when {
                isEnd -> 0f
                index >= 4 -> stageTail[4]
                index == 3 -> stageTail[3]
                else -> 1f
            }
            t.tlen += (wantTail - t.tlen) * 0.03f
        }
    }

    fun draw(scope: DrawScope, elapsed: Long, stage: Int) {
        val isEnd = min(stage, stages.size) >= stages.size
        for (t in tadpoles) t.drawTadpole(scope, elapsed, isEnd)
    }

    private fun targetCenter(stage: Int, t: Float): FloatArray {
        val s = stages[stage.coerceIn(0, stages.size - 1)]
        val p = t % 3f
        val idx = p.toInt()
        val nxt = (idx + 1) % 3
        val f = p - idx
        val e = f * f * (3f - 2f * f)
        val x0 = s[idx * 2]
        val y0 = s[idx * 2 + 1]
        val x1 = s[nxt * 2]
        val y1 = s[nxt * 2 + 1]
        return floatArrayOf(x0 + (x1 - x0) * e, y0 + (y1 - y0) * e)
    }

    private inner class Tadpole(private val index: Int) {
        val R = if (index == 0) 21f else 17f
        val offX = offsets[index][0]
        val offY = offsets[index][1]
        val phase = index * 1.13f

        var x = 230f + offX
        var y = 790f + offY
        var ang = 0f
        var legB = 0f
        var legF = 0f
        var tlen = 1f
        var frog = 0f

        private val bodyBrush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to Color(0xFF1D2422),
                0.62f to Color(0xE6394340),
                1f to Color(0x386D7973),
            ),
            center = Offset(-R * 0.15f, -R * 0.22f),
            radius = R * 1.75f,
        )
        private val haloBrush = Brush.radialGradient(
            colorStops = arrayOf(0f to Color(0x384A5A51), 1f to Color(0x004A5A51)),
            center = Offset.Zero,
            radius = R * 1.45f,
        )
        private val frogBrush = Brush.radialGradient(
            colorStops = arrayOf(0f to Color(0xFF6E9C7B), 1f to Color(0xFF3F6B52)),
            center = Offset(-R * 0.2f, -R * 0.3f),
            radius = R * 1.4f,
        )
        private val tailFinPath = Path()
        private val tailPath = Path()
        private val legsBPath = buildLegs(true)
        private val legsFPath = buildLegs(false)

        fun reset() {
            x = 230f + offX
            y = 790f + offY
            ang = 0f
            legB = 0f
            legF = 0f
            tlen = 1f
            frog = 0f
        }

        /** 带蹼趾的写意蛙腿：一条弯腿加末端一笔小蹼，前腿比后腿短。 */
        private fun buildLegs(back: Boolean): Path {
            val x0 = if (back) -R * 0.55f else R * 0.36f
            val y0 = R * 0.42f
            val l = if (back) 14f else 10f
            val dx = if (back) -11f else -7f
            val d = StringBuilder()
            for (s in floatArrayOf(1f, -1f)) {
                val sy = y0 * s
                val tx = x0 + dx
                val ty = sy + l * 0.94f * s
                d.append("M").append(x0).append(' ').append(sy)
                d.append("q").append(-3f).append(' ').append(l * 0.5f * s)
                    .append(' ').append(dx * 0.68f).append(' ').append(l * 0.8f * s)
                d.append("q").append(dx * 0.32f).append(' ').append(l * 0.14f * s)
                    .append(' ').append(dx * 0.32f).append(' ').append(l * 0.14f * s)
                d.append("M").append(tx).append(' ').append(ty)
                d.append("q").append(dx * 0.3f).append(' ').append(4f * s)
                    .append(' ').append(dx * 0.42f).append(' ').append(6f * s)
                d.append("q").append(4f).append(' ').append(-2f * s)
                    .append(' ').append(dx * 0.1f).append(' ').append(-7f * s)
                d.append("Z")
            }
            return try {
                PathParser().parsePathString(d.toString()).toPath()
            } catch (t: Throwable) {
                Path()
            }
        }

        fun drawTadpole(scope: DrawScope, elapsed: Long, isEnd: Boolean) {
            val ph = elapsed / 140f + phase * 1.6f
            val wig = sin(ph) * 2.4f * tlen
            val sc = if (isEnd) 0.9f else 1f
            val legColor = Color(if (frog > 0.3f) 0xFF4C8166 else 0xFF495B50)
            scope.withTransform({
                translate(x, y)
                rotate(ang + wig, Offset.Zero)
                scale(sc, sc, Offset.Zero)
            }) {
                // 墨色洇晕：换上皮之后收淡，否则绿身上糊一圈灰
                drawCircle(haloBrush, radius = R * 1.45f, center = Offset.Zero, alpha = 1f - frog * 0.85f)

                // 尾巴：柳叶形墨笔 + 洇开的尾鳍膜，尾越短摆幅越小
                if (tlen > 0.02f) {
                    val len = (10f + R * 1.5f) * tlen
                    val sw = sin(ph) * (0.28f + 0.16f * tlen)
                    val x0 = -R * 0.82f
                    val w = R * 0.34f
                    val wf = R * 0.6f
                    val tipX = x0 - len * cos(sw)
                    val tipY = len * sin(sw)
                    val cx = x0 - len * 0.52f
                    val cy = tipY * 0.36f
                    val fade = min(1f, tlen * 1.6f)
                    shape(tailFinPath, x0, wf, cx, cy, wf * 0.7f, tipX, tipY)
                    drawPath(tailFinPath, Color(0xFF7F9C9E), alpha = 0.2f * fade)
                    shape(tailPath, x0, w, cx, cy, w * 0.55f, tipX, tipY)
                    drawPath(
                        path = tailPath,
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0f to Color(0xFF252D29),
                                0.55f to Color(0x8C46534C),
                                1f to Color(0x1084938A),
                            ),
                            start = Offset(x0, 0f),
                            end = Offset(tipX, tipY),
                        ),
                        alpha = 0.88f * fade,
                    )
                }

                // 腿画在身体之下，只露出伸出来的那截
                if (legB > 0.01f) drawPath(legsBPath, legColor, alpha = legB * 0.85f)
                if (legF > 0.01f) drawPath(legsFPath, legColor, alpha = legF * 0.85f)

                // 身体：墨球，边上泛一点灰，像笔尖压在宣纸上洇开
                withTransform({ scale(1f, 0.78f, Offset.Zero) }) {
                    drawCircle(bodyBrush, radius = R, center = Offset.Zero)
                }

                // 鳃痕与嘴：幼体时期的两道腮，变态后淡掉
                val gillAlpha = (1f - frog) * 0.6f
                if (gillAlpha > 0.01f) {
                    drawLine(
                        color = Color(0xFF8FA39A),
                        start = Offset(-R * 0.18f, -R * 0.34f),
                        end = Offset(-R * 0.18f + 8f, -R * 0.34f),
                        strokeWidth = 1.5f,
                        cap = StrokeCap.Round,
                        alpha = gillAlpha,
                    )
                    drawLine(
                        color = Color(0xFF8FA39A),
                        start = Offset(-R * 0.18f, R * 0.34f),
                        end = Offset(-R * 0.18f + 8f, R * 0.34f),
                        strokeWidth = 1.5f,
                        cap = StrokeCap.Round,
                        alpha = gillAlpha,
                    )
                    drawCircle(
                        color = Color(0xFF8FA39A),
                        radius = 1.6f,
                        center = Offset(R * 0.9f, R * 0.06f),
                        alpha = gillAlpha,
                    )
                }

                // 墨底上渐渐泛出的青绿，配墨斑与雪白肚皮
                if (frog > 0.01f) {
                    withTransform({ scale(1f, 0.78f, Offset.Zero) }) {
                        drawCircle(frogBrush, radius = R, center = Offset.Zero, alpha = frog * 0.8f)
                    }
                    spot(-R * 0.42f, -R * 0.24f, R * 0.26f, R * 0.12f, -22f, frog * 0.34f)
                    spot(R * 0.28f, -R * 0.3f, R * 0.3f, R * 0.13f, 16f, frog * 0.34f)
                    spot(R * 0.5f, R * 0.18f, R * 0.2f, R * 0.1f, 0f, frog * 0.34f)
                    drawOval(
                        color = Color(0xFFF5EEE0),
                        topLeft = Offset(-R * 0.74f, R * 0.36f - R * 0.42f),
                        size = Size(R * 1.48f, R * 0.84f),
                        alpha = frog * 0.85f,
                    )
                }

                // 高光与眼：白眼圈 + 黑眼珠 + 一点反光
                drawCircle(Color(0xFFF5EFE1), radius = R * 0.14f, center = Offset(-R * 0.34f, -R * 0.34f), alpha = 0.5f)
                drawCircle(
                    color = Color(0xFFF3ECDD),
                    radius = R * 0.2f,
                    center = Offset(R * 0.54f, -R * 0.24f),
                    alpha = 0.72f + frog * 0.22f,
                )
                drawCircle(Color(0xFF222A27), radius = R * 0.15f, center = Offset(R * 0.54f, -R * 0.24f))
                drawCircle(Color(0xFFF5EFE1), radius = R * 0.075f, center = Offset(R * 0.48f, -R * 0.32f))
            }
        }

        private fun DrawScope.spot(cx: Float, cy: Float, rx: Float, ry: Float, deg: Float, alpha: Float) {
            withTransform({ rotate(deg, Offset(cx, cy)) }) {
                drawOval(
                    color = Color(0xFF3D6B55),
                    topLeft = Offset(cx - rx, cy - ry),
                    size = Size(rx * 2f, ry * 2f),
                    alpha = alpha,
                )
            }
        }

        private fun shape(p: Path, x0: Float, w: Float, cx: Float, cy: Float, wf: Float, tipX: Float, tipY: Float) {
            p.reset()
            p.moveTo(x0, -w)
            p.quadraticBezierTo(cx, cy - wf, tipX, tipY)
            p.quadraticBezierTo(cx, cy + wf, x0, w)
            p.close()
        }
    }

    companion object {
        /** 每一幕的时长，比网页版的 2.9 秒压缩过，启动页等不起五幕十一秒。 */
        const val StageMillis = 1250L

        /** 五幕走完之后的停顿。 */
        const val HoldMillis = 1100L

        const val LoopMillis = StageMillis * 5 + HoldMillis

        /** 整幅淡出的时长。 */
        const val FadeMillis = 650L
    }
}