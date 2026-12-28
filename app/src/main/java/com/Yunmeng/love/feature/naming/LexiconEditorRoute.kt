@file:OptIn(ExperimentalMaterial3Api::class)

package com.Yunmeng.love.feature.naming

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.feature.editor.EditorScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.material3.ExperimentalMaterial3Api

private const val LEXICON_DRAFT_TITLE = "词库草稿"

/** 词库编辑的一节：标题 + 词条。 */
data class LexiconSection(val title: String, val words: List<String>)

/**
 * 词库编辑：直接用章节编辑器本体。
 *
 * 做法是先建一条临时作品与章节，把词库文本写进章节，然后打开真正的 [EditorScreen]，
 * 编辑器长什么样、有什么工具栏、排版如何，词库编辑就是什么样。
 * 退出时取走正文，写回词库并删除临时作品。
 *
 * 文本用「【栏目名】」分段，以便把一篇文章拆回多个栏目。
 */
@Composable
fun LexiconEditorRoute(
    sections: List<LexiconSection>,
    onDismiss: (List<LexiconSection>) -> Unit,
) {
    val context = LocalContext.current
    val application = context.applicationContext as YunmengApplication
    val scope = rememberCoroutineScope()
    val initialText = remember(sections) { buildLexiconBody(sections) }

    var ids by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var closed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        val novelId = application.container.novelDao.upsert(
            NovelEntity(
                title = LEXICON_DRAFT_TITLE,
                wordCount = initialText.length,
                chapterCount = 1,
                createdAt = now,
                updatedAt = now,
            ),
        )
        val chapterId = application.container.chapterDao.upsert(
            ChapterEntity(
                novelId = novelId,
                title = LEXICON_DRAFT_TITLE,
                content = initialText,
                position = 0,
                wordCount = initialText.length,
                createdAt = now,
                updatedAt = now,
            ),
        )
        ids = novelId to chapterId
    }

    val current = ids
    if (current == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val (novelId, chapterId) = current
    EditorScreen(
        novelId = novelId,
        chapterId = chapterId,
        onBack = { },
        onReadChapter = { },
        minimalMode = true,
        captureTextOnExit = { text ->
            if (!closed) {
                closed = true
                val parsed = parseLexiconBody(text)
                scope.launch(Dispatchers.IO) {
                    // 临时作品用完即删，级联清掉章节
                    application.container.novelDao.deleteById(novelId)
                }
                onDismiss(parsed)
            }
        },
    )
}

/** 把各栏目拼成一段带标题的正文。 */
fun buildLexiconBody(sections: List<LexiconSection>): String =
    sections.joinToString("\n\n") { section ->
        "【${section.title}】\n" + section.words.joinToString("、")
    }

/** 从正文里按【标题】拆回各栏目，词条沿用顿号或换行分隔。 */
fun parseLexiconBody(text: String): List<LexiconSection> {
    val result = mutableListOf<LexiconSection>()
    var title: String? = null
    val buffer = StringBuilder()

    fun flush() {
        val t = title ?: return
        val words = buffer.toString()
            .split('\n', '，', ',', '、', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("【") }
            .distinct()
        result += LexiconSection(t, words)
        buffer.setLength(0)
    }

    for (line in text.lines()) {
        val trimmed = line.trim()
        if (trimmed.startsWith("【") && trimmed.endsWith("】")) {
            flush()
            title = trimmed.removePrefix("【").removeSuffix("】")
        } else {
            buffer.append(line).append('\n')
        }
    }
    flush()
    return result
}