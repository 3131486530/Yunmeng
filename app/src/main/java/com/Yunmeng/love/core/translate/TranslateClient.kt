package com.Yunmeng.love.core.translate

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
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

    suspend fun translate(settings: TranslateSettings, text: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val source = text.trim()
                if (source.isEmpty()) throw TranslateException("没有可翻译的内容")
                if (!settings.configured) {
                    throw TranslateException("翻译未配置：请先在设置里填接口地址、模型名与 API Key")
                }
                val request = Request.Builder()
                    .url(chatCompletionsUrl(settings.endpoint))
                    .header("Authorization", "Bearer ${settings.apiKey.trim()}")
                    .header("Content-Type", "application/json")
                    .post(payload(settings, source).toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body.string()
                    if (!response.isSuccessful) {
                        throw TranslateException(describe(response.code, body))
                    }
                    extractContent(body)
                }
            }
        }

    private fun payload(settings: TranslateSettings, source: String): String {
        val systemPrompt = buildString {
            append("你是专业文学翻译，把用户给出的小说正文翻译成")
            append(settings.targetLanguage.ifBlank { TranslateSettings.DEFAULT_TARGET_LANGUAGE })
            append("。要求：保留原文的段落划分与换行，保留语气与断句，人名与专有名词前后一致；")
            append("只输出译文正文，不要解释、不要加注、不要重复原文。")
        }
        return buildJsonObject {
            put("model", settings.model.trim())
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
        val reason = when (code) {
            400 -> "请求被拒绝：模型名或参数不正确"
            401, 403 -> "认证失败：API Key 无效、过期，或没有该模型的权限"
            404 -> "接口地址不存在：确认填的是 chat/completions 这一层的地址"
            413 -> "内容太长：这一页文字超出接口的输入上限"
            429 -> "请求过于频繁或额度不足：稍后再试，或检查账户余额"
            in 500..599 -> "接口服务端异常，稍后重试"
            else -> "接口返回异常：HTTP $code"
        }
        return if (detail.isEmpty()) reason else "$reason（$detail）"
    }

    /** 用户可能只填了 base url，这里补成 chat/completions。 */
    private fun chatCompletionsUrl(endpoint: String): String {
        val trimmed = endpoint.trim()
        if (trimmed.endsWith("/chat/completions")) return trimmed
        return trimmed.trimEnd('/') + "/chat/completions"
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
