package com.Yunmeng.love.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.startup.StartupGate
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 「彩墨」启动动画：小蝌蚪找妈妈。
 *
 * 题材取自小学语文课文《小蝌蚪找妈妈》，也就是中国第一部水墨动画片的意象：
 * 宣纸底、淡墨晕染、几只墨点似的小蝌蚪摆着尾巴游过去，最后在荷叶边上找到青蛙妈妈。
 * 实现上不是位图序列帧，全部是 Canvas 现画的矢量墨迹，任何屏幕密度都不会糊，
 * 也不用往 APK 里塞几十张图。
 *
 * 时间轴（占比按 [TotalMillis] 归一）：
 * - 0.00–0.10 宣纸铺开；
 * - 0.06–0.50 藤黄、草绿、赭石三层淡彩化开（“彩墨”里的那点彩）；
 * - 0.14–0.78 五只小蝌蚪从左侧水面游向画面中部，尾巴正弦摆动；
 * - 0.50–0.72 青蛙妈妈在荷叶上显影；
 * - 0.72–0.90 蝌蚪围到妈妈身边，题字「小蝌蚪找妈妈」落到画面上方；
 * - 0.90–1.00 整幅淡出，交还首屏。
 *
 * 播放时机很关键：系统启动遮罩（androidx SplashScreen）还在的时候这一层是透明的，
 * 等 [StartupGate.contentReady] 变真、遮罩撤场之后才从第一帧开始播，
 * 否则动画前半段会被系统遮罩白白盖掉。
 */
private const val TotalMillis = 2100

/** 同时出场的小蝌蚪数量。 */
private const val TadpoleCount = 5

/** 淡墨：主体线条与蝌蚪。 */
private val InkColor = Color(0xFF2A2724)

/** 淡彩三色：草绿、藤黄、赭石，只用来化开底色，不参与主体。 */
private val WashGreen = Color(0xFF7DA45F)
private val WashYellow = Color(0xFFD9B44A)
private val WashOchre = Color(0xFFB0704A)

/** 题字。 */
private const val SplashTitle = "小蝌蚪找妈妈"

@Composable
fun InkLaunchSplash(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var started by remember { mutableStateOf(false) }
    val textMeasurer = rememberTextMeasurer()
    // 字号按屏宽取比例，保证大小屏观感一致；文本只排版一次，绘制时只改透明度
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val titleStyle = remember(screenWidthDp) {
        TextStyle(color = InkColor, fontSize = (screenWidthDp * 0.058f).sp, letterSpacing = 4.sp)
    }
    val titleLayout = remember(titleStyle) { textMeasurer.measure(text = SplashTitle, style = titleStyle) }
    // 宣纸色不写死在这，直接取启动遮罩用的同一个颜色资源，两边永远一致
    val paperColor = colorResource(R.color.ink_splash_paper)

    // 系统遮罩没退场之前不推进进度，保证用户看到的是完整的一段
    LaunchedEffect(Unit) {
        while (!StartupGate.contentReady) delay(16L)
        started = true
    }

    LaunchedEffect(started) {
        if (!started) return@LaunchedEffect
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = TotalMillis, easing = LinearEasing),
        )
        // 正常播完；被点击打断时 animateTo 会被取消，走不到这里，由点击那边收尾
        onFinished()
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            // 任意位置点一下就直接进首屏，不让一段动画挡住正常使用
            .pointerInput(Unit) {
                detectTapGestures {
                    scope.launch { progress.snapTo(1f) }
                    onFinished()
                }
            },
    ) {
        val p = progress.value
        if (p <= 0.001f) return@Canvas
        val w = size.width
        val h = size.height
        // 末段整层淡出，和首屏之间不留硬切
        val layerAlpha = 1f - ((p - 0.90f) / 0.10f).coerceIn(0f, 1f)
        if (layerAlpha <= 0f) return@Canvas

        drawPaper(w, h, (p / 0.10f).coerceIn(0f, 1f), layerAlpha, paperColor)
        drawWashes(w, h, p, layerAlpha)
        drawRipples(w, h, p, layerAlpha)

        // 青蛙妈妈：0.50 开始显影，之后一直留在画上
        val frogRaw = ((p - 0.50f) / 0.22f).coerceIn(0f, 1f)
        val frogIn = frogRaw * frogRaw * (3f - 2f * frogRaw)
        val frogCenter = Offset(w * 0.58f, h * 0.58f)
        val frogSize = w * 0.40f
        if (frogIn > 0f) {
            drawLotusLeaf(frogCenter, frogSize, frogIn, w, layerAlpha)
            drawFrog(frogCenter, frogSize, frogIn * layerAlpha, (p - 0.50f) * 6f)
        }

        // 小蝌蚪：0.14 出发，0.78 到齐，之后只在终点附近轻轻浮动
        val swim = ((p - 0.14f) / 0.64f).coerceIn(0f, 1f)
        val swimT = 1f - (1f - swim) * (1f - swim) * (1f - swim)
        if (swim > 0f) {
            for (i in 0 until TadpoleCount) {
                val from = Offset(-w * 0.08f + i * w * 0.012f, h * 0.34f + i * h * 0.085f)
                val control = Offset(w * 0.34f, h * 0.20f + i * h * 0.13f)
                val rest = Offset(
                    x = frogCenter.x - frogSize * (0.52f + 0.10f * (i % 3)),
                    y = frogCenter.y + frogSize * (-0.30f + 0.20f * i),
                )
                val pos = quadratic(from, control, rest, swimT)
                val tangent = quadraticTangent(from, control, rest, swimT)
                val heading = atan2(tangent.y, tangent.x) * 180f / PI.toFloat()
                // 到位之后绕着小圈飘，尾巴一直不停
                val idle = ((p - 0.78f) / 0.22f).coerceIn(0f, 1f)
                val bob = sin(p * 26f + i * 1.7f) * w * 0.008f
                val sway = cos(p * 18f + i) * w * 0.010f * idle
                drawTadpole(
                    center = Offset(pos.x + sway, pos.y + bob),
                    angle = heading + idle * sin(p * 20f + i) * 12f,
                    bodySize = w * (0.030f + 0.004f * (i % 2)),
                    tailPhase = p * 46f + i * 1.3f,
                    alpha = layerAlpha * swim,
                    ink = InkColor,
                )
            }
        }

        // 题字：0.72 落墨，像落款一样压在画面上方
        val titleIn = ((p - 0.72f) / 0.18f).coerceIn(0f, 1f)
        if (titleIn > 0f) {
            drawText(
                textLayoutResult = titleLayout,
                topLeft = Offset(
                    x = (w - titleLayout.size.width) / 2f,
                    // 轻轻往上浮一点，像墨刚落下去还在润
                    y = h * 0.115f - (1f - titleIn) * w * 0.02f,
                ),
                alpha = 0.86f * titleIn * layerAlpha,
            )
        }
    }
}

/** 宣纸：暖白底 + 一层极淡的顶光，避免整屏死白。 */
private fun DrawScope.drawPaper(
    w: Float,
    h: Float,
    alphaIn: Float,
    layerAlpha: Float,
    paperColor: Color,
) {
    drawRect(color = paperColor, alpha = layerAlpha * alphaIn)
    drawRect(
        color = Color.White,
        alpha = 0.26f * alphaIn * layerAlpha,
        topLeft = Offset.Zero,
        size = Size(w, h * 0.55f),
    )
}

/** 淡彩晕染：三团颜料从中心化开，位置错开，不抢主体的墨。 */
private fun DrawScope.drawWashes(w: Float, h: Float, p: Float, layerAlpha: Float) {
    val washIn = ((p - 0.06f) / 0.44f).coerceIn(0f, 1f)
    if (washIn <= 0f) return
    val spots = listOf(
        Triple(Offset(w * 0.30f, h * 0.36f), w * 0.46f, WashGreen),
        Triple(Offset(w * 0.74f, h * 0.30f), w * 0.34f, WashYellow),
        Triple(Offset(w * 0.56f, h * 0.74f), w * 0.50f, WashOchre),
    )
    spots.forEachIndexed { index, spot ->
        val center = spot.first
        val radius = spot.second * (0.70f + 0.50f * washIn)
        val color = spot.third
        val local = (washIn - index * 0.08f).coerceIn(0f, 1f)
        if (local <= 0f) return@forEachIndexed
        // 边缘完全透明，只留中间一抹，像水把颜料推开
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    color.copy(alpha = 0.16f),
                    color.copy(alpha = 0.07f),
                    Color.Transparent,
                ),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
            alpha = layerAlpha * local,
        )
    }
}

/** 水纹：底部几道横线，随进度轻轻荡，给静画面一点“水在动”的意思。 */
private fun DrawScope.drawRipples(w: Float, h: Float, p: Float, layerAlpha: Float) {
    val alpha = layerAlpha * (((p - 0.10f) / 0.30f).coerceIn(0f, 1f)) * 0.13f
    if (alpha <= 0f) return
    for (i in 0 until 3) {
        val y = h * (0.44f + i * 0.055f)
        val segment = w / 3f
        val path = Path().apply {
            moveTo(-w * 0.05f, y)
            for (s in 0 until 3) {
                val x0 = -w * 0.05f + segment * s
                quadraticBezierTo(
                    x0 + segment * 0.5f,
                    y + sin(p * 12f + s + i) * h * 0.006f,
                    x0 + segment,
                    y,
                )
            }
        }
        drawPath(
            path = path,
            color = InkColor.copy(alpha = alpha),
            style = Stroke(width = w * 0.004f),
        )
    }
}

/** 荷叶：青蛙脚下那一片，淡彩填充 + 淡墨勾边。 */
private fun DrawScope.drawLotusLeaf(
    center: Offset,
    frogSize: Float,
    alpha: Float,
    screenWidth: Float,
    layerAlpha: Float,
) {
    val leafCenter = Offset(center.x + frogSize * 0.04f, center.y + frogSize * 0.34f)
    val radius = frogSize * 0.62f
    val topLeft = Offset(leafCenter.x - radius, leafCenter.y - radius * 0.34f)
    val leafSize = Size(radius * 2f, radius * 0.68f)
    drawOval(
        color = WashGreen,
        topLeft = topLeft,
        size = leafSize,
        alpha = 0.24f * alpha * layerAlpha,
    )
    drawOval(
        color = InkColor,
        topLeft = topLeft,
        size = leafSize,
        alpha = 0.22f * alpha * layerAlpha,
        style = Stroke(width = screenWidth * 0.0035f),
    )
}

/**
 * 青蛙妈妈：蹲坐侧影，墨块身体、两只凸起的眼睛、两条折起的后腿。
 *
 * [bobPhase] 只让她轻轻起伏，不像静态贴图那样钉在画面上。
 */
private fun DrawScope.drawFrog(center: Offset, s: Float, alpha: Float, bobPhase: Float) {
    val cx = center.x
    val cy = center.y + sin(bobPhase) * s * 0.012f

    // 后腿：从身体两侧绕出去再收回，是水墨画里青蛙最好认的那两笔
    val legStroke = Stroke(width = s * 0.055f, cap = StrokeCap.Round)
    val leftLeg = Path().apply {
        moveTo(cx - s * 0.34f, cy + s * 0.06f)
        quadraticBezierTo(cx - s * 0.62f, cy + s * 0.20f, cx - s * 0.58f, cy + s * 0.40f)
        quadraticBezierTo(cx - s * 0.50f, cy + s * 0.30f, cx - s * 0.26f, cy + s * 0.26f)
    }
    val rightLeg = Path().apply {
        moveTo(cx + s * 0.34f, cy + s * 0.06f)
        quadraticBezierTo(cx + s * 0.62f, cy + s * 0.20f, cx + s * 0.58f, cy + s * 0.40f)
        quadraticBezierTo(cx + s * 0.50f, cy + s * 0.30f, cx + s * 0.26f, cy + s * 0.26f)
    }
    drawPath(leftLeg, InkColor.copy(alpha = 0.72f * alpha), style = legStroke)
    drawPath(rightLeg, InkColor.copy(alpha = 0.72f * alpha), style = legStroke)

    // 身体：先铺一层淡墨，再勾一道边，边缘不至于像矢量图那样硬
    val bodyTopLeft = Offset(cx - s * 0.40f, cy - s * 0.26f)
    val bodySize = Size(s * 0.80f, s * 0.62f)
    drawOval(
        color = InkColor,
        topLeft = bodyTopLeft,
        size = bodySize,
        alpha = 0.26f * alpha,
    )
    drawOval(
        color = InkColor,
        topLeft = bodyTopLeft,
        size = bodySize,
        alpha = 0.70f * alpha,
        style = Stroke(width = s * 0.026f),
    )

    // 前腿
    val armWidth = s * 0.042f
    drawLine(
        color = InkColor.copy(alpha = 0.60f * alpha),
        start = Offset(cx - s * 0.20f, cy + s * 0.20f),
        end = Offset(cx - s * 0.24f, cy + s * 0.40f),
        strokeWidth = armWidth,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = InkColor.copy(alpha = 0.60f * alpha),
        start = Offset(cx + s * 0.20f, cy + s * 0.20f),
        end = Offset(cx + s * 0.24f, cy + s * 0.40f),
        strokeWidth = armWidth,
        cap = StrokeCap.Round,
    )

    // 两只大眼睛：墨点 + 一点高光，是全画最“活”的地方
    listOf(-1f, 1f).forEach { side ->
        val eye = Offset(cx + side * s * 0.17f, cy - s * 0.34f)
        drawCircle(color = InkColor, alpha = 0.86f * alpha, radius = s * 0.115f, center = eye)
        drawCircle(
            color = Color.White,
            alpha = 0.80f * alpha,
            radius = s * 0.032f,
            center = Offset(eye.x - s * 0.030f, eye.y - s * 0.035f),
        )
    }

    // 嘴：一道上翘的弧，正对着游过来的孩子
    val mouth = Path().apply {
        moveTo(cx - s * 0.15f, cy + s * 0.02f)
        quadraticBezierTo(cx, cy + s * 0.13f, cx + s * 0.15f, cy + s * 0.02f)
    }
    drawPath(
        path = mouth,
        color = InkColor.copy(alpha = 0.70f * alpha),
        style = Stroke(width = s * 0.024f, cap = StrokeCap.Round),
    )
}

/**
 * 一只小蝌蚪：一个墨点当身子，一条越摆越细的曲线当尾巴。
 *
 * [angle] 是行进方向（角度制），整只按身体中心旋转，尾巴始终拖在身后。
 */
private fun DrawScope.drawTadpole(
    center: Offset,
    angle: Float,
    bodySize: Float,
    tailPhase: Float,
    alpha: Float,
    ink: Color,
) {
    if (alpha <= 0f) return
    rotate(degrees = angle, pivot = center) {
        val wag = sin(tailPhase) * bodySize * 0.9f
        val tail = Path().apply {
            moveTo(center.x - bodySize * 0.55f, center.y)
            quadraticBezierTo(
                center.x - bodySize * 1.35f,
                center.y + wag,
                center.x - bodySize * 2.60f,
                center.y + wag * 0.45f,
            )
        }
        drawPath(
            path = tail,
            color = ink.copy(alpha = 0.72f * alpha),
            style = Stroke(width = bodySize * 0.30f, cap = StrokeCap.Round),
        )
        // 身子
        drawOval(
            color = ink,
            topLeft = Offset(center.x - bodySize * 0.62f, center.y - bodySize * 0.44f),
            size = Size(bodySize * 1.24f, bodySize * 0.90f),
            alpha = alpha,
        )
        // 墨点外面再罩一层极淡的晕，像宣纸把墨吸开
        drawCircle(
            color = ink,
            alpha = 0.16f * alpha,
            radius = bodySize * 0.86f,
            center = center,
        )
    }
}

/** 二次贝塞尔取点。 */
private fun quadratic(p0: Offset, p1: Offset, p2: Offset, t: Float): Offset {
    val u = 1f - t
    return Offset(
        x = u * u * p0.x + 2f * u * t * p1.x + t * t * p2.x,
        y = u * u * p0.y + 2f * u * t * p1.y + t * t * p2.y,
    )
}

/** 二次贝塞尔切线，用来定蝌蚪的朝向。 */
private fun quadraticTangent(p0: Offset, p1: Offset, p2: Offset, t: Float): Offset {
    val u = 1f - t
    return Offset(
        x = 2f * u * (p1.x - p0.x) + 2f * t * (p2.x - p1.x),
        y = 2f * u * (p1.y - p0.y) + 2f * t * (p2.y - p1.y),
    )
}