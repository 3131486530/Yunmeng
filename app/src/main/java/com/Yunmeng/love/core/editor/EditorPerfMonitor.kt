package com.Yunmeng.love.core.editor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * 编辑器输入链路性能探针。
 *
 * 只保留「最近一次」与「累计次数」，不做平均、不落盘、不上传，纯粹给真机诊断角标读数用：
 * - 显示变换耗时：每次输出变换把正文重新拼一遍的耗时，跟章节长度强相关；
 * - 排版回调耗时：Compose 拿到新的 TextLayoutResult 的耗时，反映整篇重排代价；
 * - 重组次数：诊断角标自己每次重组 +1，用来确认拆组件后按键是否还在整屏重组；
 * - 超时帧数：帧总耗时超过 16.67ms 的次数，反映实际看到卡顿的频率。
 *
 * 计数用原子量而不是 Compose State，避免探针自己变成新的重组源；
 * 角标按固定间隔主动取快照，读数字才重组。
 */
object EditorPerfMonitor {

    /** 一帧超过这个时长就记一次掉帧，对应 60Hz 的单帧预算。 */
    private const val JANK_NANOS = 16_666_667L

    /**
     * 角标显示与帧统计共用同一个开关。
     *
     * 5.5.27 里帧统计挂在 BuildConfig.DEBUG 上，而 CI 出的是 release 包，
     * 结果角标照常显示、帧监听压根没注册，读数永远是「帧 0 · 掉帧 0 · 最长 0.0ms」，
     * 分不清是真不卡还是没采到。这里改成与角标同生死的常量开关。
     */
    const val FRAME_STATS_ENABLED = true

    @Volatile
    var lastTransformNanos: Long = 0L
        private set

    /**
     * 进程内第一次显示变换的耗时。
     *
     * 5.5.28 真机上这一项长期显示「首 0ms」：进程里第一次变换基本都发生在空章节或极短文本上
     * （编辑器预组合时正文尚未加载），耗时不足 0.5ms，%.0f 出来就是 0，
     * 于是「首」根本代表不了长章节冷启动的代价。字段保留只为兼容，
     * 判读冷启动改看「最」——最慢一次变换，长章节首屏必然落在那里。
     */
    @Volatile
    var firstTransformNanos: Long = 0L
        private set

    /** 最慢一次显示变换：长章节首屏整篇变换、特定输入路径的尖峰都会落在这里。 */
    @Volatile
    var maxTransformNanos: Long = 0L
        private set

    /** 最近一次变换的分段耗时：准备段 = 扫描段落 + 逐点插入；样式段 = 收集 + addStyle。 */
    @Volatile
    var lastPrepNanos: Long = 0L
        private set

    @Volatile
    var lastStyleNanos: Long = 0L
        private set

    /** 分段耗时各自的最慢值，用来给「近」的几十毫秒尖峰归因。 */
    @Volatile
    var maxPrepNanos: Long = 0L
        private set

    @Volatile
    var maxStyleNanos: Long = 0L
        private set

    /** 最慢一次排版回调延迟：单字段架构下每次按键都要整篇重排，这一项才是天花板所在。 */
    @Volatile
    var maxLayoutNanos: Long = 0L
        private set

    @Volatile
    var lastLayoutNanos: Long = 0L
        private set

    private val transformCount = AtomicInteger()
    private val layoutCount = AtomicInteger()
    private val recomposeCount = AtomicInteger()
    private val frameCount = AtomicInteger()
    private val jankCount = AtomicInteger()
    private val maxFrameNanos = AtomicLong()

    /** 变换耗时超过一帧预算的次数：按键被拖到掉帧的频次。 */
    private val slowTransformCount = AtomicInteger()

    /** 排版延迟超过一帧预算的次数。 */
    private val layoutSpikeCount = AtomicInteger()

    /** 显示变换结束时刻，用来量「变换做完到排版回调」这段延迟。 */
    @Volatile
    private var transformEndNanos: Long = 0L

    /** 一次按键的重排延迟超过这个值就当作无效样本丢弃，避免退到后台再回来时读数失真。 */
    private const val MAX_LAYOUT_SAMPLE_NANOS = 500_000_000L

    /** 给显示变换计时：内部只包一层纳秒计时，不改变输出结果。 */
    fun <T> measureTransform(block: () -> T): T {
        val startedAt = System.nanoTime()
        try {
            return block()
        } finally {
            val elapsed = System.nanoTime() - startedAt
            lastTransformNanos = elapsed
            if (transformCount.incrementAndGet() == 1) firstTransformNanos = elapsed
            if (elapsed > maxTransformNanos) maxTransformNanos = elapsed
            if (elapsed > JANK_NANOS) slowTransformCount.incrementAndGet()
            transformEndNanos = System.nanoTime()
        }
    }

    /**
     * 记一次变换内部的分段耗时。
     *
     * 稳态角标里「近」在 8ms 与 84ms 之间大幅跳动，只看总时无法判断尖峰出自哪一段：
     * 是段落扫描 + 逐点插入（准备段），还是句首、对话、命中收集与 addStyle（样式段）。
     * 两段的最慢值都留下，真机再出现数十毫秒尖峰能直接归因，不必再盲猜。
     */
    fun recordTransformBreakdown(prepNanos: Long, styleNanos: Long) {
        lastPrepNanos = prepNanos
        lastStyleNanos = styleNanos
        if (prepNanos > maxPrepNanos) maxPrepNanos = prepNanos
        if (styleNanos > maxStyleNanos) maxStyleNanos = styleNanos
    }

    /**
     * 记一次排版回调：耗时取「显示变换结束 → onTextLayout 回调」的间隔。
     *
     * 回调进来时排版已经算完，getResult() 只是取结果，真正贵的是这段等待，
     * 所以这里量的是变换到排版完成之间的延迟，恰好等于一次按键要等多久才看到字。
     */
    fun recordLayoutSinceLastTransform() {
        // 取一次就把标记消费掉：否则停在页面上不动时，任何一次 layout 回调都会把
        // 「上次变换到现在」的等待时长算成排版耗时，读数能虚高到几百毫秒。
        val startedAt = transformEndNanos
        if (startedAt == 0L) return
        transformEndNanos = 0L
        val elapsed = System.nanoTime() - startedAt
        if (elapsed < 0L || elapsed > MAX_LAYOUT_SAMPLE_NANOS) return
        recordLayout(elapsed)
    }

    fun recordLayout(elapsedNanos: Long) {
        lastLayoutNanos = elapsedNanos
        layoutCount.incrementAndGet()
        if (elapsedNanos > maxLayoutNanos) maxLayoutNanos = elapsedNanos
        if (elapsedNanos > JANK_NANOS) layoutSpikeCount.incrementAndGet()
    }

    fun recordRecompose() {
        recomposeCount.incrementAndGet()
    }

    fun recordFrame(elapsedNanos: Long) {
        frameCount.incrementAndGet()
        if (elapsedNanos > JANK_NANOS) jankCount.incrementAndGet()
        maxFrameNanos.updateAndGet { current -> if (elapsedNanos > current) elapsedNanos else current }
    }

    fun reset() {
        lastTransformNanos = 0L
        firstTransformNanos = 0L
        maxTransformNanos = 0L
        lastPrepNanos = 0L
        lastStyleNanos = 0L
        maxPrepNanos = 0L
        maxStyleNanos = 0L
        lastLayoutNanos = 0L
        maxLayoutNanos = 0L
        transformEndNanos = 0L
        transformCount.set(0)
        slowTransformCount.set(0)
        layoutSpikeCount.set(0)
        layoutCount.set(0)
        recomposeCount.set(0)
        frameCount.set(0)
        jankCount.set(0)
        maxFrameNanos.set(0L)
    }

    fun snapshot(): Snapshot = Snapshot(
        transformNanos = lastTransformNanos,
        firstTransformNanos = firstTransformNanos,
        maxTransformNanos = maxTransformNanos,
        prepNanos = lastPrepNanos,
        styleNanos = lastStyleNanos,
        maxPrepNanos = maxPrepNanos,
        maxStyleNanos = maxStyleNanos,
        slowTransformCount = slowTransformCount.get(),
        layoutNanos = lastLayoutNanos,
        maxLayoutNanos = maxLayoutNanos,
        layoutSpikeCount = layoutSpikeCount.get(),
        transformCount = transformCount.get(),
        layoutCount = layoutCount.get(),
        recomposeCount = recomposeCount.get(),
        frameCount = frameCount.get(),
        jankCount = jankCount.get(),
        maxFrameNanos = maxFrameNanos.get(),
    )

    data class Snapshot(
        val transformNanos: Long,
        val firstTransformNanos: Long,
        val maxTransformNanos: Long,
        val prepNanos: Long,
        val styleNanos: Long,
        val maxPrepNanos: Long,
        val maxStyleNanos: Long,
        val slowTransformCount: Int,
        val layoutNanos: Long,
        val maxLayoutNanos: Long,
        val layoutSpikeCount: Int,
        val transformCount: Int,
        val layoutCount: Int,
        val recomposeCount: Int,
        val frameCount: Int,
        val jankCount: Int,
        val maxFrameNanos: Long,
    ) {
        val transformMillis: Float get() = transformNanos / 1_000_000f
        val firstTransformMillis: Float get() = firstTransformNanos / 1_000_000f
        val maxTransformMillis: Float get() = maxTransformNanos / 1_000_000f
        val prepMillis: Float get() = prepNanos / 1_000_000f
        val styleMillis: Float get() = styleNanos / 1_000_000f
        val maxPrepMillis: Float get() = maxPrepNanos / 1_000_000f
        val maxStyleMillis: Float get() = maxStyleNanos / 1_000_000f
        val layoutMillis: Float get() = layoutNanos / 1_000_000f
        val maxLayoutMillis: Float get() = maxLayoutNanos / 1_000_000f
        val maxFrameMillis: Float get() = maxFrameNanos / 1_000_000f
    }
}

/**
 * 采集本窗口的帧耗时。诊断角标只在调试开关打开时挂载，关掉就完全不注册监听。
 */
@Composable
fun EditorFrameStats(enabled: Boolean) {
    if (!enabled) return
    val context = LocalContext.current
    DisposableEffect(context) {
        val window = context.findActivityWindow()
        if (window == null) {
            onDispose { }
        } else {
            val thread = HandlerThread("editor-frame-stats").apply { start() }
            val handler = Handler(thread.looper)
            val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
                EditorPerfMonitor.recordFrame(metrics.getMetric(FrameMetrics.TOTAL_DURATION))
            }
            window.addOnFrameMetricsAvailableListener(listener, handler)
            onDispose {
                window.removeOnFrameMetricsAvailableListener(listener)
                thread.quitSafely()
            }
        }
    }
}

private fun Context.findActivityWindow(): Window? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current.window
        current = current.baseContext
    }
    return (current as? Activity)?.window
}
