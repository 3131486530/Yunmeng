package com.Yunmeng.love.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 冷启动场景：从进程未起，到书架第一批数据画出来（首屏可点）为止。
 *
 * 两个用例分别对应“没有编译产物”和“有 Baseline Profile”两种真实条件，
 * 两者差值就是阶段1 Baseline Profile 的实际收益。
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    /** 全新安装的机器上书架是空的，先播一部作品，冷启动才等得到书架卡片锚点。 */
    @Before
    fun seedLibrary() {
        seedLibraryIfNeeded(
            UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()),
            TARGET_PACKAGE,
        )
    }

    /** 无预编译：冷启动最差情况，用来当基线。 */
    @Test
    fun coldStartupNoCompilation() = measureColdStartup(CompilationMode.None())

    /** 有 Baseline Profile：接近用户装完包用几天后的状态。 */
    @Test
    fun coldStartupBaselineProfile() = measureColdStartup(CompilationMode.Partial())

    private fun measureColdStartup(compilationMode: CompilationMode) = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric(), StartupTimingMetric()),
        compilationMode = compilationMode,
        iterations = 10,
        startupMode = StartupMode.COLD,
        setupBlock = {
            pressHome()
        },
    ) {
        startActivityAndWait()
        // 冷启动的终点不是首帧，而是书架卡片真的能点；所以一直等到锚点出现。
        awaitTag(Tags.BOOKSHELF_CARD)
    }
}