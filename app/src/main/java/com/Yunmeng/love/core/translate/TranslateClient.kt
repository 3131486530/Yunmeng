package com.Yunmeng.love.core.translate

import android.os.SystemClock
import com.Yunmeng.love.core.net.YunmengHttp
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 没拿到用户配置时的兜底输出上限。
 *
 * 5.13.83 实机日志给出的服务端默认值是「完成原因=length 输出=4096token」，
 * 13,818 字的整屏一刀正好在 4,096 处断掉；按那份量纲（48 段约 11,242 字用掉 4,096
 * token，约 2.7 字一个 token），一万三千字约需 5,100 token，8,192 装得下还留余量。
 * 5.13.99 起正常路径由用户在设置页配「最大输出」（默认 65,536），
 * 这个常量只在配置为空时兜底；服务端不认 max_tokens 时，[maxTokensRejected]
 * 会把整个参数撤掉，不会让翻译直接失败。
 */
private const val FALLBACK_MAX_OUTPUT_TOKENS = 8_192

/**
 * 走大模型接口的翻译客户端，只认 OpenAI 兼容的 /chat/completions。
 *
 * 不内置任何 Key，全部由用户在设置里填；不联网就无法翻译，符合「不做离线翻译」的取舍。
 */
class TranslateClient(
    private val client: OkHttpClient = defaultClient(),
) {

    /** 限流闸门：所有翻译请求共用一份计数，保证跨页面也守住每分钟上限。 */
    private val gate = Mutex()

    /**
     * 限流按「固定窗口 + 整窗突发」做，替代上一版「按额度匀开、每 6.7 秒一次」的做法。
     *
     * 额度本身就是每分钟 N 次：从本轮第一个请求发出的那一刻起算，满 [WINDOW_MILLIS] 后整窗恢复满额，
     * 中间不会按秒一个个补。所以窗口里只要还有名额就立刻连发——首屏要发几批就几批发出去，
     * 一个请求都不用先等 6 秒多；用完才挂起等这一窗结束，醒来再继续连发。
     * 名额花在哪儿由优先级决定：首屏（顶栏标题、当前一屏正文）先拿，低优先级看到有人在等首屏就让一拍，
     * 省得队尾预取把额度吃干净、用户正看的那段反而得等一整个窗口。
     *
     * [windowStartMillis] 是本轮窗口的起点：第一个请求发出的时刻，之后每满一个窗口整体重置；
     * [windowCount] 是本窗口内已经放行的请求数，到每分钟额度就停，等下一窗。
     */
    private var windowStartMillis = 0L

    /**
     * 本轮窗口起点的墙钟时刻：窗口建立（或退窗重建）时固化一次。
     *
     * 以前是每次过闸门现算「当前墙钟 − 已过毫秒」，同一窗里两条请求隔几十毫秒过闸门，
     * 现算出来的起点就会差一两毫秒：5.13.88 实机日志 #2~#6 记 18:07:53.099、#7/#8 记 18:07:53.100。
     * 起点本该是同一个时刻，抖出来的一毫秒只会让人怀疑窗口号记错了。
     */
    private var windowStartWallMillis = 0L

    private var windowCount = 0

    /**
     * 第几个额度窗口，从 1 起：整窗恢复、被服务端限流退窗都算新的一窗。
     *
     * 日志只写「已用 N/9」时，两个窗口的记录混在一起，核对哪几条属于哪一窗只能拿完成时刻减耗时
     * 再按 61 秒切段回推。窗口号跟着每条请求一起落账，归窗这件事就不用再推。
     */
    private var windowSerial = 0

    /** 服务端明确说过「太频繁」时的惩罚时刻：这之前不发新请求，免得越撞越久。 */
    private var penaltyUntilMillis = 0L

    /** 正在等名额的高优先级请求数：低优先级看到它就让出这一拍，把名额留给首屏。 */
    private val waitingHigh = AtomicInteger(0)

    /**
     * 服务端明确拒绝过 max_tokens 参数：本进程内不再带这个字段。
     *
     * 只有报文点名该参数时才置位，别的 400（模型名、地址写错）不会被误判成参数问题。
     */
    @Volatile
    private var maxTokensRejected = false

    /**
     * 翻译一段文字。
     *
     * 超过每分钟上限时不报错，先排队等窗口重置，再用 [onQueued] 告知还要等多少毫秒。
     */
    suspend fun translate(
        settings: TranslateSettings,
        text: String,
        onQueued: (suspend (waitMillis: Long) -> Unit)? = null,
        /** 成功时把服务端给的完成原因与输出 token 数交回调用方：length 就是输出被上限截断，缺的必然在尾部。 */
        onReply: ((finishReason: String, outTokens: Int) -> Unit)? = null,
        /** 附加在系统提示词后面的本次请求专用格式要求，例如标题与正文的分行口径。 */
        instruction: String? = null,
        /** 首屏内容（顶部标题、用户正盯着的正文）标记成高优先级，可以插队抢名额。 */
        priority: Boolean = false,
        /** 这次请求是谁发起的：写进额度日志，长按顶栏额度牌复制出来就能看清前因后果。 */
        label: String = "",
        /** 这次请求装了几段内容。 */
        sections: Int = 1,
        /**
         * 这批内容的原文净字数：合批时会加编号行与分隔行，[text] 的长度比真正的内容长。
         *
         * 日志里的「字」一律按这个数写，和标签上的字数同一个口径；不传就退回 [text] 的长度。
         */
        sourceChars: Int = -1,
    ): Result<String> {
        val source = text.trim()
        // 日志里的「字」按原文净字数记：以前记的是合并串长度，含编号与分隔行，
        // 同一块在标签上一个数、在行内另一个数，对不上账
        val charsForLog = if (sourceChars > 0) sourceChars else source.length
        if (source.isEmpty()) return Result.failure(TranslateException("没有可翻译的内容"))
        if (!settings.configured) {
            return Result.failure(
                TranslateException("翻译未配置：请先在设置里填接口地址、模型名与 API Key"),
            )
        }
        val tag = label.trim().ifEmpty { "未标注" }
        // 页面名在进函数这一刻取：请求发出后用户可能已经划走，事后读会把账记到下一页头上
        val pageTag = TranslatePageTag.current
        var attempt = 0
        while (true) {
            // 等名额与发请求分开计时：日志里要能分辨这一屏是「排队等额度」还是「模型生成慢」
            val requestedAt = SystemClock.elapsedRealtime()
            val requestedAtWall = System.currentTimeMillis()
            val slot = awaitSlot(settings, priority, onQueued)
            val gateError = slot.error
            if (gateError != null) {
                logUsage(
                    tag,
                    pageTag,
                    sections,
                    charsForLog,
                    priority,
                    0L,
                    0L,
                    attempt + 1,
                    false,
                    gateError.message,
                    settings,
                    requestedAtWallMillis = requestedAtWall,
                )
                return Result.failure(gateError)
            }
            val slotAt = SystemClock.elapsedRealtime()
            // 名额序号由闸门当场带回来：两条并发请求的完成时刻可能相差好几秒，
            // 事后读快照会把它们记成同一个已用数，日志里就核对不出一屏到底花了几次
            val usedAtSlot = slot.used
            // 名额一过闸门就已经花掉了：用户这时划走页面会取消整个协程，请求半路被掐断，
            // 名额白花、日志还缺一行（5.13.75 日志里两窗各缺一个号的来历）。
            // 这里让请求跑完并照常记账，最坏只是白算一次，不会白花一个名额也查不出花在哪。
            // 在飞明细要能指认：标签、页面、段数、字数、窗口与额度序号在过闸门这一刻就记下，
            // 请求还没回来时日志就能说出是谁在飞、飞了多久。
            val flightId = TranslateUsageLog.beginInflight(
                label = tag,
                page = pageTag,
                sections = sections,
                chars = charsForLog,
                priority = priority,
                windowSerial = slot.windowSerial,
                requestedAtMillis = requestedAtWall,
                used = usedAtSlot,
                limit = slot.limit,
            )
            // 落账就放在这段不可取消的区间里，成败两条路都先记账再往下走。
            // 以前是「先取结果、出了这段区间再补日志」：只要中途有任何一次提前返回或异常往外抛，
            // 那个已经花掉的名额就一行记录都没有——顶栏「已用=6」而日志只有 5 条，缺口就是这么来的。
            // 现在改成失败与取消两条路都在同一处落账，凡是花掉的名额一定留痕。
            val outcome = withContext(Dispatchers.IO + NonCancellable) {
                // 每条真正发出去的请求都留一行：一屏花了几次、每次是谁花的，长按顶栏额度牌就能整份复制。
                // 成功这一行还要带上完成原因：finish_reason=length 就是输出被服务端的长度上限截断，
                // 只有它能把「模型自己跳号漏段」和「模型写到一半被截」分开；没有这个字段，
                // 日志里只会剩一句「译文未生效 10/59」，看的人只能猜。
                fun record(result: Result<Reply>, cancelled: Boolean) {
                    logUsage(
                        label = tag,
                        page = pageTag,
                        sections = sections,
                        chars = charsForLog,
                        priority = priority,
                        waitMillis = slotAt - requestedAt,
                        costMillis = SystemClock.elapsedRealtime() - slotAt,
                        attempt = attempt + 1,
                        ok = result.getOrNull() != null,
                        detail = result.getOrNull()?.summary()
                            ?: describeFailure(result.exceptionOrNull(), cancelled),
                        settings = settings,
                        usedOverride = usedAtSlot,
                        windowSerial = slot.windowSerial,
                        windowStartWallMillis = slot.windowStartWallMillis,
                        requestedAtWallMillis = requestedAtWall,
                        cancelled = cancelled,
                    )
                }
                val result = try {
                    executeOnce(settings, source, instruction)
                } catch (cancel: CancellationException) {
                    // 页面被划走：名额已经花了，先记一行再照旧把取消抛回去，不留无名账
                    TranslateUsageLog.endInflight(flightId)
                    record(Result.failure(cancel), true)
                    throw cancel
                }
                TranslateUsageLog.endInflight(flightId)
                record(result, result.exceptionOrNull() is CancellationException)
                result
            }
            val reply = outcome.getOrNull()
            if (reply != null) {
                onReply?.invoke(reply.finishReason, reply.outTokens)
                return Result.success(reply.content)
            }
            val error = outcome.exceptionOrNull()
            if (attempt >= MAX_ATTEMPTS - 1 || !shouldRetry(error)) {
                // 失败分支只能交回失败：成功早就在上面按 Reply.content 返回了
                return Result.failure(error ?: TranslateException("翻译失败"))
            }
            attempt++
            // 以前重试是不经闸门直接再发一次：限额 9 次/分的时候，一次重试就把这分钟打穿，
            // 接着 429、接着整批失败回原文。现在重试也要重新抢名额，和正常请求一样排队。
            if (isRateLimitError(error)) penalize(settings)
        }
    }

    /** 记一条额度日志：每条真实发出的请求都留一行，长按顶栏额度牌能整份复制出来。 */
    private fun logUsage(
        label: String,
        page: String,
        sections: Int,
        chars: Int,
        priority: Boolean,
        waitMillis: Long,
        costMillis: Long,
        attempt: Int,
        ok: Boolean,
        detail: String?,
        settings: TranslateSettings,
        /** 过闸门那一刻占到的名额序号：并发时以它为准，取不到才退回当前快照。 */
        usedOverride: Int? = null,
        /** 这个名额落在第几个窗口：-1 表示没过成闸门。 */
        windowSerial: Int = -1,
        /** 窗口起点的墙钟时刻，0 表示窗口还没开。 */
        windowStartWallMillis: Long = 0L,
        /** 这条请求发起的墙钟时刻：日志里直接写出来，不用再按「完成−耗时」回推。 */
        requestedAtWallMillis: Long = 0L,
        /** 是不是页面被划走、协程被取消。 */
        cancelled: Boolean = false,
    ) {
        if (!settings.rateLimited) return
        // 用顶栏那份已发布的快照取「已用/上限」：它就在这次过闸门时更新过，和用户看到的一致
        val quota = TranslateQuotaMonitor.state.value
        TranslateUsageLog.record(
            label = label,
            page = page,
            sections = sections,
            chars = chars,
            priority = priority,
            waitMillis = waitMillis,
            costMillis = costMillis,
            attempt = attempt,
            ok = ok,
            // 以前截到 80 字：完成原因加上缺号列表一超就被腰斩，用户看到的日志自然「信息不全」。
            // 放到 240 字，够放完成原因、缺号、原文性质与两条样本，长按复制出来仍然是一行一条。
            detail = detail.orEmpty().replace('\n', ' ').take(240),
            used = usedOverride ?: quota.used,
            limit = quota.limit,
            requestedAtMillis = if (requestedAtWallMillis > 0L) requestedAtWallMillis else System.currentTimeMillis(),
            windowSerial = windowSerial,
            windowStartAtMillis = windowStartWallMillis,
            cancelled = cancelled,
        )
    }

    /**
     * 一次失败到底是怎么失败的：日志里只剩一句「失败」是最难查的。
     *
     * 以前失败原因直接取异常 message，读到的是 null 或一句空话；取消（页面被划走）和超时、
     * 断网、网关错误长得很像，看不出名额是被掐掉还是真失败了。这里把类型名和原因都写进去。
     */
    private fun describeFailure(error: Throwable?, cancelled: Boolean): String {
        if (cancelled) return "已过闸门后被取消（页面划走），名额未退回"
        if (error == null) return "失败：没有异常也没有译文"
        val name = error::class.java.simpleName.ifBlank { "异常" }
        val reason = error.message.orEmpty().replace('\n', ' ').trim()
        return if (reason.isBlank()) name else name + "：" + reason
    }

    /**
     * 一次请求拿回来的东西：译文，加服务端给的两个关键信号。
     *
     * [finishReason] 是 stop 还是 length，直接决定「少了几段」该怪模型跳号还是怪输出被截；
     * [outTokens] 是服务端自己报的输出 token 数，和段数一对照就能看出模型是不是写到一半停了。
     * 这两个字段以前没读，日志里只有段数字数，等于让用户对着「10/59」自己猜原因。
     */
    private class Reply(
        val content: String,
        val finishReason: String,
        val outTokens: Int,
        /** 这次请求实际要的输出上限：0 表示服务端不认这个参数、已经撤掉。 */
        val maxTokens: Int,
    ) {
        /** 写进额度日志的一句话：完成原因与输出规模。 */
        fun summary(): String = buildString {
            append("完成原因=").append(finishReason.ifEmpty { "未提供" })
            if (outTokens > 0) append(" 输出=").append(outTokens).append("token")
            append(" 上限=").append(if (maxTokens > 0) maxTokens.toString() else "未设")
        }
    }

    /** 发出一次翻译请求，不重试；结果交给 translate 决定是否再来一次。 */
    private fun executeOnce(
        settings: TranslateSettings,
        source: String,
        instruction: String?,
    ): Result<Reply> = runCatching {
        sendOnce(settings, source, instruction, withMaxTokens = !maxTokensRejected)
    }.recoverCatching { error ->
        // 有的兼容网关不认 max_tokens：带上就 400，整版翻译会一起挂掉。
        // 报文明确点了这个参数名时，本进程内撤掉它，并在这一次立刻重发——
        // 最多多花一次请求，好过让所有内容都翻不出来。
        if (maxTokensRejected || !mentionsMaxTokensParam(error)) throw error
        maxTokensRejected = true
        sendOnce(settings, source, instruction, withMaxTokens = false)
    }

    private fun mentionsMaxTokensParam(error: Throwable?): Boolean {
        val message = error?.message.orEmpty()
        return message.contains("max_tokens") || message.contains("max_output_tokens")
    }

    private fun sendOnce(
        settings: TranslateSettings,
        source: String,
        instruction: String?,
        withMaxTokens: Boolean,
    ): Reply {
        val request = Request.Builder()
            .url(chatCompletionsUrl(settings.endpoint))
            .header("Authorization", "Bearer ${settings.apiKey.trim()}")
            .header("Content-Type", "application/json")
            .post(payload(settings, source, instruction, withMaxTokens).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) {
                throw TranslateException(describe(response.code, body))
            }
            return parseReply(
                body = body,
                maxTokens = if (withMaxTokens) settings.maxOutputTokens.coerceAtLeast(1) else 0,
            )
        }
    }

    /** 只有临时性错误才值得再试：配置错、内容太长、认证失败重试多少次都一样。 */
    private fun shouldRetry(error: Throwable?): Boolean {
        if (error == null) return false
        if (error !is TranslateException) return true
        val message = error.message.orEmpty()
        return message.contains("服务端异常") || message.contains("请求过于频繁")
    }

    /**
     * 过闸门的结果：要么没抢到名额（[error] 非空），要么带着当场占到的名额序号 [used]。
     *
     * 序号必须跟着闸门一起返回。事后再读一次发布快照看着一样，但并发时另一条请求
     * 可能已经过闸门并把快照改掉，日志里就出现两条请求记同一个已用数、序号还会倒序。
     */
    private class SlotOutcome(
        val error: TranslateException?,
        val used: Int,
        val limit: Int,
        /** 这个名额落在第几个窗口。 */
        val windowSerial: Int = 0,
        /** 窗口起点的墙钟时刻：日志按它归窗，不用再拿完成时刻减耗时回推。0 表示窗口还没开。 */
        val windowStartWallMillis: Long = 0L,
    )

    /**
     * 抢一个请求名额。
     *
     * 名额够用时立刻返回 null，连续几次调用就连续放行（整窗突发）；名额用完则挂起，
     * 等当前窗口满 [WINDOW_MILLIS] 整窗恢复后再放行。计时起点是本轮第一次请求发出的时刻。
     */
    private suspend fun awaitSlot(
        settings: TranslateSettings,
        priority: Boolean,
        onQueued: (suspend (waitMillis: Long) -> Unit)?,
    ): SlotOutcome {
        if (!settings.rateLimited) {
            TranslateQuotaMonitor.publish(TranslateQuota(enabled = false))
            return SlotOutcome(null, 0, 0)
        }
        val limit = settings.requestsPerMinute
        if (priority) waitingHigh.incrementAndGet()
        var notified = false
        try {
            while (true) {
                var usedAtSlot = 0
                var slotWindow = 0
                var slotWindowStartWall = 0L
                val waitMillis = gate.withLock {
                    val now = SystemClock.elapsedRealtime()
                    // 固定窗口：起点是本轮第一个请求，满一个窗口整窗重置；惩罚期内不动窗口
                    if (now >= penaltyUntilMillis &&
                        (windowStartMillis == 0L || now - windowStartMillis >= WINDOW_MILLIS)
                    ) {
                        windowStartMillis = now
                        windowStartWallMillis = System.currentTimeMillis()
                        windowCount = 0
                        windowSerial += 1
                    }
                    val wait = when {
                        now < penaltyUntilMillis -> penaltyUntilMillis - now
                        windowCount >= limit ->
                            (windowStartMillis + WINDOW_MILLIS - now).coerceAtLeast(MIN_WAIT_MILLIS)
                        // 还有名额，但有人在等首屏：这一圈让给他，马上再来
                        !priority && waitingHigh.get() > 0 -> HIGH_YIELD_MILLIS
                        else -> {
                            windowCount += 1
                            0L
                        }
                    }
                    // 名额序号在锁内当场取：两条并发请求几乎同时过闸门，事后再读快照
                    // 会把它们记成同一个已用数（实机日志里 #2 与 #3 都记成 2/9）
                    usedAtSlot = windowCount
                    slotWindow = windowSerial
                    // 窗口起点用窗口建立时固化的那一刻：日志里能直接对照用户说的时刻，
                    // 同一窗里所有请求也拿到同一个起点，不再跟着过闸门的先后抖一毫秒
                    slotWindowStartWall = windowStartWallMillis
                    // 顶栏要显示「还剩几次、还要等多久」，每次过闸门就把最新状态发出去
                    TranslateQuotaMonitor.publish(snapshotOf(limit))
                    wait
                }
                if (waitMillis <= 0L) {
                    return SlotOutcome(null, usedAtSlot, limit, slotWindow, slotWindowStartWall)
                }
                if (!notified) {
                    notified = true
                    onQueued?.invoke(waitMillis)
                }
                // 高优先级压着窗口边界立刻发；低优先级多等一丁点，免得一窗刚重置就被预取挤满
                delay(waitMillis.coerceAtMost(WINDOW_MILLIS) + if (priority) 0L else SLOT_JITTER_MILLIS)
            }
        } finally {
            if (priority) waitingHigh.decrementAndGet()
        }
    }

    /** 服务端说太频繁时直接退掉整个当前窗口：惩罚期内不发，惩罚结束整窗满额，不拿仅剩的额度继续撞。 */
    private suspend fun penalize(settings: TranslateSettings) {
        gate.withLock {
            val now = SystemClock.elapsedRealtime()
            val until = now + WINDOW_MILLIS
            penaltyUntilMillis = maxOf(penaltyUntilMillis, until)
            windowStartMillis = until
            windowStartWallMillis = System.currentTimeMillis() + WINDOW_MILLIS
            windowCount = 0
            windowSerial += 1
            if (settings.rateLimited) {
                TranslateQuotaMonitor.publish(snapshotOf(settings.requestsPerMinute))
            }
        }
    }

    /** 当前窗口的额度快照，供顶栏显示剩余次数与恢复倒计时。 */
    private fun snapshotOf(limit: Int): TranslateQuota = TranslateQuota(
        enabled = true,
        limit = limit,
        used = windowCount,
        windowStartMillis = windowStartMillis,
        penaltyUntilMillis = penaltyUntilMillis,
        windowSerial = windowSerial,
    )

    /** 错误里能看出是频率/额度问题吗。 */
    private fun isRateLimitError(error: Throwable?): Boolean {
        val message = error?.message.orEmpty()
        return message.contains("429") ||
            message.contains("请求过于频繁") ||
            message.contains("请求太频繁") ||
            message.contains("rate_limit") ||
            message.contains("额度不足")
    }



    private fun payload(
        settings: TranslateSettings,
        source: String,
        instruction: String? = null,
        withMaxTokens: Boolean = true,
    ): String {
        val systemPrompt = buildString {
            append("你是专业文学翻译，把用户给出的小说正文翻译成")
            append(settings.targetLanguage.ifBlank { TranslateSettings.DEFAULT_TARGET_LANGUAGE })
            append("。\n")
            // 结构约束写死在客户端：分行、段数、只输出译文，用户改不到，批量翻译的解析口径不会被改坏
            append(STRUCTURE_INSTRUCTION)
            // 风格要求可由用户在设置页编辑，留空就用内置默认
            append('\n')
            append(settings.stylePrompt.trim().ifBlank { TranslateSettings.DEFAULT_STYLE_PROMPT })
            if (!instruction.isNullOrBlank()) {
                append('\n')
                append(instruction.trim())
            }
        }
        return buildJsonObject {
            put("model", normalizeModel(settings.model))
            put("temperature", 0)
            // 以前完全没要过输出上限，服务端就按自己的默认值 4,096 截：5.13.83 日志里
            // 整屏一刀 59 段 13,818 字，回来的是「完成原因=length 输出=4096token」，
            // 后十段连着一整截没有译文——不是模型跳号，是写到一半被截掉。
            // 输出上限由用户在设置页可视化配置（默认 65,536），这里只负责发出去；
            // 万一传进来是空值，退回历史上验证过的 8,192
            if (withMaxTokens) {
                put(
                    "max_tokens",
                    settings.maxOutputTokens.takeIf { it > 0 } ?: FALLBACK_MAX_OUTPUT_TOKENS,
                )
            }
            put(
                "messages",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", "system")
                            put("content", systemPrompt)
                        },
                    )
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("content", source)
                        },
                    )
                },
            )
        }.toString()
    }

    /**
     * 解析一次响应：译文，加 finish_reason 与输出 token 数。
     *
     * 服务端不保证给这两个字段，缺了就记「未提供」并在日志里如实写出来，
     * 不能拿段数反推成「一定是截断」——上一轮就是这么把没验证的猜测说成了结论。
     */
    private fun parseReply(body: String, maxTokens: Int): Reply {
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
        val choice = runCatching {
            root?.get("choices")?.jsonArray?.firstOrNull()?.jsonObject
        }.getOrNull()
        val content = runCatching {
            choice?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content
        }.getOrNull()
        if (content.isNullOrBlank()) {
            throw TranslateException("接口返回不是 OpenAI 兼容结构（缺少 choices[0].message.content）")
        }
        val finish = runCatching {
            choice?.get("finish_reason")?.jsonPrimitive?.content
        }.getOrNull().orEmpty()
        val outTokens = runCatching {
            root?.get("usage")?.jsonObject?.get("completion_tokens")?.jsonPrimitive?.content
                ?.toIntOrNull()
        }.getOrNull() ?: 0
        return Reply(
            content = content.trim(),
            finishReason = finish,
            outTokens = outTokens,
            maxTokens = maxTokens,
        )
    }

    private fun describe(code: Int, body: String): String {
        val detail = body.trim().take(180)
        // 服务端已给出结构化 error 时以它为准，避免把模型问题误报成地址问题。
        val serverError = parseServerError(body)
        if (serverError != null) return serverError
        val reason = when (code) {
            400 -> "请求被拒绝：模型 ID 或参数不正确，核对文档里的模型名"
            401, 403 -> "认证失败：API Key 无效、过期，或没有该模型的权限"
            404 -> "接口地址不存在：确认填的是 chat/completions 这一层的地址"
            413 -> "内容太长：这一页文字超出接口的输入上限"
            429 -> "请求过于频繁或额度不足：稍后再试，或检查账户余额"
            in 500..599 -> "接口服务端异常，稍后重试"
            else -> "接口返回异常：HTTP $code"
        }
        return if (detail.isEmpty()) reason else "$reason（$detail）"
    }

    /** 解析服务端 { error: { code, message } }，转换成可读原因；不是该结构时返回 null。 */
    private fun parseServerError(body: String): String? {
        val error = runCatching {
            Json.parseToJsonElement(body).jsonObject["error"]?.jsonObject
        }.getOrNull() ?: return null
        val errorCode = runCatching { error["code"]?.jsonPrimitive?.content }.getOrNull()?.trim().orEmpty()
        val message = runCatching { error["message"]?.jsonPrimitive?.content }.getOrNull()?.trim().orEmpty()
        if (errorCode.isEmpty() && message.isEmpty()) return null
        val hint = when (errorCode) {
            "model_not_found" -> "模型不可用：当前 API Key 或账户分组不支持这个模型，请填文档里的模型 ID"
            "invalid_api_key", "unauthorized", "invalid_authentication" -> "认证失败：API Key 无效或已过期"
            "insufficient_quota", "quota_exceeded" -> "额度不足：检查账户余额与套餐"
            "rate_limit_exceeded" -> "请求过于频繁：稍后再试"
            else -> null
        }
        return when {
            hint != null && message.isNotEmpty() -> "$hint（服务端：$message）"
            hint != null -> hint
            message.isNotEmpty() -> "接口返回错误：$message"
            else -> "接口返回错误：$errorCode"
        }
    }

    /** 模型 ID 里不能带空格；Agnes 系文档给的是全小写连字符形式，用户容易填成显示名。 */
    private fun normalizeModel(model: String): String {
        val trimmed = model.trim()
        if (!trimmed.lowercase().startsWith("agnes")) return trimmed
        return trimmed.lowercase()
            .replace(" ", "-")
            .replace("_", "-")
            .replace(Regex("-{2,}"), "-")
    }

    /** 用户可能只填了 base url，这里补成 chat/completions。 */
    private fun chatCompletionsUrl(endpoint: String): String {
        val trimmed = endpoint.trim()
        if (trimmed.endsWith("/chat/completions")) return trimmed
        return trimmed.trimEnd('/') + "/chat/completions"
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /** 每分钟窗口按 61 秒算，比整分多 1 秒，避免与服务端的整分窗口错位。 */
        const val WINDOW_MILLIS = TRANSLATE_WINDOW_MILLIS

        /** 等名额的最小轮询间隔。 */
        private const val MIN_WAIT_MILLIS = 50L

        /** 让位一次的长度：低优先级把这一拍让给等首屏的高优先级请求。 */
        private const val HIGH_YIELD_MILLIS = 120L

        /** 低优先级在窗口重置后再多等一丁点，避免预取和首屏一起挤满新窗口。 */
        private const val SLOT_JITTER_MILLIS = 20L

        /** 一次翻译最多发几次请求（含首次）：临时故障救一次就够，再多就是白烧额度。 */
        private const val MAX_ATTEMPTS = 2

        /**
         * 结构约束：批量翻译靠分隔行切段，这段必须固定不可改，否则用户改提示词会把解析搞坏。
         *
         * 只输出译文、保留分隔行两条是硬要求，风格要求另由 [TranslateSettings.stylePrompt] 提供。
         */
        const val STRUCTURE_INSTRUCTION =
            "只输出译文正文，不要解释、不要加注、不要重复原文；" +
                "如果输入里出现单独一行的 <<<>>> 分隔行，必须原样单独成行保留，不要合并、拆分或改写。"

        fun defaultClient(): OkHttpClient = YunmengHttp.clientBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
