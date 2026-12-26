package com.Yunmeng.love.baselineprofile

import android.view.KeyEvent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test

/**
 * 在真机上跑一遍关键路径，采集 AOT 编译热点，产出 Baseline Profile。
 *
 * 覆盖范围与压测的 5 个场景一致：冷启动 → 书架滚动 → 进编辑器 → 键盘打字 → 阅读翻页。
 * 注意这里不追求测时间，只追求把这条路上会执行的方法都走一遍。
 */
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(
        packageName = PACKAGE_NAME,
        // 冷启动路径优先，进 startup profile，让首帧前的类加载也走 AOT
        includeInStartupProfile = true,
    ) {
        pressHome()

        // 场景1：冷启动到书架可交互
        startActivityAndWait()
        awaitTag(BOOKSHELF_CARD)

        // 场景5：书架滚动
        repeat(2) { device.scrollDownOnce() }
        device.waitForIdle()

        // 场景2：进编辑器
        awaitTag(BOOKSHELF_CARD).click()
        device.waitForIdle()
        awaitTag(CHAPTER_CARD).click()
        device.waitForIdle()
        awaitTag(EDITOR_BODY).click()
        device.waitForIdle()

        // 场景3：键盘打字
        repeat(TYPED_CHARS) {
            device.pressKeyCode(KeyEvent.KEYCODE_A)
        }
        device.waitForIdle()

        // 退出编辑器，回到作品页
        device.pressBack()
        device.waitForIdle()

        // 场景4：阅读翻页
        awaitTag(CHAPTER_CARD)
        device.wait(Until.findObject(By.desc(READ_CHAPTER_DESC)), WAIT_MS)?.click()
        device.waitForIdle()
        repeat(FLIP_COUNT) {
            flipPage()
        }
        device.waitForIdle()
    }

    private fun MacrobenchmarkScope.awaitTag(tag: String) =
        requireNotNull(device.wait(Until.findObject(By.res(tag)), WAIT_MS)) {
            "生成 profile 时找不到界面锚点 $tag，采集会不完整，直接失败"
        }

    private fun MacrobenchmarkScope.flipPage() {
        val pager = awaitTag(READER_PAGER)
        val bounds = pager.visibleBounds
        device.swipe(
            bounds.right - bounds.width() / 8,
            bounds.centerY(),
            bounds.left + bounds.width() / 8,
            bounds.centerY(),
            12,
        )
    }

    private companion object {
        const val PACKAGE_NAME = "com.Yunmeng.love"
        const val WAIT_MS = 5_000L
        const val TYPED_CHARS = 40
        const val FLIP_COUNT = 3

        const val BOOKSHELF_CARD = "benchmark_bookshelf_card"
        const val CHAPTER_CARD = "benchmark_chapter_card"
        const val EDITOR_BODY = "benchmark_editor_body"
        const val READER_PAGER = "benchmark_reader_pager"
        const val READ_CHAPTER_DESC = "阅读本章"
    }
}

private fun UiDevice.scrollDownOnce() {
    swipe(displayWidth / 2, displayHeight * 3 / 4, displayWidth / 2, displayHeight / 4, 12)
}