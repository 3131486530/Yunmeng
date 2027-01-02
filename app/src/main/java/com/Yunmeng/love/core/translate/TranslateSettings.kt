package com.Yunmeng.love.core.translate

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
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
     * 模型上下文窗口（token），用户可在设置页可视化编辑，默认 512K。
     *
     * 整屏一刀的字数上限按它折算（见 AutoTranslate.contextCharsLimit）：
     * 窗口调小，一次送出去的字就跟着少，不会一头撞上输入上限；调大也不会超过整屏口径。
     */
    val contextWindowTokens: Int = DEFAULT_CONTEXT_WINDOW_TOKENS,
    /**
     * 单次输出上限（token），用户可在设置页可视化编辑，默认 65,536。
     *
     * 直接作为请求里的 max_tokens 发出去。以前写死 8,192，整屏一刀超过这个量就被截。
     */
    val maxOutputTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
    /**
     * 翻译风格要求，用户可在设置页可视化编辑。
     *
     * 默认是一条完整的日本轻小说翻译口径（分段换行、对话口语化、人称与专名统一、不加不减、只出简体中文），
     * 设置页打开就有内容，用户在这个基础上改，不用自己写。分行、段数、只输出译文这些硬结构约束
     * 另由客户端固定拼装，用户改不到这段也改不坏批量翻译的解析口径。
     */
    val stylePrompt: String = DEFAULT_STYLE_PROMPT,
    /**
     * 是否在顶部工具栏右下角显示翻译额度牌，默认开启。
     *
     * 牌子上写的是这一分钟还剩几次、多久回满。它只管显示，不参与限速：
     * 关掉只是顶栏不再画这块牌子，排队、闸门与整窗恢复的节奏一点不变。
     */
    val showQuotaChip: Boolean = DEFAULT_SHOW_QUOTA_CHIP,
) {
    /** 三项都填了才算可用。 */
    val configured: Boolean
        get() = endpoint.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    /** 0 表示不限速，其余按每分钟次数在客户端排队。 */
    val rateLimited: Boolean
        get() = requestsPerMinute > 0

    /**
     * 落盘与发请求之前统一收口：两个 token 值留空（0）或越界时夹回区间。
     *
     * 编辑框要允许用户一位一位地敲，输入中途不夹；只在真正用的时候夹一次。
     */
    fun normalized(): TranslateSettings = copy(
        contextWindowTokens = contextWindowTokens
            .takeIf { it > 0 }
            ?.coerceIn(MIN_CONTEXT_WINDOW_TOKENS, MAX_CONTEXT_WINDOW_TOKENS)
            ?: DEFAULT_CONTEXT_WINDOW_TOKENS,
        maxOutputTokens = maxOutputTokens
            .takeIf { it > 0 }
            ?.coerceIn(MIN_MAX_OUTPUT_TOKENS, MAX_MAX_OUTPUT_TOKENS)
            ?: DEFAULT_MAX_OUTPUT_TOKENS,
    )

    companion object {
        const val DEFAULT_ENDPOINT = "https://api.agnes-ai.cn/v1"

        /** 模型 ID 用接口文档里的全小写连字符形式，不是控制台里的显示名。 */
        const val DEFAULT_MODEL = "agnes-3.0-flash"
        const val DEFAULT_TARGET_LANGUAGE = "简体中文"

        /** 免费额度常见上限是每分钟 10 次，默认 9 次留一次余量。 */
        const val DEFAULT_REQUESTS_PER_MINUTE = 9
        const val MAX_REQUESTS_PER_MINUTE = 600

        /** 顶栏额度牌默认显示：不限速或翻译没配好时，即使开着也不会画。 */
        const val DEFAULT_SHOW_QUOTA_CHIP = true

        /** 模型口径：上下文 512K。设置页默认值就是这个，改它就等于改一次能送多少字。 */
        const val DEFAULT_CONTEXT_WINDOW_TOKENS = 524_288
        const val MIN_CONTEXT_WINDOW_TOKENS = 8_192
        const val MAX_CONTEXT_WINDOW_TOKENS = 4_000_000

        /** 模型口径：单次输出 65,536 token。设置页默认值就是这个，直接当 max_tokens 发。 */
        const val DEFAULT_MAX_OUTPUT_TOKENS = 65_536
        const val MIN_MAX_OUTPUT_TOKENS = 512
        const val MAX_MAX_OUTPUT_TOKENS = 400_000

        /**
         * 内置默认风格要求：用户没写风格提示词时用它，也是设置页编辑框的预填内容。
         *
         * 只包含语气、断句、人称、专名一致这类软要求，结构约束另由 [TranslateClient] 固定拼装。
         */
        const val DEFAULT_STYLE_PROMPT =
            "请以下列要求翻译：保留原文的段落划分与换行，不合并段落、不拆分句子。" +
                "对话部分使用符合角色身份的日常口语，禁止书面腔、敬语体或翻译腔。" +
                "根据上下文自然呈现角色的说话方式，不额外添加语气词。" +
                "内心独白和吐槽不得拉长、扩写或添加修饰，严格对应原文长度。" +
                "联系上下文正确使用人称代词，不擅自添加原文没有的代词。人名与专有名词前后统一。" +
                "不添加原文没有的内容，不省略原文信息，不做总结或解释。" +
                "只输出简体中文，不要附加任何说明。"

        /**
         * 旧版内置风格要求：老用户 DataStore 里存的还是这些句子，读到就换成新的默认值。
         *
         * 不换的话，改默认提示词只对全新安装生效，升级上来的用户编辑框里还是旧内容。
         * 第一句是最早的版本，后面两句是「日本轻小说风格」版本，都是曾经的默认值。
         */
        const val LEGACY_STYLE_PROMPT =
            "要求：保留原文的段落划分与换行，保留语气与断句，人名与专有名词前后一致。"

        /** 「日本轻小说风格」版本的默认风格要求，从它升级上来的用户同样换成新默认值。 */
        const val LEGACY_STYLE_PROMPT_LIGHT_NOVEL =
            "以日本轻小说的风格进行翻译：保留原文的段落划分与换行，不合并段落、不拆分句子。" +
                "对话部分保持口语化，体现角色性格和语气差异（如傲娇、冷淡、元气等）。" +
                "内心独白和吐槽保持轻快、短促的节奏感。联系上下文正确使用人称代词，不擅自添加原文没有的代词。" +
                "人名与专有名词前后统一。不添加原文没有的内容，不省略原文信息，不做总结或解释。" +
                "只输出简体中文，不要附加任何说明。"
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
            showQuotaChip = preferences[KEY_SHOW_QUOTA_CHIP]
                ?: TranslateSettings.DEFAULT_SHOW_QUOTA_CHIP,
            contextWindowTokens = (preferences[KEY_CONTEXT_WINDOW_TOKENS]
                ?: TranslateSettings.DEFAULT_CONTEXT_WINDOW_TOKENS).coerceIn(
                TranslateSettings.MIN_CONTEXT_WINDOW_TOKENS,
                TranslateSettings.MAX_CONTEXT_WINDOW_TOKENS,
            ),
            maxOutputTokens = (preferences[KEY_MAX_OUTPUT_TOKENS]
                ?: TranslateSettings.DEFAULT_MAX_OUTPUT_TOKENS).coerceIn(
                TranslateSettings.MIN_MAX_OUTPUT_TOKENS,
                TranslateSettings.MAX_MAX_OUTPUT_TOKENS,
            ),
            stylePrompt = preferences[KEY_STYLE_PROMPT]
                ?.trim()
                ?.takeIf { it.isNotBlank() && it !in LEGACY_STYLE_PROMPTS }
                ?: TranslateSettings.DEFAULT_STYLE_PROMPT,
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
            preferences[KEY_SHOW_QUOTA_CHIP] = settings.showQuotaChip
            val normalized = settings.normalized()
            preferences[KEY_CONTEXT_WINDOW_TOKENS] = normalized.contextWindowTokens
            preferences[KEY_MAX_OUTPUT_TOKENS] = normalized.maxOutputTokens
            preferences[KEY_STYLE_PROMPT] = settings.stylePrompt.trim()
                .ifBlank { TranslateSettings.DEFAULT_STYLE_PROMPT }
        }
    }

    /**
     * 只翻转额度牌开关。
     *
     * 开关是点一下就该立刻见效的小设置，不该陪着「保存并测试」把别处的草稿一起落盘，
     * 所以单独写这一个键。
     */
    suspend fun saveShowQuotaChip(shown: Boolean) {
        store.edit { preferences ->
            preferences[KEY_SHOW_QUOTA_CHIP] = shown
        }
    }

    private companion object {
        /** 历史上出现过的内置默认值，读到就换成当前默认，避免升级后编辑框还是旧文案。 */
        val LEGACY_STYLE_PROMPTS = setOf(
            TranslateSettings.LEGACY_STYLE_PROMPT,
            TranslateSettings.LEGACY_STYLE_PROMPT_LIGHT_NOVEL,
        )

        val KEY_ENDPOINT = stringPreferencesKey("endpoint")
        val KEY_API_KEY = stringPreferencesKey("api_key")
        val KEY_MODEL = stringPreferencesKey("model")
        val KEY_TARGET_LANGUAGE = stringPreferencesKey("target_language")
        val KEY_REQUESTS_PER_MINUTE = intPreferencesKey("requests_per_minute")
        val KEY_SHOW_QUOTA_CHIP = booleanPreferencesKey("show_quota_chip")
        val KEY_CONTEXT_WINDOW_TOKENS = intPreferencesKey("context_window_tokens")
        val KEY_MAX_OUTPUT_TOKENS = intPreferencesKey("max_output_tokens")
        val KEY_STYLE_PROMPT = stringPreferencesKey("style_prompt")
    }
}

/** 翻译过程中的可读失败原因，直接展示给用户。 */
class TranslateException(message: String) : Exception(message)
