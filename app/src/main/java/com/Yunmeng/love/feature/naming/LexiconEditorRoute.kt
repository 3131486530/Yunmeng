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
        val byId = categories.associateBy { it.id }
        categories.map { pathTitleOf(it, byId) }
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

/** 分类的完整路径标题：一级是名字，往下逐级用「/」连接。 */
fun pathTitleOf(category: LexiconCategory, byId: Map<String, LexiconCategory>): String {
    val parent = category.parent ?: return category.title
    val parentCategory = byId[parent] ?: return category.title
    return pathTitleOf(parentCategory, byId) + "/" + category.title
}

/** 把分类表拼成编辑器文本，任何层级都按「父/子/孙」写出来。 */
fun buildCategoryDocument(categories: List<LexiconCategory>): String {
    val byId = categories.associateBy { it.id }
    return categories.joinToString("\n\n") { category ->
        buildString {
            append("【").append(pathTitleOf(category, byId)).append("】\n")
            append("$PREFIX_BLOCK：").append(category.prefixes.joinToString("、")).append('\n')
            append("---\n")
            append("$SUFFIX_BLOCK：").append(category.suffixes.joinToString("、"))
        }
    }
}

/**
 * 从编辑器文本重建分类表，支持任意层级。
 *
 * 标题里的 `/` 决定层级深度；某一级缺失时会自动补齐，父级 id 尽量沿用原有分类，
 * 这样内置分类（地点、药品等）的生成逻辑不会因为改名以外的小改动而失效。
 */
fun parseCategoryDocument(text: String, originals: List<LexiconCategory>): List<LexiconCategory> {
    val result = mutableListOf<LexiconCategory>()
    val pathToId = mutableMapOf<String, String>()

    fun ensurePath(parts: List<String>): String? {
        var path = ""
        var parentId: String? = null
        for (index in parts.indices) {
            val name = parts[index]
            path = if (path.isEmpty()) name else "$path/$name"
            val existingId = pathToId[path]
            if (existingId == null) {
                val original = originals.firstOrNull { it.title == name && it.parent == parentId }
                val id = original?.id
                    ?: ("c_" + path.hashCode().toString().replace("-", "n"))
                pathToId[path] = id
                result += LexiconCategory(id = id, title = name, parent = parentId)
                parentId = id
            } else {
                parentId = existingId
            }
        }
        return pathToId[path]
    }

    for (block in text.split("【")) {
        if (block.isBlank()) continue
        val close = block.indexOf('】')
        if (close < 0) continue
        val display = block.substring(0, close).trim()
        if (display.isEmpty()) continue
        val parts = display.split("/").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) continue
        val id = ensurePath(parts) ?: continue

        val body = block.substring(close + 1)
        val pieces = body.split("---")
        val prefixes = splitWords(pieces.getOrElse(0) { "" }, PREFIX_BLOCK)
        val suffixes = splitWords(pieces.getOrElse(1) { "" }, SUFFIX_BLOCK)

        val index = result.indexOfFirst { it.id == id }
        if (index >= 0) {
            result[index] = result[index].copy(prefixes = prefixes, suffixes = suffixes)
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