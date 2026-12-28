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

    val tocTitles = remember(categories) {
        val parents = parentTitles(categories)
        categories.map { displayTitleOf(it, parents) }
    }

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
        tocTitles = tocTitles,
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

/** 标题表：一级 id → 标题，用于把二级写成「父/子」。 */
private fun parentTitles(categories: List<LexiconCategory>): Map<String, String> =
    categories.filter { it.parent == null }.associate { it.id to it.title }

/** 分类在编辑器里的显示标题：一级就是名字，二级写成「父/子」。 */
fun displayTitleOf(category: LexiconCategory, parents: Map<String, String>): String {
    val parent = category.parent ?: return category.title
    return (parents[parent] ?: parent) + "/" + category.title
}

/** 把分类表拼成编辑器文本，一级二级都输出，层级用「父/子」表示。 */
fun buildCategoryDocument(categories: List<LexiconCategory>): String {
    val parents = parentTitles(categories)
    return categories.joinToString("\n\n") { category ->
        buildString {
            append("【").append(displayTitleOf(category, parents)).append("】\n")
            append("$PREFIX_BLOCK：").append(category.prefixes.joinToString("、")).append('\n')
            append("---\n")
            append("$SUFFIX_BLOCK：").append(category.suffixes.joinToString("、"))
        }
    }
}

/**
 * 从编辑器文本重建分类表。
 *
 * 标题带 `/` 视为二级，斜杠前是父分类名；父分类不存在时自动补一个空的一级，
 * 保证层级完整。分类全删光也允许，面板会变成空的。
 */
fun parseCategoryDocument(text: String, originals: List<LexiconCategory>): List<LexiconCategory> {
    val originalByTitle = originals.associateBy { (it.parent ?: "") + "/" + it.title }
    val originalTop = originals.filter { it.parent == null }.associateBy { it.title }
    val result = mutableListOf<LexiconCategory>()
    val topIdsByTitle = mutableMapOf<String, String>()

    val blocks = text.split("【")
    for (block in blocks) {
        if (block.isBlank()) continue
        val close = block.indexOf('】')
        if (close < 0) continue
        val display = block.substring(0, close).trim()
        if (display.isEmpty()) continue
        val body = block.substring(close + 1)

        val pieces = body.split("---")
        val prefixes = splitWords(pieces.getOrElse(0) { "" }, PREFIX_BLOCK)
        val suffixes = splitWords(pieces.getOrElse(1) { "" }, SUFFIX_BLOCK)

        val slash = display.indexOf('/')
        if (slash < 0) {
            // 一级
            val original = originalTop[display]
            val id = original?.id ?: ("c_" + display.hashCode().toString().replace("-", "n"))
            topIdsByTitle[display] = id
            result.firstOrNull { it.id == id }?.let { return@let }
            result += LexiconCategory(id = id, title = display, prefixes = prefixes, suffixes = suffixes)
        } else {
            val parentTitle = display.substring(0, slash).trim()
            val childTitle = display.substring(slash + 1).trim()
            if (childTitle.isEmpty()) continue
            val parentId = topIdsByTitle[parentTitle]
                ?: originalTop[parentTitle]?.id
                ?: ("c_" + parentTitle.hashCode().toString().replace("-", "n"))
            if (parentTitle !in topIdsByTitle) {
                topIdsByTitle[parentTitle] = parentId
                if (result.none { it.id == parentId }) {
                    val parentOriginal = originalTop[parentTitle]
                    result += LexiconCategory(
                        id = parentId,
                        title = parentTitle,
                        prefixes = parentOriginal?.prefixes.orEmpty(),
                        suffixes = parentOriginal?.suffixes.orEmpty(),
                    )
                }
            }
            val original = originalByTitle["$parentId/$childTitle"] ?: originals.firstOrNull {
                it.parent == parentId && it.title == childTitle
            }
            val id = original?.id
                ?: ("c_" + parentId + "_" + childTitle.hashCode().toString().replace("-", "n"))
            if (result.none { it.id == id }) {
                result += LexiconCategory(
                    id = id,
                    title = childTitle,
                    parent = parentId,
                    prefixes = prefixes,
                    suffixes = suffixes,
                )
            }
        }
    }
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