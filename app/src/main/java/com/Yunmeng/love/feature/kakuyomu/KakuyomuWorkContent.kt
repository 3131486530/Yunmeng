@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import com.Yunmeng.love.core.translate.AutoTranslate
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/** 作品详情页内容区：目录列表、作品头部与章节行。 */
/** 目录自动定位时目标话在视口里的纵向位置，与旧版 ensureVisible 的 0.2 对齐 */
private const val RESUME_ALIGN_RATIO = 0.2f
@Composable
internal fun KakuyomuWorkContent(
    detail: KakuyomuWorkDetail,
    initialRank: Int,
    progress: KakuyomuProgress?,
    publications: List<KakuyomuPublication>,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
    onOpenAuthor: (screenName: String, authorName: String) -> Unit,
    onOpenTag: (tag: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var descending by remember(detail.id) { mutableStateOf(false) }
    var catalogQuery by remember(detail.id) { mutableStateOf("") }
    var unreadOnly by remember(detail.id) { mutableStateOf(false) }
    val readUntil = computeReadUntil(detail = detail, progress = progress)
    val resumeIndex = computeResumeIndex(detail = detail, progress = progress)
    val hits = remember(detail, catalogQuery, unreadOnly, readUntil) {
        computeCatalogHits(
            detail = detail,
            query = catalogQuery,
            unreadOnly = unreadOnly,
            readUntil = readUntil,
        )
    }
    val rows = remember(detail, descending, hits) {
        buildCatalog(detail = detail, descending = descending, hits = hits)
    }
    val listState = rememberLazyListState()
    // 目录里的卷名与话标题、加上头部作者名，一批送翻，不额外多花额度
    val firstVisibleRow = rememberListFirstVisibleIndex(listState)
    // 头部标题、宣传语、作者名与这一屏的目录话标题合成同一批，一次请求翻完，不再各自发
    // 头部标题、宣传语排在这批最前面并单独先发：顶栏和头部大标题就是它们，
    // 和目录话标题一起排队时，一屏几十条翻下来最该先翻的这两条反而最后才轮到
    val headTexts = remember(detail) { workHeadTexts(detail) }
    CardTextTranslator(
        items = remember(detail, rows, firstVisibleRow, headTexts) {
            headTexts + workAuthorTexts(detail) + chapterTexts(detail.id, rows, firstVisibleRow)
        },
        priorityCount = headTexts.size,
    )
    // 简介是一整段正文，跟短文本分开排队，翻好后头部自己换字
    BodyTextTranslator(items = remember(detail) { workIntroTexts(detail) })
    // 进页面后只自动定位一次；筛选状态下不滚动，此时用户找的是标题而不是上次读到哪
    var resumeScrollDone by remember(detail.id) { mutableStateOf(false) }
    val latestRows by rememberUpdatedState(rows)
    LaunchedEffect(detail.id, resumeIndex, catalogQuery) {
        if (resumeScrollDone) return@LaunchedEffect
        if (resumeIndex <= 0) return@LaunchedEffect
        val target = resumeIndex
        if (catalogQuery.isNotBlank()) return@LaunchedEffect
        val rowIndex = latestRows.indexOfFirst { row ->
            row is CatalogRow.Episode && row.index == target
        }
        if (rowIndex < 0) return@LaunchedEffect
        // 等目录首帧量出视口高度，再把目标话放到视口上部
        val viewport = snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
        resumeScrollDone = true
        listState.scrollToItem(
            index = rowIndex + 1,
            scrollOffset = -(viewport * RESUME_ALIGN_RATIO).roundToInt(),
        )
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 32.dp),
        cacheWindow = LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp),
    ) {
        item(key = "header") {
            WorkHeader(
                detail = detail,
                initialRank = initialRank,
                progress = progress,
                descending = descending,
                resumeIndex = resumeIndex,
                catalogQuery = catalogQuery,
                onQueryChange = { catalogQuery = it },
                unreadOnly = unreadOnly,
                onToggleUnreadOnly = { unreadOnly = !unreadOnly },
                hits = hits,
                onToggleOrder = { descending = !descending },
                onOpenEpisode = onOpenEpisode,
                publications = publications,
                onOpenPublication = onOpenPublication,
                onOpenAuthor = onOpenAuthor,
                onOpenTag = onOpenTag,
            )
        }
        items(items = rows, key = { row -> row.key }) { row ->
            when (row) {
                is CatalogRow.Chapter -> ChapterHeader(
                    title = rememberCardText(chapterTitleKey(detail.id, row.title), row.title),
                )
                is CatalogRow.Episode -> EpisodeRow(
                    workId = detail.id,
                    episode = row.episode,
                    read = row.index in 0 until readUntil,
                    resume = progress != null && row.episode.id == progress.episodeId,
                    onClick = {
                        onOpenEpisode(
                            detail.id,
                            row.episode.id,
                            AutoTranslate.episodeTitle(row.episode.id, row.episode.title),
                        )
                    },
                )
            }
        }
    }
}
