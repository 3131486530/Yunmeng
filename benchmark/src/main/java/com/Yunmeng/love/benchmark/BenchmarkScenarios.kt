package com.Yunmeng.love.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

/** 被测应用包名。 */
internal const val TARGET_PACKAGE = "com.Yunmeng.love"

/**
 * 与 :app 里的 com.Yunmeng.love.core.benchmark.BenchmarkTags 一一对应。
 * 测试模块不能依赖业务模块的类，只能在这里重复一份常量，改动必须两边同步。
 */
internal object Tags {
    const val BOOKSHELF_CARD = "benchmark_bookshelf_card"
    const val CHAPTER_CARD = "benchmark_chapter_card"
    const val EDITOR_BODY = "benchmark_editor_body"
    const val READER_PAGER = "benchmark_reader_pager"
}

/** 作品页章节卡片上的“阅读本章”按钮描述。 */
private const val READ_CHAPTER_DESC = "阅读本章"

private const val WAIT_MS = 5_000L

internal fun MacrobenchmarkScope.awaitTag(tag: String, timeoutMs: Long = WAIT_MS): UiObject2 {
    return requireNotNull(device.wait(Until.findObject(By.res(tag)), timeoutMs)) {
        "等不到界面锚点 $tag：上一屏没走完，这次的帧数据不可信，直接判失败"
    }
}

/** 书架 → 第一个作品。 */
internal fun MacrobenchmarkScope.openFirstNovel() {
    awaitTag(Tags.BOOKSHELF_CARD).click()
    device.waitForIdle()
}

/** 作品页 → 第一章编辑器。 */
internal fun MacrobenchmarkScope.openFirstChapter() {
    awaitTag(Tags.CHAPTER_CARD).click()
    device.waitForIdle()
}

/** 作品页 → 阅读本章（章节卡片右侧的阅读按钮）。 */
internal fun MacrobenchmarkScope.openFirstChapterInReader() {
    awaitTag(Tags.CHAPTER_CARD)
    val entry = requireNotNull(device.wait(Until.findObject(By.desc(READ_CHAPTER_DESC)), WAIT_MS)) {
        "找不到“$READ_CHAPTER_DESC”入口：作品页结构可能变了"
    }
    entry.click()
    device.waitForIdle()
}

/** 点一下正文，把焦点和输入法都拉起来，之后按的键才会进正文。 */
internal fun MacrobenchmarkScope.focusEditorBody() {
    awaitTag(Tags.EDITOR_BODY).click()
    device.waitForIdle()
}

/** 在阅读页向右滑一页（自定义翻页，不是 Pager，只能靠手势）。 */
internal fun MacrobenchmarkScope.flipReaderPage() {
    val pager = awaitTag(Tags.READER_PAGER)
    val bounds = pager.visibleBounds
    device.swipe(
        bounds.right - bounds.width() / 8,
        bounds.centerY(),
        bounds.left + bounds.width() / 8,
        bounds.centerY(),
        12,
    )
}

/** 在书架纵向滚一屏。 */
internal fun UiDevice.scrollDownOnce() {
    val height = displayHeight
    val width = displayWidth
    swipe(width / 2, height * 3 / 4, width / 2, height / 4, 12)
}