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
 * 阅读翻页：页面已就绪后连续翻 5 页，量翻页时的帧耗时。
 * 现在翻页是整篇量测分页，所以这个数最能反映阶段4按块量测的收益。
 */
@RunWith(AndroidJUnit4::class)
class ReaderBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun flipPages() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = 10,
        startupMode = StartupMode.WARM,
        setupBlock = {
            startActivityAndWait()
            openFirstNovel()
            openFirstChapterInReader()
            awaitTag(Tags.READER_PAGER)
        },
    ) {
        repeat(FLIP_COUNT) {
            flipReaderPage()
        }
    }

    private companion object {
        const val FLIP_COUNT = 5
    }
}