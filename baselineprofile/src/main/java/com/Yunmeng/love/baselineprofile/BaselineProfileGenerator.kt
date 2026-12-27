package com.Yunmeng.love.baselineprofile

import android.view.KeyEvent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test

/**
 * 跑一遍关键路径，采集 AOT 编译热点，产出 Baseline Profile。
 *
 * 覆盖范围与压测的 5 个场景一致：冷启动 → 书架滚动 → 进编辑器 → 键盘打字 → 阅读翻页。
 * 注意这里不追求测时间，只追求把这条路上会执行的方法都走一遍。
 *
 * CI 的模拟器是全新安装，书架空着，四个锚点一个都等不到，直接跑只会得到
 * “等不到界面锚点”的失败。所以在采集前先用界面操作播一次最小数据：一部作品 + 一章。
 * 播种是幂等的：锚点已存在就跳过，重复跑不会堆出多部作品而改变采集到的路径。
 */
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        // 播种只是为了让书架里有可点的作品，失败不该中断采集：
        // 拿不到就降级成只采集冷启动路径，先保证有真实可用的 profile 产物。
        runCatching { seedLibraryIfNeeded(device) }
            .onFailure { println("降级：压测样本播种失败（${it.message}），继续采集冷启动路径") }
        runCatching { device.pressHome() }

        rule.collect(
            packageName = PACKAGE_NAME,
            // 冷启动路径优先，进 startup profile，让首帧前的类加载也走 AOT
            includeInStartupProfile = true,
        ) {
            pressHome()

            // 场景1：冷启动到书架可交互
            startActivityAndWait()

            // 场景2/3：直达写作台与阅读器主页。
            // 无 GPU 的模拟器上「点书架卡片 → 作品页 → 编辑器」这条链路整段不可用（界面文本恒空），
            // 而写作台、阅读器主页都是根路由、不需要 novelId，压测包可以用专用 extra 直接落过去。
            // am start 起的是同一进程里的新 Activity 实例，方法执行仍记在当前采集会话里。
            collectDirectEntry(device, ROUTE_WORKSPACE, WORKSPACE_HOME, "写作台")
            collectDirectEntry(device, ROUTE_READER, READER_HOME, "阅读器主页")
            // 阅读正文页要作品 ID 与章节 ID，压测包里由 MainActivity 现查库拼路由；
            // 它是本轮唯一还没被覆盖到的核心页面，落点用分页器锚点，落地后先翻几页再上下滚。
            collectDirectEntry(
                device = device,
                route = ROUTE_READER_DEEP,
                anchorTag = READER_PAGER,
                label = "阅读正文页",
                flipPages = true,
            )
            // 编辑器主链路是「点正文 → 打字」，输入变换、光标绘制、IME 与排版测量都在这条路上。
            // 上面那段点书架进编辑器的链路在无 GPU 模拟器上一直拿不到章节卡片，
            // 所以这里同样用直达：落地后聚焦正文再逐个按键，把输入路径真正走一遍。
            collectDirectEntry(
                device = device,
                route = ROUTE_EDITOR_DEEP,
                anchorTag = EDITOR_BODY,
                label = "编辑器正文",
                typeChars = true,
            )

            // 回到不带 extra 的干净冷启动实例，再继续走「书架 → 作品页 → 编辑器」的点击链路
            runCatching { device.executeShellCommand("am start -n $PACKAGE_NAME/.MainActivity") }
            device.waitForIdle()

            // 书架卡片是后续所有场景的唯一入口。播种没成功时这里会停在空状态页，
            // 拿不到就直接收尾：冷启动本身是最关键的覆盖，不让整轮采集归零。
            val shelfCard = device.wait(Until.findObject(By.res(BOOKSHELF_CARD)), WAIT_MS)
            if (shelfCard == null) {
                println("降级：书架卡片没渲染出来或书架为空，本轮只采集冷启动路径；当前界面：${device.uiTexts()}")
                return@collect
            }

            // 场景2：点进作品页。
            // 必须先点再滚：书架滚过之后卡片可能已经在屏幕外，这时 click 会落到屏外坐标上。
            shelfCard.click()
            device.waitForIdle()

            // 从这一行往下的界面推进全部允许缺失：无 GPU 模拟器上作品页、编辑器经常几十秒都不渲染，
            // 而这些锚点拿不到只说明这一段没走到，不该让整轮采集归零。
            // 先稳拿「冷启动 → 书架 → 作品页」这条一定能走通的路径，再逐级往上加。
            val chapterEntry = device.wait(Until.findObject(By.res(CHAPTER_CARD)), WAIT_MS)
            if (chapterEntry == null) {
                println("降级：作品页没有章节卡片，本轮只采集冷启动与书架路径")
            } else {
                chapterEntry.click()
                device.waitForIdle()

                // 场景3：进编辑器打字
                val body = device.wait(Until.findObject(By.res(EDITOR_BODY)), WAIT_MS)
                if (body == null) {
                    println("降级：编辑器没渲染出来，跳过打字场景")
                    device.pressBack()
                    device.waitForIdle()
                } else {
                    body.click()
                    device.waitForIdle()
                    repeat(TYPED_CHARS) {
                        device.pressKeyCode(KeyEvent.KEYCODE_A)
                    }
                    device.waitForIdle()
                    device.pressBack()
                    device.waitForIdle()
                }

                // 场景4：阅读翻页
                val readingEntry = device.wait(Until.findObject(By.res(CHAPTER_CARD)), WAIT_MS)
                if (readingEntry == null) {
                    println("降级：作品页章节卡片未恢复，跳过阅读翻页场景")
                } else {
                    device.wait(Until.findObject(By.desc(READ_CHAPTER_DESC)), WAIT_MS)?.click()
                    device.waitForIdle()
                    repeat(FLIP_COUNT) {
                        flipPage()
                    }
                    device.waitForIdle()
                }
            }

            // 场景5：书架滚动。放在最后，滚完不再点任何控件，滚出屏幕也不会影响后续步骤。
            // 回退次数按界面状态判断，写死两次可能把应用退到桌面。
            var back = 0
            while (back++ < 4 && !device.hasObject(By.res(BOOKSHELF_CARD))) {
                device.pressBack()
                device.waitForIdle()
            }
            if (device.hasObject(By.res(BOOKSHELF_CARD))) {
                repeat(2) {
                    device.scrollDownOnce()
                }
                device.waitForIdle()
            } else {
                println("降级：回不到书架，跳过滚动场景；当前界面：${device.uiTexts()}")
            }
        }
    }

    /**
     * 用压测包专用 extra 直达一个根路由页面，并让该页面的列表与测量路径跑一遍。
     *
     * 直达拿不到锚点只打印降级，不抛错：这一段缺失不该让冷启动与其它场景的结果一起作废。
     */
    private fun collectDirectEntry(
        device: UiDevice,
        route: String,
        anchorTag: String,
        label: String,
        flipPages: Boolean = false,
        typeChars: Boolean = false,
    ) {
        val started = runCatching {
            device.executeShellCommand(
                "am start -n $PACKAGE_NAME/.MainActivity --es $EXTRA_BENCH_ROUTE $route",
            )
        }
        if (started.isFailure) {
            println("降级：直达$label 启动失败（${started.exceptionOrNull()?.message}），跳过该场景")
            return
        }
        device.waitForIdle()
        if (!device.wait(Until.hasObject(By.res(anchorTag)), DIRECT_ENTRY_WAIT_MS)) {
            println("降级：直达$label 后没等到 $anchorTag，跳过该场景；当前界面：${device.uiTexts()}")
            return
        }
        // 阅读正文页靠横向翻页换内容，翻页才是它的主链路。
        // 这里不能用 flipPage()：那个是 MacrobenchmarkScope 扩展，本函数只拿得到 UiDevice。
        if (flipPages) {
            repeat(FLIP_COUNT) {
                val pager = device.findObject(By.res(READER_PAGER)) ?: return@repeat
                val bounds = pager.visibleBounds
                device.swipe(
                    bounds.right - bounds.width() / 8,
                    bounds.centerY(),
                    bounds.left + bounds.width() / 8,
                    bounds.centerY(),
                    12,
                )
                device.waitForIdle()
            }
        }
        // 编辑器：先点正文让输入框拿到焦点，再逐个按键。
        // 每个按键都会重跑一遍显示变换、光标定位与整篇排版测量，正是要做 AOT 的热点。
        if (typeChars) {
            val body = device.findObject(By.res(anchorTag))
            if (body == null) {
                println("降级：直达$label 后正文输入区已不可见，跳过打字场景")
            } else {
                body.click()
                device.waitForIdle()
                repeat(TYPED_CHARS) {
                    device.pressKeyCode(KeyEvent.KEYCODE_A)
                }
                device.waitForIdle()
            }
        }
        // 上下各滚一遍：列表项、统计卡与顶栏的测量与绘制路径都走一次，别只停首屏
        repeat(2) { device.scrollDownOnce() }
        device.waitForIdle()
        repeat(2) { device.scrollUpOnce() }
        device.waitForIdle()
    }

    private fun MacrobenchmarkScope.awaitTag(tag: String) =
        requireNotNull(device.wait(Until.findObject(By.res(tag)), WAIT_MS)) {
            "生成 profile 时找不到界面锚点 $tag，采集会不完整，直接失败；当前界面文本：${device.uiTexts()}"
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
        // 采集跑在无 GPU 的模拟器上，首次进作品页要读库 + 做首次组合，5s 会误判成锚点缺失
        const val WAIT_MS = 15_000L
        const val TYPED_CHARS = 40
        const val FLIP_COUNT = 3

        const val BOOKSHELF_CARD = "benchmark_bookshelf_card"
        const val CHAPTER_CARD = "benchmark_chapter_card"
        const val EDITOR_BODY = "benchmark_editor_body"
        const val READER_PAGER = "benchmark_reader_pager"
        const val WORKSPACE_HOME = "benchmark_workspace_home"
        const val READER_HOME = "benchmark_reader_home"
        const val READ_CHAPTER_DESC = "阅读本章"

        /** 压测包专用的直达路由 extra，与 MainActivity.EXTRA_BENCH_ROUTE 必须保持一致。 */
        const val EXTRA_BENCH_ROUTE = "bench_route"

        /** 与 Routes.WORKSPACE 一致：写作台是根路由，不需要 novelId。 */
        const val ROUTE_WORKSPACE = "workspace"

        /** 与 Routes.READER 一致：阅读器主页同样是根路由。 */
        const val ROUTE_READER = "reader"

        /**
         * 与 MainActivity.BENCH_ROUTE_READER_DEEP 一致：阅读正文页。
         *
         * 这个值不是最终路由，压测包里会先查库拿作品 ID 与章节 ID，再拼成 reader/{novelId}?chapterId={chapterId}。
         */
        const val ROUTE_READER_DEEP = "reader_deep"

        /**
         * 与 MainActivity.BENCH_ROUTE_EDITOR_DEEP 一致：章节编辑器正文。
         *
         * 同样不是最终路由，压测包里先查库拿作品 ID 与章节 ID，再拼成 editor/{novelId}/{chapterId}。
         */
        const val ROUTE_EDITOR_DEEP = "editor_deep"

        /** 直达后等落点锚点的上限，模拟器慢，给得比普通锚点更宽。 */
        const val DIRECT_ENTRY_WAIT_MS = 20_000L
    }
}

private fun UiDevice.scrollDownOnce() {
    swipe(displayWidth / 2, displayHeight * 3 / 4, displayWidth / 2, displayHeight / 4, 12)
}

private fun UiDevice.scrollUpOnce() {
    swipe(displayWidth / 2, displayHeight / 4, displayWidth / 2, displayHeight * 3 / 4, 12)
}

// ---------------------------------------------------------------------------
// 采集前的数据播种
//
// 与 :benchmark 模块里的 SeedData 是同一套界面流程，但测试模块之间不能互相依赖，
// 只能在各自模块里各留一份。改文案或改创建流程时两边要一起改。
// ---------------------------------------------------------------------------

/** 书架空状态的主按钮。 */
private const val CREATE_NOVEL_TEXT = "新建小说"

/** 书架右下角新建入口的无障碍描述。 */
private const val CREATE_NOVEL_DESC = "新建作品"

/** 作品页顶栏新建章节图标的无障碍描述。 */
private const val NEW_CHAPTER_DESC = "新建章节"

/** 弹窗确认按钮。 */
private const val CONFIRM_TEXT = "确定"

/** 播种用作品名。 */
private const val SEED_NOVEL_TITLE = "压测样本"

/** 被测包名。播种是顶层函数，读不到类里的 companion，这里单独放一份。 */
private const val SEED_PACKAGE = "com.Yunmeng.love"

/** 播种用章节名。 */
private const val SEED_CHAPTER_TITLE = "第一章"

private const val SEED_WAIT_MS = 25_000L

/** 冷启动等首屏的上限，模拟器首帧慢，给足 90 秒。 */
private const val SEED_LAUNCH_MS = 90_000L

/** Compose 的可编辑文本在无障碍树里就是 EditText 类名。 */
private const val EDIT_FIELD_CLASS = "android.widget.EditText"

/**
 * 确保书架里至少有一部作品、作品里至少有一章。
 *
 * 每轮采集都重新跑同一个 instrument，进程内没有可靠的“已播种”记忆，
 * 所以靠界面状态判断：书架已经有卡片就直接返回，播种逻辑天然幂等。
 */
private fun seedLibraryIfNeeded(device: UiDevice) {
    device.launchAndAwaitBookshelf()

    // 已经有作品就不用再播种
    if (device.hasObject(By.res(BOOKSHELF_CARD_TAG))) {
        device.pressHome()
        device.waitForIdle()
        return
    }

    // 1. 书架空状态 → 新建小说。空状态按钮和右下角 FAB 文案不同，两者都认：
    //    首次冷启动在模拟器上可能还停在过渡态，多给一个入口就少一次整轮采集白跑。
    val createEntry = device.wait(Until.findObject(By.text(CREATE_NOVEL_TEXT)), SEED_WAIT_MS)
        ?: device.wait(Until.findObject(By.desc(CREATE_NOVEL_DESC)), SEED_WAIT_MS)
        ?: error("播种时找不到创建入口；当前界面文本：${device.uiTexts()}")
    createEntry.click()
    device.waitForIdle()

    // 2. 弹窗里填作品名
    device.typeIntoFirstField(SEED_NOVEL_TITLE)

    // 3. 确定
    device.clickText(CONFIRM_TEXT)

    // 4. 等作品卡片出现，再点进作品页
    device.find(By.res(BOOKSHELF_CARD_TAG), "书架作品卡片").click()
    device.waitForIdle()

    // 5. 作品页 → 新建章节
    device.find(By.desc(NEW_CHAPTER_DESC), "作品页「$NEW_CHAPTER_DESC」入口").click()
    device.waitForIdle()

    // 6. 填章节名并确定
    device.typeIntoFirstField(SEED_CHAPTER_TITLE)
    device.clickText(CONFIRM_TEXT)

    // 7. 新建章节成功后应用会直接跳进编辑器，因此编辑器正文或章节卡片任一出现即算成功
    device.wait(Until.findObject(By.res(EDITOR_BODY_TAG)), SEED_WAIT_MS)
        ?: device.wait(Until.findObject(By.res(CHAPTER_CARD_TAG)), SEED_WAIT_MS)
        ?: error("新建章节后既没进编辑器也没有章节卡片：创建流程可能变了")

    // 8. 打字场景需要正文里有内容，空章节翻页场景也翻不出第二页，这里先写一段
    device.seedBodyText()

    // 9. 退回书架。按界面状态退、不按固定次数退：编辑器返回可能落到作品页也可能直接回书架，
    //    写死 pressBack 两次，多退那一次就把应用退到桌面，下一轮就找不到任何锚点。
    var guard = 0
    while (guard++ < 4 && !device.hasObject(By.res(BOOKSHELF_CARD_TAG))) {
        device.pressBack()
        device.waitForIdle()
    }
    check(device.hasObject(By.res(BOOKSHELF_CARD_TAG))) {
        "播种后回不到书架；当前界面文本：${device.uiTexts()}"
    }

    // 10. 章节落库自检：模拟器写库偏慢，章节没落盘的话采集阶段会整轮白跑
    if (!device.hasObject(By.res(CHAPTER_CARD_TAG))) {
        device.find(By.res(BOOKSHELF_CARD_TAG), "书架作品卡片").click()
        device.waitForIdle()
        check(device.wait(Until.hasObject(By.res(CHAPTER_CARD_TAG)), SEED_WAIT_MS)) {
            "播种后作品页仍没有章节卡片，章节没有落库；当前界面文本：${device.uiTexts()}"
        }
        device.pressBack()
        device.waitForIdle()
    }

    // 11. 界面留在书架
    device.pressHome()
    device.waitForIdle()
}

/** 在编辑器正文里铺一段足量的文字，让阅读页能翻出多页、排版路径有长度可算。 */
private fun UiDevice.seedBodyText() {
    val body = find(By.res(EDITOR_BODY_TAG), "编辑器正文")
    body.click()
    waitForIdle()
    // 无障碍 setText 是整段替换而不是追加，所以要自己累积，逐次写入越来越长的全文
    val builder = StringBuilder()
    repeat(SEED_PARAGRAPHS) { index ->
        builder.append("第${index + 1}段：这是采集基线画像用的长正文，用来把缩进、换行与样式路径都走一遍。\n")
        body.text = builder.toString()
        waitForIdle()
    }
    waitForIdle()
}

/**
 * 冷启动应用并等书架真正画出来。
 *
 * 无 GPU 的模拟器首帧动辄二三十秒，固定等一个短时窗会把“还没画完”误判成
 * “界面变了”，整轮采集白跑；这里放宽到 90 秒，中途再补一次 am start 拉起。
 */
private fun UiDevice.launchAndAwaitBookshelf() {
    executeShellCommand("am start -W -n $SEED_PACKAGE/.MainActivity")
    waitForIdle()
    var waited = 0L
    while (waited < SEED_LAUNCH_MS) {
        if (hasObject(By.res(BOOKSHELF_CARD_TAG)) || hasObject(By.text(CREATE_NOVEL_TEXT))) return
        if (waited in listOf(30_000L, 60_000L)) {
            executeShellCommand("am start -W -n $SEED_PACKAGE/.MainActivity")
        }
        Thread.sleep(2_000L)
        waited += 2_000L
    }
    error("启动后 ${SEED_LAUNCH_MS / 1000} 秒内书架既没有作品卡片也没有创建入口；当前界面文本：${uiTexts()}")
}

private fun UiDevice.find(selector: BySelector, what: String): UiObject2 {
    return requireNotNull(wait(Until.findObject(selector), SEED_WAIT_MS)) {
        "播种时找不到$what；当前界面文本：${uiTexts()}"
    }
}

/**
 * 把当前窗口的文本与无障碍描述抓成一行。
 *
 * 采集跑在一次性模拟器里，失败后没法再回看现场；把界面现状塞进断言信息，
 * 失败日志里就能直接看到卡在哪一屏，省掉一整轮重跑。
 */
private fun UiDevice.uiTexts(): String {
    // executeShellCommand 不经过 shell 解析，写 >/dev/null 或管道会被当成 uiautomator 的参数，
    // dump 直接失败、读到的永远是空，失败现场也就查不出来。这里只用不带重定向的命令。
    val dump = runCatching {
        executeShellCommand("uiautomator dump /sdcard/ui_dump.xml")
        executeShellCommand("cat /sdcard/ui_dump.xml")
    }.getOrDefault("")
    // 进程为空说明应用已经崩了，不是界面慢
    val pid = runCatching { executeShellCommand("pidof $SEED_PACKAGE").trim() }.getOrDefault("")
    fun grab(attr: String) =
        Regex("$attr=\"([^\"]+)\"").findAll(dump).map { it.groupValues[1] }.distinct().take(30).toList()
    val texts = runCatching { "text=${grab("text")} desc=${grab("content-desc")}" }.getOrDefault(dump.take(2_000))
    return "$texts appPid=[$pid]"
}

private fun UiDevice.clickText(text: String) {
    val node = requireNotNull(wait(Until.findObject(By.text(text)), SEED_WAIT_MS)) {
        "播种时找不到文案为「$text」的按钮；当前界面文本：${uiTexts()}"
    }
    node.click()
    waitForIdle()
    // 弹窗入场动画走完再继续，否则下一句会点到还没落位的控件上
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

private const val BOOKSHELF_CARD_TAG = "benchmark_bookshelf_card"
private const val CHAPTER_CARD_TAG = "benchmark_chapter_card"
private const val EDITOR_BODY_TAG = "benchmark_editor_body"
private const val SEED_PARAGRAPHS = 12