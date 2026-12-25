package com.Yunmeng.love.core.translate

/**
 * 轻小说阅读的自动翻译：只对非简体内容生效，译文直接替换正文，不弹任何面板。
 *
 * 判断口径：日文假名、韩文、繁体中文、非中文正文都算「非简体」，需要翻成设置里的目标语言；
 * 简体正文原样显示，不会触发任何请求。
 */
object AutoTranslate {

    /** 单次请求的字符上限，超过就按段落分批，避免大模型把长文截断。 */
    private const val BATCH_CHARS = 1000

    /** 最多分多少批，超过就放弃自动翻译，宁可显示原文也不发一堆请求。 */
    private const val MAX_BATCHES = 24

    private const val MAX_CACHE_ENTRIES = 24

    /** 常见繁体字特征集，用来把繁体正文和简体正文区分开。 */
    private const val TRADITIONAL_MARKS =
        "這個們來時說為對麼樣國學實現發覺開關會過還進讓從見聽問題語讀書頁東車門長應與點種動當後經頭給帶話詞無變親錢麗兩"

    private val cache = object : LinkedHashMap<String, String>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, String>,
        ): Boolean = size > MAX_CACHE_ENTRIES
    }

    fun cached(key: String): String? = synchronized(cache) { cache[key] }

    fun store(key: String, value: String) {
        synchronized(cache) { cache[key] = value }
    }

    /** 正文是否不是简体中文，需要翻译。 */
    fun needsTranslation(source: String): Boolean {
        var kana = 0
        var hangul = 0
        var han = 0
        var latin = 0
        var marks = 0
        for (ch in source) {
            when {
                ch in '\u3040'..'\u30FF' -> kana++
                ch in '\uAC00'..'\uD7AF' -> hangul++
                ch in '\u4E00'..'\u9FFF' -> {
                    han++
                    if (ch in TRADITIONAL_MARKS) marks++
                }

                ch in 'A'..'Z' || ch in 'a'..'z' -> latin++
            }
        }
        val letters = kana + hangul + han + latin
        if (letters < 20) return false
        // 日文、韩文正文：假名/谚文占一定比例就是外来文本。
        if (kana > 0 && kana * 100 / letters >= 3) return true
        if (hangul > 0 && hangul * 100 / letters >= 3) return true
        // 繁体正文：命中两个以上繁体特征字，且占汉字总数 1% 以上。
        if (han > 0 && marks >= 2 && marks * 100 >= han) return true
        // 完全不含汉字、又主要是拉丁字母：非中文正文。
        return han == 0 && latin * 100 / letters >= 60
    }

    /** 整章翻译：按段落分批请求，成功后按原顺序拼回一份译文。 */
    suspend fun translate(
        client: TranslateClient,
        settings: TranslateSettings,
        source: String,
    ): Result<String> {
        val batches = batchesOf(source)
        if (batches.isEmpty()) return Result.failure(TranslateException("没有可翻译的内容"))
        if (batches.size > MAX_BATCHES) {
            return Result.failure(TranslateException("正文太长，暂不自动翻译"))
        }
        val out = StringBuilder(source.length)
        for (batch in batches) {
            val piece = client.translate(settings = settings, text = batch).getOrElse { error ->
                return Result.failure(error)
            }
            if (out.isNotEmpty()) out.append('\n')
            out.append(piece.trim())
        }
        return Result.success(out.toString())
    }

    private fun batchesOf(source: String): List<String> {
        val batches = mutableListOf<String>()
        val current = StringBuilder()
        for (line in source.split('\n')) {
            if (current.isNotEmpty() && current.length + line.length + 1 > BATCH_CHARS) {
                batches.add(current.toString())
                current.setLength(0)
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
        if (current.isNotEmpty()) batches.add(current.toString())
        return batches.filter { it.isNotBlank() }
    }
}
