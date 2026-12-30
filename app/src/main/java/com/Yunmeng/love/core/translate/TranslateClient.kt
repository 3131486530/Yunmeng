package com.Yunmeng.love.core.translate

import android.os.SystemClock
import com.Yunmeng.love.core.net.YunmengHttp
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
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
     * 限流改成「令牌桶 + 最近一分钟滚动计数」，取代以前「整窗 61 秒一次性恢复」的做法。
     *
     * 以前 9 次/分是这样跑的：一上来把 9 次全放完，之后所有请求一起挂到第 61 秒才动，
     * 这期间新滚到的一屏内容也只能干等——用户看到的就是「翻两屏突然卡一分钟，然后一下全出来」。
     * 现在按 60 秒除以额度匀开发牌（9 次/分就是每 6.7 秒一次），总量不变，
     * 但等待粒度从「最多一分钟」变成「最多一拍」，翻页、进详情都是几秒内就上桌。
     * 桶里只留 [BURST_TOKENS] 个令牌：首屏要连发标题、短文本、正文几批时不用一个个等，
     * 又不至于把一分钟的额度一次性打光。滚动计数兜底，任何时候都不会超过每分钟上限。
     */
    private var tokens = BURST_TOKENS.toDouble()

    private var refillAtMillis = 0L

    /** 最近一分钟内每次请求的时刻，超出额度就先不发。 */
    private val slotStamps = ArrayDeque<Long>()

    /** 服务端明确说过「太频繁」时的惩罚时刻：这之前不发新请求，免得越撞越久。 */
    private var penaltyUntilMillis = 0L

    /** 正在等名额的高优先级请求数：低优先级看到它就让出这一拍，把名额留给首屏。 */
    private val waitingHigh = AtomicInteger(0)

    /**
     * 翻译一段文字。
     *
     * 超过每分钟上限时不报错，先排队等窗口重置，再用 [onQueued] 告知还要等多少毫秒。
     */
    suspend fun translate(
        settings: TranslateSettings,
        text: String,
        onQueued: (suspend (waitMillis: Long) -> Unit)? = null,
        /** 附加在系统提示词后面的本次请求专用格式要求，例如标题与正文的分行口径。 */
        instruction: String? = null,
        /** 首屏内容（顶部标题、用户正盯着的正文）标记成高优先级，可以插队抢名额。 */
        priority: Boolean = false,
    ): Result<String> {
        val source = text.trim()
        if (source.isEmpty()) return Result.failure(TranslateException("没有可翻译的内容"))
        if (!settings.configured) {
            return Result.failure(
                TranslateException("翻译未配置：请先在设置里填接口地址、模型名与 API Key"),
            )
        }
        var attempt = 0
        while (true) {
            val gateError = awaitSlot(settings, priority, onQueued)
            if (gateError != null) return Result.failure(gateError)
            val outcome = withContext(Dispatchers.IO) { executeOnce(settings, source, instruction) }
            if (outcome.isSuccess) return outcome
            val error = outcome.exceptionOrNull()
            if (attempt >= MAX_ATTEMPTS - 1 || !shouldRetry(error)) return outcome
            attempt++
            // 以前重试是不经闸门直接再发一次：限额 9 次/分的时候，一次重试就把这分钟打穿，
            // 接着 429、接着整批失败回原文。现在重试也要重新抢名额，按节拍来。
            if (isRateLimitError(error)) penalize(settings)
        }
    }

    /** 发出一次翻译请求，不重试；结果交给 translate 决定是否再来一次。 */
    private fun executeOnce(
        settings: TranslateSettings,
        source: String,
        instruction: String?,
    ): Result<String> = runCatching {
        val request = Request.Builder()
            .url(chatCompletionsUrl(settings.endpoint))
            .header("Authorization", "Bearer ${settings.apiKey.trim()}")
            .header("Content-Type", "application/json")
            .post(payload(settings, source, instruction).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) {
                throw TranslateException(describe(response.code, body))
            }
            extractContent(body)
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
     * 抢一个请求名额。
     *
     * 名额够用时立刻返回 null；名额用完则挂起，等当前窗口满 61 秒后再放行。
     * 计时起点是本轮第一次请求发出的时刻，因此不会出现「越排队越慢」的漂移。
     */
    private suspend fun awaitSlot(
        settings: TranslateSettings,
        priority: Boolean,
        onQueued: (suspend (waitMillis: Long) -> Unit)?,
    ): TranslateException? {
        if (!settings.rateLimited) return null
        val limit = settings.requestsPerMinute
        val interval = intervalMillis(settings)
        if (priority) waitingHigh.incrementAndGet()
        var notified = false
        try {
            while (true) {
                val waitMillis = gate.withLock {
                    val now = SystemClock.elapsedRealtime()
                    // 滚动窗口：一分钟前的请求不再占额度
                    while (slotStamps.isNotEmpty() && now - slotStamps.first() >= WINDOW_MILLIS) {
                        slotStamps.removeFirst()
                    }
                    // 按流逝时间补令牌，余数留在 refillAt 里，不因为一次空闲就把令牌攒满
                    var elapsed = now - refillAtMillis
                    if (refillAtMillis == 0L || elapsed < 0L) {
                        refillAtMillis = now
                        elapsed = 0L
                    } else if (elapsed >= interval) {
                        val gained = (elapsed / interval).toInt()
                        tokens = (tokens + gained).coerceAtMost(BURST_TOKENS.toDouble())
                        refillAtMillis = now - (elapsed - gained.toLong() * interval)
                    }
                    when {
                        now < penaltyUntilMillis -> penaltyUntilMillis - now
                        tokens < 1.0 -> (refillAtMillis + interval - now).coerceAtLeast(MIN_WAIT_MILLIS)
                        slotStamps.size >= limit ->
                            (slotStamps.first() + WINDOW_MILLIS - now).coerceAtLeast(MIN_WAIT_MILLIS)
                        // 有人在等首屏的名额：这一拍让给他，下一拍再来
                        !priority && waitingHigh.get() > 0 -> HIGH_YIELD_MILLIS
                        else -> {
                            tokens -= 1.0
                            slotStamps.addLast(now)
                            0L
                        }
                    }
                }
                if (waitMillis <= 0L) return null
                if (!notified) {
                    notified = true
                    onQueued?.invoke(waitMillis)
                }
                delay(waitMillis.coerceAtMost(WINDOW_MILLIS) + SLOT_JITTER_MILLIS)
            }
        } finally {
            if (priority) waitingHigh.decrementAndGet()
        }
    }

    /** 一拍的时长：60 秒摊到每分钟额度上；额度很大时兜一个下限，不要一秒发几十个。 */
    private fun intervalMillis(settings: TranslateSettings): Long =
        (WINDOW_MILLIS_SHORT / settings.requestsPerMinute.coerceAtLeast(1))
            .coerceAtLeast(MIN_INTERVAL_MILLIS)

    /** 服务端说太频繁时先退两拍、把令牌清零，避免拿仅剩的额度继续撞。 */
    private suspend fun penalize(settings: TranslateSettings) {
        gate.withLock {
            val now = SystemClock.elapsedRealtime()
            penaltyUntilMillis = maxOf(penaltyUntilMillis, now + intervalMillis(settings) * 2)
            tokens = 0.0
            refillAtMillis = now
        }
    }

    /** 错误里能看出是频率/额度问题吗。 */
    private fun isRateLimitError(error: Throwable?): Boolean {
        val message = error?.message.orEmpty()
        return message.contains("429") ||
            message.contains("请求过于频繁") ||
            message.contains("请求太频繁") ||
            message.contains("rate_limit") ||
            message.contains("额度不足")
    }



    private fun payload(settings: TranslateSettings, source: String, instruction: String? = null): String {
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

    private fun extractContent(body: String): String {
        val content = runCatching {
            Json.parseToJsonElement(body)
                .jsonObject["choices"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("message")
                ?.jsonObject
                ?.get("content")
                ?.jsonPrimitive
                ?.content
        }.getOrNull()
        if (content.isNullOrBlank()) {
            throw TranslateException("接口返回不是 OpenAI 兼容结构（缺少 choices[0].message.content）")
        }
        return content.trim()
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
        const val WINDOW_MILLIS = 61_000L

        /** 发牌间隔按 60 秒摊：留一秒余量给网络抖动，免得压着服务端的整分边界被判超频。 */
        private const val WINDOW_MILLIS_SHORT = 60_000L

        /** 一次最多攒几个令牌：够首屏连发几批，又不至于把一分钟额度一口气打光。 */
        private const val BURST_TOKENS = 2

        /** 发牌间隔下限：额度调到很大时也要有个最小间隔。 */
        private const val MIN_INTERVAL_MILLIS = 200L

        /** 等名额的最小轮询间隔。 */
        private const val MIN_WAIT_MILLIS = 50L

        /** 让位一次的长度：低优先级把这一拍让给等首屏的高优先级请求。 */
        private const val HIGH_YIELD_MILLIS = 120L

        /** 压着边界发容易被判成连续请求，加一点点抖动。 */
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
