package com.Yunmeng.love.benchmark

import android.view.KeyEvent
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 编辑器场景：进页与打字。
 *
 * 进页量的是“点开章节 → 正文真的摆出来”，这一段是单字段整篇排版最贵的地方；
 * 打字量的是稳态每键到帧的耗时，也就是一帧 16.7ms 的预算守不守得住。
 */
@RunWith(AndroidJUnit4::class)
class EditorBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    /** 全新安装的机器上书架是空的，先播一部作品一章，后面才点得到锚点。 */
    @Before
    fun seedLibrary() {
        seedLibraryIfNeeded(
            UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()),
            TARGET_PACKAGE,
        )
    }

    /** 进编辑器：热进程，只量进页那一屏。 */
    @Test
    fun openEditor() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = 10,
        startupMode = StartupMode.WARM,
        setupBlock = {
            startActivityAndWait()
            openFirstNovel()
        },
    ) {
        openFirstChapter()
        awaitTag(Tags.EDITOR_BODY)
    }

    /** 键盘打字：正文已聚焦、输入法已起，连按字符量每键的帧耗时。 */
    @Test
    fun typingInEditor() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = 10,
        startupMode = StartupMode.WARM,
        setupBlock = {
            startActivityAndWait()
            openFirstNovel()
            openFirstChapter()
            focusEditorBody()
        },
    ) {
        repeat(TYPED_CHAR_COUNT) {
            device.pressKeyCode(KeyEvent.KEYCODE_A)
        }
    }

    private companion object {
        /** 连打 60 个字符：够长到能看出稳态，又不至于把章节写长到改变排版成本。 */
        const val TYPED_CHAR_COUNT = 60
    }
}