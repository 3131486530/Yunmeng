package com.Yunmeng.love.feature.workspace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.text.ChapterTitleRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 点开一部作品的中转页。
 *
 * 书架与写作台点击作品后不再进章节目录，而是落到这里：先找到作品第一章（缺失就现建一章），
 * 拿到章节 id 立刻换成编辑器的目的地，本页自己不留栈——返回键从编辑器直接回书架。
 * 页面上只留一个转圈，正常情况下不会被人看见。
 */
@Composable
fun NovelEntryScreen(
    novelId: Long,
    onEnterChapter: (novelId: Long, chapterId: Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    LaunchedEffect(novelId) {
        val chapterId = withContext(Dispatchers.IO) { ensureFirstChapter(application, novelId) }
        if (chapterId != null) {
            onEnterChapter(novelId, chapterId)
        } else {
            // 作品已被删除或建章失败：退回去，不把人留在空白页
            onBack()
        }
    }
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * 取作品首章；作品一章都没有时按统一的「第 N 章 」规则补一章第 1 章。
 *
 * 导入的旧作品、早期没有默认章的存量数据都会走到补章这一步，保证点开就能写。
 * 作品不存在或已进回收站时返回 null。
 */
private suspend fun ensureFirstChapter(application: YunmengApplication, novelId: Long): Long? {
    val container = application.container
    val novel = container.novelDao.findByIdIncludingDeleted(novelId) ?: return null
    if (novel.deletedAt != 0L) return null
    container.chapterDao.firstChapterMetaOf(novelId)?.let { return it.id }
    val now = System.currentTimeMillis()
    return runCatching {
        container.chapterDao.upsert(
            ChapterEntity(
                novelId = novelId,
                title = ChapterTitleRule.nextTitle(emptyList()),
                content = "",
                position = container.chapterDao.maxPosition(novelId) + 1,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }.getOrNull()
}