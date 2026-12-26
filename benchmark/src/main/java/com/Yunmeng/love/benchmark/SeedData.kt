package com.Yunmeng.love.benchmark

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

/**
 * 压测前的数据播种。
 *
 * CI 模拟器是全新安装，书架空着，四个锚点一个都等不到，直接跑只会得到
 * “等不到界面锚点”的失败。这里先用界面操作播一次最小数据：一部作品 + 一章，
 * 让进页、打字、翻页这些场景有东西可点。
 *
 * 只在内存里记一次“已播过”，加上“锚点已存在就跳过”的双重判断，重复调用幂等。
 */

/** 书架空状态的主按钮，取自 strings.xml 的 bookshelf_empty_create。 */
private const val CREATE_NOVEL_TEXT = "新建小说"

/** 作品页顶栏新建章节图标的无障碍描述，取自 strings.xml 的 writer_new_chapter。 */
private const val NEW_CHAPTER_DESC = "新建章节"

/** 弹窗确认按钮，取自 strings.xml 的 action_confirm。 */
private const val CONFIRM_TEXT = "确定"

/** 播种用作品名，随便取，只要稳定。 */
private const val SEED_NOVEL_TITLE = "压测样本"

/** 播种用章节名。 */
private const val SEED_CHAPTER_TITLE = "第一章"

private const val SEED_WAIT_MS = 10_000L

/** Compose 的可编辑文本在无障碍树里就是 EditText 类名，用类名找比找 testTag 稳。 */
private const val EDIT_FIELD_CLASS = "android.widget.EditText"

@Volatile
private var seeded = false

/**
 * 确保书架里至少有一部作品、作品里至少有一章。
 * 已播种过直接返回；没播种过就走一遍界面创建流程。
 */
internal fun seedLibraryIfNeeded(device: UiDevice, packageName: String) {
    if (seeded) return

    device.executeShellCommand("am start -W -n $packageName/.MainActivity")
    device.waitForIdle()

    // 上一轮已经播过，数据是落库的，重启也不会丢。
    if (device.wait(Until.hasObject(By.res(Tags.BOOKSHELF_CARD)), 2_000L)) {
        seeded = true
        device.pressHome()
        return
    }

    // 1. 书架空状态 → 新建小说
    device.find(By.text(CREATE_NOVEL_TEXT), "书架空状态的「$CREATE_NOVEL_TEXT」按钮").click()
    device.waitForIdle()

    // 2. 弹窗里填作品名
    device.typeIntoFirstField(SEED_NOVEL_TITLE)

    // 3. 确定
    device.clickText(CONFIRM_TEXT)

    // 4. 等作品卡片出现，再点进作品页
    device.wait(Until.findObject(By.res(Tags.BOOKSHELF_CARD)), SEED_WAIT_MS)
        ?: error("新建作品后书架仍然没有卡片：创建流程可能变了")
    device.find(By.res(Tags.BOOKSHELF_CARD), "书架作品卡片").click()
    device.waitForIdle()

    // 5. 作品页 → 新建章节
    device.find(By.desc(NEW_CHAPTER_DESC), "作品页「$NEW_CHAPTER_DESC」入口").click()
    device.waitForIdle()

    // 6. 填章节名并确定
    device.typeIntoFirstField(SEED_CHAPTER_TITLE)
    device.clickText(CONFIRM_TEXT)

    // 7. 新建章节成功后应用会直接跳进编辑器，因此编辑器正文或章节卡片任一出现即算成功
    device.wait(Until.findObject(By.res(Tags.EDITOR_BODY)), SEED_WAIT_MS)
        ?: device.wait(Until.findObject(By.res(Tags.CHAPTER_CARD)), SEED_WAIT_MS)
        ?: error("新建章节后既没进编辑器也没有章节卡片：创建流程可能变了")
    device.waitForIdle()

    // 8. 退回书架，把界面留在干净状态
    device.pressBack()
    device.waitForIdle()
    device.pressBack()
    device.waitForIdle()
    device.pressHome()

    seeded = true
}

private fun UiDevice.find(selector: BySelector, what: String): UiObject2 {
    return requireNotNull(wait(Until.findObject(selector), SEED_WAIT_MS)) {
        "播种时找不到$what"
    }
}

private fun UiDevice.clickText(text: String) {
    val node = requireNotNull(wait(Until.findObject(By.text(text)), SEED_WAIT_MS)) {
        "播种时找不到文案为「$text」的按钮"
    }
    node.click()
    waitForIdle()
    // 弹窗入场动画走完再继续，否则下一句会点到还没落位的控件上。
    Thread.sleep(500L)
}

private fun UiDevice.typeIntoFirstField(text: String) {
    val field = requireNotNull(wait(Until.findObject(By.clazz(EDIT_FIELD_CLASS)), SEED_WAIT_MS)) {
        "弹窗里没有输入框，创建流程可能变了"
    }
    field.click()
    waitForIdle()
    field.text = text
    waitForIdle()
    Thread.sleep(300L)
}