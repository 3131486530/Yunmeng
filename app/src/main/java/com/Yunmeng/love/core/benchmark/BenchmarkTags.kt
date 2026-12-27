package com.Yunmeng.love.core.benchmark

/**
 * macrobenchmark 用的稳定锚点。
 *
 * Compose 的 testTag 会以 resource-id 的形式出现在无障碍树里，UiAutomator 用 By.res(tag) 就能定位，
 * 这样压测脚本不必依赖随时会变的中文文案，也不必写死坐标。
 * 改名等于改压测脚本，两侧要同步。
 */
object BenchmarkTags {

    /** 书架封面卡片，点进去是作品页。 */
    const val BOOKSHELF_CARD = "benchmark_bookshelf_card"

    /** 作品页的章节卡片，点进去是编辑器。 */
    const val CHAPTER_CARD = "benchmark_chapter_card"

    /** 编辑器正文输入区，冷启动与打字场景都靠它判断“可交互”。 */
    const val EDITOR_BODY = "benchmark_editor_body"

    /** 阅读模式的翻页容器，翻页场景靠它判断页面已就绪。 */
    const val READER_PAGER = "benchmark_reader_pager"

    /** 写作台主页的内容容器，空库时也存在，用作直达入口落地成功的判据。 */
    const val WORKSPACE_HOME = "benchmark_workspace_home"

    /** 阅读器主页（挑作品那一屏）的内容容器，空库时也存在，同样用作直达落点判据。 */
    const val READER_HOME = "benchmark_reader_home"
}