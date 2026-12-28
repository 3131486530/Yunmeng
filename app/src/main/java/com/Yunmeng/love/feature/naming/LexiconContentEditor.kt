@file:OptIn(ExperimentalMaterial3Api::class)

package com.Yunmeng.love.feature.naming

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.Yunmeng.love.core.naming.LexiconCategory
import com.Yunmeng.love.feature.editor.EditorScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

private const val LEXICON_DRAFT_TITLE = "词库草稿"
private const val PREFIX_BLOCK = "前缀"
private const val SUFFIX_BLOCK = "后缀"

/**
 * 单个分类的词条编辑：直接用章节编辑器本体。
 *
 * 文本只有两段，前缀与后缀各占一段，用 `---` 分开：
 *
 * ```
 * 前缀：黄昏、晨曦
 * ---
 * 后缀：森、湖
 * ```
 *
 * 分类的层级与名字在管理页维护，这里只管内容。
 */
@Composable
fun LexiconContentEditor(
    category: LexiconCategory,
    onDismiss: (prefixes: List<String>, suffixes: List<String>) -> Unit,
) {
    val context = LocalContext.current
    val application = context.applicationContext as YunmengApplication
    val scope = rememberCoroutineScope()
    val initialText = remember(category.id, category.prefixes, category.suffixes) {
        buildString {
            append("$PREFIX_BLOCK：").append(category.prefixes.joinToString("、")).append('\n')
            append("---\n")
            append("$SUFFIX_BLOCK：").append(category.suffixes.joinToString("、"))
        }
    }

    var ids by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var closed by remember { mutableStateOf(false) }

    LaunchedEffect(category.id) {
        // 打开前先清掉上一次的草稿：删除发生在编辑器出现之前，不会引起界面回退
        runCatching {
            application.container.novelDao.observeAllIncludingDeleted().first()
                .filter { it.title == LEXICON_DRAFT_TITLE && it.deletedAt == 0L }
                .forEach { application.container.novelDao.deleteById(it.id) }
        }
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
                title = category.title,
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
                val pieces = text.split("---")
                val prefixes = splitWords(pieces.getOrElse(0) { "" }, PREFIX_BLOCK)
                val suffixes = splitWords(pieces.getOrElse(1) { "" }, SUFFIX_BLOCK)
                onDismiss(prefixes, suffixes)
            }
        },
    )
}

/** 去掉「前缀：」这类标签，再按顿号/换行/逗号切词。 */
private fun splitWords(raw: String, label: String): List<String> {
    val cleaned = raw
        .replace("$label：", "")
        .replace("$label:", "")
    return cleaned
        .split('\n', '，', ',', '、', ' ')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
}