package com.Yunmeng.love.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as GraphicsCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.Yunmeng.love.R
import com.Yunmeng.love.core.startup.StartupGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.random.Random

/**
 * 启动页上的彩墨《小蝌蚪找妈妈》：宣纸底 + 五幕蝌蚪游动找妈妈。
 *
 * 场景与动画节奏按参考文件 `彩墨启动动画_小蝌蚪找妈妈.html` 复刻：
 * 宣纸、墨色洇晕、水波、水草、荷叶、鲤鱼、乌龟、青蛙妈妈、两只小青蛙，都是 SVG 路径逐条搬到 Canvas 上画的；
 * 小蝌蚪那七只按五幕路线游、长腿、缩尾、换皮，和网页版共用一套参数。
 * 启动页不等整段演完：到最后一幕就淡出，中途点一下也能跳过。
 */
@Composable
fun InkLaunchSplash(onFinished: () -> Unit) {
    val paperColor = colorResource(R.color.ink_splash_paper)
    val density = LocalDensity.current

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val paperImage = remember(canvasSize, paperColor) {
        if (canvasSize.width > 8 && canvasSize.height > 8) {
            buildPaper(canvasSize.width, canvasSize.height, density, paperColor)
        } else {
            null
        }
    }

    // 场景节点解析有几百条路径，放后台先热一遍，别卡在第一帧
    var sceneReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) { InkScene.roots.size }
        sceneReady = true
    }

    var started by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var skipRequested by remember { mutableStateOf(false) }

    // 等系统启动遮罩撤场后才开始计时，避免动画在遮罩后面空转
    LaunchedEffect(Unit) {
        while (!StartupGate.contentReady) delay(16L)
        started = true
        var origin = 0L
        while (true) {
            withFrameNanos { now ->
                if (origin == 0L) origin = now
                elapsedMs = (now - origin) / 1_000_000L
            }
        }
    }

    val fadeOut = remember { Animatable(1f) }
    var finishing by remember { mutableStateOf(false) }
    LaunchedEffect(started, skipRequested) {
        if (!started || finishing) return@LaunchedEffect
        if (!skipRequested) {
            // 演到最后一幕再收，不然看不到「找到妈妈」
            snapshotFlow { elapsedMs }.first { it >= MinVisibleMillis }
        }
        finishing = true
        fadeOut.animateTo(
            targetValue = 0f,
            animationSpec = tween(
                durationMillis = if (skipRequested) 200 else FadeOutMillis,
                easing = LinearEasing,
            ),
        )
        onFinished()
    }

    val field = remember { InkTadpoleField() }
    val topAlphas = remember { HashMap<String, Float>() }
    // 用普通数组存上一帧的位置：这两个值每帧都在变，放进 snapshot state 会每帧重组一次
    val lastLoop = remember { longArrayOf(-1L) }

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { skipRequested = true })
                },
        ) {
            val measured = IntSize(size.width.toInt(), size.height.toInt())
            if (measured != canvasSize) canvasSize = measured
            drawRect(paperColor)
            paperImage?.let { drawImage(it, dstSize = canvasSize) }
            if (!sceneReady) return@Canvas

            val loopMs = elapsedMs % InkTadpoleField.LoopMillis
            if (loopMs < lastLoop[0]) field.reset()
            lastLoop[0] = loopMs

            // 一轮播完墨色淡去，再重回池塘
            val loopFade = if (loopMs > InkTadpoleField.LoopMillis - InkTadpoleField.FadeMillis) {
                (InkTadpoleField.LoopMillis - loopMs) / InkTadpoleField.FadeMillis.toFloat()
            } else {
                1f
            }
            val sceneAlpha = fadeOut.value * loopFade.coerceIn(0f, 1f)
            val stage = (loopMs / InkTadpoleField.StageMillis).toInt()

            // 750×1334 的 viewBox 等比铺满，短边不留缝
            val fit = max(size.width / InkSceneData.VIEW_WIDTH, size.height / InkSceneData.VIEW_HEIGHT)
            val offsetX = (size.width - InkSceneData.VIEW_WIDTH * fit) / 2f
            val offsetY = (size.height - InkSceneData.VIEW_HEIGHT * fit) / 2f
            withTransform({
                translate(offsetX, offsetY)
                scale(fit, fit, Offset.Zero)
            }) {
                for (root in InkScene.roots) {
                    val target = InkScene.targetAlpha(root.top, stage)
                    val current = topAlphas[root.top] ?: target
                    val next = current + (target - current) * 0.05f
                    topAlphas[root.top] = next
                    if (next > 0.004f) drawInkNode(root, loopMs, next * sceneAlpha)
                }
                field.update(loopMs, stage)
                field.draw(this, loopMs, stage)
            }
        }
    }
}

/** 演到这一毫秒就准备淡出：正好是五幕走完、整群聚到荷叶边的时候。 */
private const val MinVisibleMillis = 5250L

private const val FadeOutMillis = 620

/** 宣纸底：一层纸色 + 两团很淡的彩墨晕染 + 纸纤维 + 四角压暗，整块预渲染一次。 */
private fun buildPaper(width: Int, height: Int, density: androidx.compose.ui.unit.Density, paper: Color): ImageBitmap {
    val bitmap = ImageBitmap(width, height)
    val canvas = GraphicsCanvas(bitmap)
    CanvasDrawScope().draw(
        density = density,
        layoutDirection = LayoutDirection.Ltr,
        canvas = canvas,
        size = Size(width.toFloat(), height.toFloat()),
    ) {
        val maxDim = max(size.width, size.height)
        drawRect(paper)
        // 右上偏暖、左下偏青，像宣纸上先铺了两笔淡彩
        drawRect(
            Brush.radialGradient(
                colorStops = arrayOf(0f to Color(0x1AC9A96B), 1f to Color(0x00C9A96B)),
                center = Offset(size.width * 0.76f, size.height * 0.10f),
                radius = maxDim * 0.62f,
            ),
        )
        drawRect(
            Brush.radialGradient(
                colorStops = arrayOf(0f to Color(0x168FA8AD), 1f to Color(0x008FA8AD)),
                center = Offset(size.width * 0.18f, size.height * 0.72f),
                radius = maxDim * 0.58f,
            ),
        )
        // 纸纤维：细短线随机铺，颜色压在纸色里只留一点粗粝感
        val random = Random(20270101)
        repeat(260) {
            val y = random.nextFloat() * size.height
            val x = random.nextFloat() * size.width
            val len = (size.width * 0.02f) + random.nextFloat() * (size.width * 0.12f)
            val slope = (random.nextFloat() - 0.5f) * 2.2f
            val tone = if (random.nextBoolean()) Color(0x146B5A41) else Color(0x10FFFFFF)
            drawLine(
                color = tone,
                start = Offset(x, y),
                end = Offset(x + len, y + slope),
                strokeWidth = 0.8f + random.nextFloat() * 1.1f,
            )
        }
        // 四角压暗，收出纸的边
        drawRect(
            Brush.radialGradient(
                colorStops = arrayOf(0f to Color(0x00000000), 0.62f to Color(0x06000000), 1f to Color(0x1A3A2C18)),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = maxDim * 0.78f,
            ),
        )
    }
    return bitmap
}