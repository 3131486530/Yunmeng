package com.Yunmeng.love.core.translate

/**
 * 轻小说阅读的自动翻译：只对非简体内容生效，译文直接替换原文，不弹任何面板。
 *
 * 判断口径：日文假名、韩文、繁体中文、非中文正文都算「非简体」，需要翻成设置里的目标语言；
 * 简体正文原样显示，不会触发任何请求。
 *
 * 请求口径：一话只发一次请求，标题与整章正文在同一个请求里翻完；作品标题与简介同理，
 * 一次请求拿到三段译文。翻好当前话后由界面层提前翻译下一话，形成「读一话、译下一话」的循环。
 */
object AutoTranslate {

    /** 一话译文：标题与整章正文。 */
    data class TranslatedEpisode(
        val title: String,
        val text: String,
    )

    /** 作品头部译文：标题、宣传语、简介。 */
    data class TranslatedHeader(
        val title: String,
        val catchphrase: String,
        val introduction: String,
    )

    /** 标题行最长的合理长度，超过就当模型把正文并进了第一行，整段按正文处理。 */
    private const val TITLE_MAX_CHARS = 80

    /** 多段内容之间让模型原样保留的分隔行，要求独立成行。 */
    private const val SECTION_SEPARATOR = "<<<>>>"

    private const val MAX_CACHE_ENTRIES = 8

    /** 常见繁体字特征集，用来把繁体正文和简体正文区分开。 */
    private const val TRADITIONAL_MARKS =
        "這個們來時說為對麼樣國學實現發覺開關會過還進讓從見聽問題語讀書頁東車門長應與點種動當後經頭給帶話詞無變親錢麗兩"

    private val episodeCache = object : LinkedHashMap<String, TranslatedEpisode>(8, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, TranslatedEpisode>,
        ): Boolean = size > MAX_CACHE_ENTRIES
    }

    private val headerCache = object : LinkedHashMap<String, TranslatedHeader>(8, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, TranslatedHeader>,
        ): Boolean = size > MAX_CACHE_ENTRIES
    }

    /** 正在翻译中的话，避免同一个下一话被重复请求。 */
    private val inFlight = mutableSetOf<String>()

    fun cachedEpisode(episodeId: String): TranslatedEpisode? =
        synchronized(episodeCache) { episodeCache[episodeId] }

    fun storeEpisode(episodeId: String, value: TranslatedEpisode) {
        synchronized(episodeCache) { episodeCache[episodeId] = value }
    }

    fun cachedHeader(workId: String): TranslatedHeader? =
        synchronized(headerCache) { headerCache[workId] }

    fun storeHeader(workId: String, value: TranslatedHeader) {
        synchronized(headerCache) { headerCache[workId] = value }
    }

    /** 登记一次预翻译；已经在翻的返回 false，调用方直接跳过。 */
    fun beginPrefetch(episodeId: String): Boolean = synchronized(inFlight) { inFlight.add(episodeId) }

    fun endPrefetch(episodeId: String) {
        synchronized(inFlight) { inFlight.remove(episodeId) }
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

    /**
     * 标题、宣传语这类短文本是否需要翻译：字数太少不按比例算，只看有没有假名、谚文或繁体特征字。
     */
    fun needsShortTranslation(source: String): Boolean {
        if (source.isBlank()) return false
        var han = 0
        var marks = 0
        for (ch in source) {
            when {
                ch in '\u3040'..'\u30FF' -> return true
                ch in '\uAC00'..'\uD7AF' -> return true
                ch in '\u4E00'..'\u9FFF' -> {
                    han++
                    if (ch in TRADITIONAL_MARKS) marks++
                }
            }
        }
        return han > 0 && marks >= 2 && marks * 100 >= han
    }

    /**
     * 整章一次翻完：标题作为输入第一行，正文紧随其后，一个请求拿回标题译文与整章译文。
     *
     * 模型没按格式给出标题时退回站点原标题，正文不丢。
     */
    suspend fun translateEpisode(
        client: TranslateClient,
        settings: TranslateSettings,
        title: String,
        source: String,
    ): Result<TranslatedEpisode> {
        val body = source.trim()
        if (body.isEmpty()) return Result.failure(TranslateException("没有可翻译的内容"))
        val head = title.trim()
        val combined = buildString {
            if (head.isNotEmpty()) {
                append(head)
                append('\n')
                append('\n')
            }
            append(body)
        }
        val instruction = if (head.isEmpty()) {
            null
        } else {
            "输入的第一行是一话的标题，空一行之后才是正文。" +
                "请把标题译文单独放在第一行，再空一行输出正文译文；标题只占一行，不要并进正文，正文分段与换行保持不变。"
        }
        val translated = client.translate(
            settings = settings,
            text = combined,
            instruction = instruction,
        ).getOrElse { error -> return Result.failure(error) }
        if (head.isEmpty()) return Result.success(TranslatedEpisode(title = title, text = translated.trim()))
        val lines = translated.trim().lines()
        val firstIndex = lines.indexOfFirst { it.isNotBlank() }
        if (firstIndex < 0) return Result.failure(TranslateException("译文为空"))
        val titleLine = lines[firstIndex].trim()
        val rest = lines.drop(firstIndex + 1).dropWhile { it.isBlank() }.joinToString("\n").trim()
        if (rest.isEmpty() || titleLine.length > TITLE_MAX_CHARS) {
            // 模型把标题并进了正文：整段当正文，标题保留原文。
            return Result.success(TranslatedEpisode(title = title, text = translated.trim()))
        }
        return Result.success(TranslatedEpisode(title = titleLine, text = rest))
    }

    /**
     * 作品头部一次翻完：标题、宣传语、简介用固定分隔行分开，同一个请求拿回三段译文。
     *
     * 段数对不上时判定请求无效，界面继续显示原文，不拼出一段错位的假译文。
     */
    suspend fun translateHeader(
        client: TranslateClient,
        settings: TranslateSettings,
        title: String,
        catchphrase: String,
        introduction: String,
    ): Result<TranslatedHeader> {
        val sections = listOf(title.trim(), catchphrase.trim(), introduction.trim())
        if (sections.all { it.isEmpty() }) {
            return Result.failure(TranslateException("没有可翻译的内容"))
        }
        val combined = sections.joinToString(separator = "\n$SECTION_SEPARATOR\n")
        val instruction = "输入用单独一行 $SECTION_SEPARATOR 分成三段，依次是作品标题、宣传语、简介。" +
            "请按同样的顺序、同样的分隔行输出三段译文，空段仍然留空；只保留两个分隔行，不要增删或改写分隔行。"
        val translated = client.translate(
            settings = settings,
            text = combined,
            instruction = instruction,
        ).getOrElse { error -> return Result.failure(error) }
        val parts = splitSections(translated)
        if (parts.size != sections.size) {
            return Result.failure(TranslateException("译文分段没有对齐"))
        }
        return Result.success(
            TranslatedHeader(
                title = parts[0].trim().ifEmpty { title },
                catchphrase = if (catchphrase.isBlank()) catchphrase else parts[1].trim(),
                introduction = if (introduction.isBlank()) introduction else parts[2].trim(),
            ),
        )
    }

    /** 按分隔行切段；行首行尾的空白与多余空行都吃掉，避免段数被空行带偏。 */
    private fun splitSections(text: String): List<String> {
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        for (line in text.lines()) {
            if (line.trim() == SECTION_SEPARATOR) {
                parts += current.toString().trim()
                current.setLength(0)
            } else {
                if (current.isNotEmpty()) current.append('\n')
                current.append(line)
            }
        }
        parts += current.toString().trim()
        return parts
    }
}
