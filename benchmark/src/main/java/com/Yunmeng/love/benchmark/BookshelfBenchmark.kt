package com.Yunmeng.love.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 书架滚动：首屏出来之后连续上滑，量列表滚动时的帧耗时。
 * 书架数据量大的时候，整表刷新与封面解码都会在这里暴露出来。
 */
@RunWith(AndroidJUnit4::class)
class BookshelfBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun scrollBookshelf() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = 10,
        startupMode = StartupMode.WARM,
        setupBlock = {
            startActivityAndWait()
            awaitTag(Tags.BOOKSHELF_CARD)
        },
    ) {
        repeat(SCROLL_COUNT) {
            device.scrollDownOnce()
        }
    }

    private companion object {
        const val SCROLL_COUNT = 4
    }
}