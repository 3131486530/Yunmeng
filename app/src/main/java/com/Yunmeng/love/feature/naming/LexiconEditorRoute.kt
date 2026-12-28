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

private const val LEXICON_DRAFT_TITLE = "词库草稿"
private const val PREFIX_BLOCK = "前缀"
private const val SUFFIX_BLOCK = "后缀"

/**
 * 词库编辑：直接用章节编辑器本体编辑整张分类表。
 *
 * 每个分类一段，段内用 `---` 分出前缀与后缀：
 *
 * ```
 * 【地点】
 * 黄昏、晨曦
 * ---
 * 森、湖、溪谷
 * ```
 *
 * 改【】里的文字即改名，整段删掉即删除分类，调整段落顺序即调整分类顺序，
 * 新写一段即新增分类（按前缀 + 后缀组合生成）。
 */
@Composable
fun LexiconEditorRoute(
    categories: List<LexiconCategory>,
    onDismiss: (List<LexiconCategory>) -> Unit,
) {
    val context = LocalContext.current
    val application = context.applicationContext as YunmengApplication
    val scope = rememberCoroutineScope()
    val initialText = remember(categories) { buildCategoryDocument(categories) }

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
                val rebuilt = parseCategoryDocument(text, categories)
                scope.launch(Dispatchers.IO) {
                    application.container.novelDao.deleteById(novelId)
                }
                onDismiss(rebuilt)
            }
        },
    )
}

/** 把分类表拼成编辑器里的文本，只输出有词库的分类（容器不占段落）。 */
fun buildCategoryDocument(categories: List<LexiconCategory>): String =
    categories
        .filter { it.prefixes.isNotEmpty() || it.suffixes.isNotEmpty() }
        .joinToString("\n\n") { category ->
            buildString {
                append("【").append(category.title).append("】\n")
                append("$PREFIX_BLOCK：").append(category.prefixes.joinToString("、")).append('\n')
                append("---\n")
                append("$SUFFIX_BLOCK：").append(category.suffixes.joinToString("、"))
            }
        }

/**
 * 从编辑器文本重建分类表。
 *
 * 标题能对上原有分类就沿用其 id 与归属；对不上就当作新分类，挂在一级。
 */
fun parseCategoryDocument(text: String, originals: List<LexiconCategory>): List<LexiconCategory> {
    val byTitle = originals.associateBy { it.title }
    val parsed = mutableListOf<LexiconCategory>()

    val blocks = text.split("【")
    for (block in blocks) {
        if (block.isBlank()) continue
        val close = block.indexOf('】')
        if (close < 0) continue
        val title = block.substring(0, close).trim()
        if (title.isEmpty()) continue
        val body = block.substring(close + 1)

        val pieces = body.split("---")
        val prefixText = pieces.getOrElse(0) { "" }
        val suffixText = pieces.getOrElse(1) { "" }

        val prefixes = splitWords(prefixText, PREFIX_BLOCK)
        val suffixes = splitWords(suffixText, SUFFIX_BLOCK)
        if (prefixes.isEmpty() && suffixes.isEmpty()) continue

        val original = byTitle[title]
        parsed += LexiconCategory(
            id = original?.id ?: ("custom_" + title.hashCode().toString().replace("-", "n")),
            title = title,
            parent = original?.parent,
            prefixes = prefixes,
            suffixes = suffixes,
        )
    }

    // 容器分类（自身没有词库、只做分组）保持存在，交给子分类引用
    val containers = originals.filter { original ->
        original.parent == null && originals.any { it.parent == original.id }
    }
    val result = mutableListOf<LexiconCategory>()
    val emittedContainers = mutableSetOf<String>()
    for (category in parsed) {
        val parent = category.parent
        if (parent != null && emittedContainers.add(parent)) {
            containers.firstOrNull { it.id == parent }?.let { result += it }
        }
        result += category
    }
    // 仍无子分类的容器丢弃，面板会自然隐藏
    return result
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