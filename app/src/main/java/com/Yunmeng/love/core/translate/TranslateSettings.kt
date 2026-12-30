package com.Yunmeng.love.core.translate

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 翻译配置。
 *
 * 不做离线翻译，全部走用户自备的大模型接口（OpenAI 兼容的 chat/completions）。
 * 接口地址、模型名与 API Key 都由用户在设置里填，应用不内置任何凭据。
 */
data class TranslateSettings(
    val endpoint: String = DEFAULT_ENDPOINT,
    val apiKey: String = "",
    val model: String = DEFAULT_MODEL,
    val targetLanguage: String = DEFAULT_TARGET_LANGUAGE,
    val requestsPerMinute: Int = DEFAULT_REQUESTS_PER_MINUTE,
    /**
     * 翻译风格要求，用户可在设置页可视化编辑。
     *
     * 只影响语气、术语、称呼这类软要求；分行、段数、只输出译文这些结构约束由客户端固定拼装，
     * 用户改不到，批量翻译的解析口径不会被改坏。默认直接带上 [DEFAULT_STYLE_PROMPT] 的正文，
     * 设置页打开就是有内容的，用户在这个基础上改，不用自己去写。
     */
    val stylePrompt: String = DEFAULT_STYLE_PROMPT,
    /**
     * 翻译失败后多久之内不再重试同一个键，单位秒，0 表示失败后立刻可以重试。
     *
     * 只影响「刚失败过的那几条」的重试节奏，不解除 [requestsPerMinute] 的每分钟限额。
     */
    val failureCooldownSeconds: Int = DEFAULT_FAILURE_COOLDOWN_SECONDS,
) {
    /** 三项都填了才算可用。 */
    val configured: Boolean
        get() = endpoint.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    /** 0 表示不限速，其余按每分钟次数在客户端排队。 */
    val rateLimited: Boolean
        get() = requestsPerMinute > 0

    /** 失败冷却的毫秒数：0 表示不冷却，失败后下一次进页面就会重试。 */
    val failureCooldownMillis: Long
        get() = failureCooldownSeconds.coerceAtLeast(0) * 1000L

    companion object {
        const val DEFAULT_ENDPOINT = "https://api.agnes-ai.cn/v1"

        /** 模型 ID 用接口文档里的全小写连字符形式，不是控制台里的显示名。 */
        const val DEFAULT_MODEL = "agnes-3.0-flash"
        const val DEFAULT_TARGET_LANGUAGE = "简体中文"

        /** 免费额度常见上限是每分钟 10 次，默认 9 次留一次余量。 */
        const val DEFAULT_REQUESTS_PER_MINUTE = 9
        const val MAX_REQUESTS_PER_MINUTE = 600

        /** 失败后默认冷却一分钟：够让偶发的网络抖动过去，又不用等到下个页面还翻不了。 */
        const val DEFAULT_FAILURE_COOLDOWN_SECONDS = 60
        const val MAX_FAILURE_COOLDOWN_SECONDS = 3600

        /**
         * 内置默认风格要求：用户没写风格提示词时用它，行为与旧版提示词一致。
         *
         * 只包含语气、断句、人名一致这类软要求，结构约束另由 [TranslateClient] 固定拼装。
         */
        const val DEFAULT_STYLE_PROMPT =
            "要求：保留原文的段落划分与换行，保留语气与断句，人名与专有名词前后一致。"
    }
}

private val Context.translateDataStore by preferencesDataStore(name = "translate_preferences")

/** 翻译配置的持久化，只存本地 DataStore。 */
class TranslatePreferences(private val context: Context) {

    private val store = context.translateDataStore

    val settings: Flow<TranslateSettings> = store.data.map { preferences ->
        TranslateSettings(
            endpoint = preferences[KEY_ENDPOINT] ?: TranslateSettings.DEFAULT_ENDPOINT,
            apiKey = preferences[KEY_API_KEY].orEmpty(),
            model = preferences[KEY_MODEL] ?: TranslateSettings.DEFAULT_MODEL,
            targetLanguage = preferences[KEY_TARGET_LANGUAGE] ?: TranslateSettings.DEFAULT_TARGET_LANGUAGE,
            requestsPerMinute = preferences[KEY_REQUESTS_PER_MINUTE]
                ?: TranslateSettings.DEFAULT_REQUESTS_PER_MINUTE,
            stylePrompt = preferences[KEY_STYLE_PROMPT]
                ?.takeIf { it.isNotBlank() }
                ?: TranslateSettings.DEFAULT_STYLE_PROMPT,
            failureCooldownSeconds = preferences[KEY_FAILURE_COOLDOWN_SECONDS]
                ?: TranslateSettings.DEFAULT_FAILURE_COOLDOWN_SECONDS,
        )
    }

    suspend fun save(settings: TranslateSettings) {
        store.edit { preferences ->
            preferences[KEY_ENDPOINT] = settings.endpoint.trim()
            preferences[KEY_API_KEY] = settings.apiKey.trim()
            preferences[KEY_MODEL] = settings.model.trim()
            preferences[KEY_TARGET_LANGUAGE] = settings.targetLanguage.trim()
                .ifBlank { TranslateSettings.DEFAULT_TARGET_LANGUAGE }
            preferences[KEY_REQUESTS_PER_MINUTE] = settings.requestsPerMinute
                .coerceIn(0, TranslateSettings.MAX_REQUESTS_PER_MINUTE)
            preferences[KEY_STYLE_PROMPT] = settings.stylePrompt.trim()
                .ifBlank { TranslateSettings.DEFAULT_STYLE_PROMPT }
            preferences[KEY_FAILURE_COOLDOWN_SECONDS] = settings.failureCooldownSeconds
                .coerceIn(0, TranslateSettings.MAX_FAILURE_COOLDOWN_SECONDS)
        }
    }

    private companion object {
        val KEY_ENDPOINT = stringPreferencesKey("endpoint")
        val KEY_API_KEY = stringPreferencesKey("api_key")
        val KEY_MODEL = stringPreferencesKey("model")
        val KEY_TARGET_LANGUAGE = stringPreferencesKey("target_language")
        val KEY_REQUESTS_PER_MINUTE = intPreferencesKey("requests_per_minute")
        val KEY_STYLE_PROMPT = stringPreferencesKey("style_prompt")
        val KEY_FAILURE_COOLDOWN_SECONDS = intPreferencesKey("failure_cooldown_seconds")
    }
}

/** 翻译过程中的可读失败原因，直接展示给用户。 */
class TranslateException(message: String) : Exception(message)
