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
) {
    /** 三项都填了才算可用。 */
    val configured: Boolean
        get() = endpoint.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    /** 0 表示不限速，其余按每分钟次数在客户端排队。 */
    val rateLimited: Boolean
        get() = requestsPerMinute > 0

    companion object {
        const val DEFAULT_ENDPOINT = "https://api.agnes-ai.cn/v1"

        /** 模型 ID 用接口文档里的全小写连字符形式，不是控制台里的显示名。 */
        const val DEFAULT_MODEL = "agnes-3.0-flash"
        const val DEFAULT_TARGET_LANGUAGE = "简体中文"

        /** 免费额度常见上限是每分钟 10 次，默认 9 次留一次余量。 */
        const val DEFAULT_REQUESTS_PER_MINUTE = 9
        const val MAX_REQUESTS_PER_MINUTE = 600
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
        }
    }

    private companion object {
        val KEY_ENDPOINT = stringPreferencesKey("endpoint")
        val KEY_API_KEY = stringPreferencesKey("api_key")
        val KEY_MODEL = stringPreferencesKey("model")
        val KEY_TARGET_LANGUAGE = stringPreferencesKey("target_language")
        val KEY_REQUESTS_PER_MINUTE = intPreferencesKey("requests_per_minute")
    }
}

/** 翻译过程中的可读失败原因，直接展示给用户。 */
class TranslateException(message: String) : Exception(message)
