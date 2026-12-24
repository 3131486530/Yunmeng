package com.Yunmeng.love.core.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow


/** 朗读状态。sentences 为当前朗读文本内的句子区间，供界面高亮使用。 */
data class SpeechState(
    val ready: Boolean = false,
    val speaking: Boolean = false,
    val sentenceIndex: Int = -1,
    val sentences: List<IntRange> = emptyList(),
    val spokenText: String = "",
    val error: String? = null,
)

/**
 * 阅读页朗读控制器。直接用系统 TextToSpeech，不引入云端合成，
 * 句子区间由 [ReaderSentenceSplitter] 切分，逐句入队，当前句通过状态回传给界面高亮。
 */
class ReaderSpeechController(context: Context) {

    private val appContext: Context = context.applicationContext

    private val _state = MutableStateFlow(SpeechState())
    val state: StateFlow<SpeechState> = _state.asStateFlow()

    private var engine: TextToSpeech? = null
    private var initializing = false
    private var pending: Pair<String, Int>? = null

    fun speak(text: String, startSentenceIndex: Int = 0) {
        val sentences = ReaderSentenceSplitter.split(text)
        if (sentences.isEmpty()) {
            _state.value = SpeechState(ready = _state.value.ready, error = "没有可以朗读的内容")
            return
        }
        ensureEngine()
        val ready = engine != null && _state.value.ready
        _state.value = SpeechState(
            ready = _state.value.ready,
            speaking = true,
            sentenceIndex = startSentenceIndex.coerceIn(0, sentences.lastIndex),
            sentences = sentences,
            spokenText = text,
        )
        if (!ready) {
            pending = text to startSentenceIndex
            return
        }
        enqueue(text, sentences, startSentenceIndex.coerceIn(0, sentences.lastIndex))
    }

    fun stop() {
        pending = null
        engine?.stop()
        _state.value = SpeechState(ready = _state.value.ready)
    }

    fun release() {
        pending = null
        runCatching { engine?.stop() }
        runCatching { engine?.shutdown() }
        engine = null
        initializing = false
        _state.value = SpeechState()
    }

    private fun enqueue(text: String, sentences: List<IntRange>, start: Int) {
        val target = engine ?: return
        for (index in start..sentences.lastIndex) {
            val range = sentences[index]
            val sentence = text.substring(range.first, range.last + 1)
            val mode = if (index == start) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            target.speak(sentence, mode, null, utteranceId(index))
        }
    }

    private fun ensureEngine() {
        if (engine != null || initializing) return
        initializing = true
        var created: TextToSpeech? = null
        created = TextToSpeech(appContext) { status ->
            initializing = false
            val target = created
            if (status != TextToSpeech.SUCCESS || target == null) {
                _state.value = SpeechState(ready = false, error = "系统语音引擎不可用，请在系统设置里检查朗读引擎")
                return@TextToSpeech
            }
            val supported = target.setLanguage(Locale.SIMPLIFIED_CHINESE)
            if (supported == TextToSpeech.LANG_MISSING_DATA || supported == TextToSpeech.LANG_NOT_SUPPORTED) {
                target.language = Locale.getDefault()
            }
            target.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val index = parseIndex(utteranceId) ?: return
                        _state.value = _state.value.copy(sentenceIndex = index, speaking = true)
                    }

                    override fun onDone(utteranceId: String?) {
                        val index = parseIndex(utteranceId) ?: return
                        val state = _state.value
                        if (index >= state.sentences.lastIndex) {
                            _state.value = SpeechState(ready = true)
                        }
                    }

                    @Deprecated("系统在低版本上走这个回调")
                    override fun onError(utteranceId: String?) {
                        _state.value = _state.value.copy(
                            speaking = false,
                            sentenceIndex = -1,
                            sentences = emptyList(),
                            error = "朗读中断，可能是语音数据不完整",
                        )
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _state.value = _state.value.copy(
                            speaking = false,
                            sentenceIndex = -1,
                            sentences = emptyList(),
                            error = "朗读中断，可能是语音数据不完整（错误码 $errorCode）",
                        )
                    }

                    override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                        // 句子级高亮已足够，逐字回调这里不做处理。
                    }

                },
            )
            _state.value = SpeechState(ready = true)
            val queued = pending
            pending = null
            if (queued != null) {
                speak(queued.first, queued.second)
            }
        }
        engine = created
    }

    private fun utteranceId(index: Int): String = "yunmeng-sentence-$index"

    private fun parseIndex(utteranceId: String?): Int? {
        val raw = utteranceId ?: return null
        return raw.substringAfterLast('-').toIntOrNull()
    }
}

/** 按中文句末标点切句，换行也视为句子边界；返回的是原文本下标区间，用于界面高亮。 */
object ReaderSentenceSplitter {

    private const val TERMINATORS = "。！？…；!?;\n"

    fun split(text: String): List<IntRange> {
        if (text.isBlank()) return emptyList()
        val ranges = mutableListOf<IntRange>()
        var start = -1
        var index = 0
        while (index < text.length) {
            val char = text[index]
            if (char.isWhitespace() && start < 0) {
                index++
                continue
            }
            if (start < 0) start = index
            if (TERMINATORS.indexOf(char) >= 0) {
                var end = index
                while (end + 1 < text.length && TERMINATORS.indexOf(text[end + 1]) >= 0) {
                    end++
                }
                if (text.substring(start, end + 1).isNotBlank()) {
                    ranges += start..end
                }
                start = -1
                index = end + 1
                continue
            }
            index++
        }
        if (start >= 0 && text.substring(start).isNotBlank()) {
            ranges += start..text.lastIndex
        }
        return ranges
    }
}
