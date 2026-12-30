package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import com.Yunmeng.love.core.kakuyomu.kakuyomuTagTextOf

private const val INTRO_FOLD_THRESHOLD = 600
private const val INTRO_FOLDED_LINES = 20
private const val INTRO_LINE_HEIGHT = 1.7f
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkHeader(
    detail: KakuyomuWorkDetail,
    initialRank: Int,
    progress: KakuyomuProgress?,
    descending: Boolean,
    resumeIndex: Int,
    catalogQuery: String,
    onQueryChange: (String) -> Unit,
    unreadOnly: Boolean,
    onToggleUnreadOnly: () -> Unit,
    hits: Set<Int>?,
    onToggleOrder: () -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    publications: List<KakuyomuPublication>,
    onOpenPublication: (slug: String, title: String) -> Unit,
    onOpenAuthor: (screenName: String, authorName: String) -> Unit,
    onOpenTag: (tag: String) -> Unit,
) {
    // 默认展开：介绍是挑作品的主要依据，一进来就折起来等于没有
    var introExpanded by remember(detail.id) { mutableStateOf(true) }
    val total = detail.episodes.size
    val readUntil = computeReadUntil(detail = detail, progress = progress)
    val hasProgress = progress != null
    // 筛选时计数换成命中数，让人知道还剩几条
    val catalogCountText = when {
        hits == null -> if (detail.chapters.size > 1) {
            stringResource(R.string.kakuyomu_catalog_count_multi, detail.chapters.size, total)
        } else {
            stringResource(R.string.kakuyomu_catalog_count_single, total)
        }
        catalogQuery.isBlank() -> stringResource(R.string.kakuyomu_catalog_hits_unread, hits.size, total)
        else -> stringResource(R.string.kakuyomu_catalog_hits_query, hits.size, total)
    }

    Column(modifier = Modifier.padding(bottom = 4.dp)) {
        WorkHeaderSummary(
            detail = detail,
            initialRank = initialRank,
            total = total,
            hasProgress = hasProgress,
            resumeIndex = resumeIndex,
            onOpenEpisode = onOpenEpisode,
            onOpenAuthor = onOpenAuthor,
        )
        if (detail.introduction.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            val headerDisplay = rememberWorkHeaderDisplay(
                detail.id,
                detail.title,
                detail.catchphrase,
                detail.introduction,
            )
            val introText = headerDisplay?.introduction?.ifBlank { detail.introduction }
                ?: detail.introduction
            val foldable = introText.length > INTRO_FOLD_THRESHOLD
            val folded = foldable && !introExpanded
            Text(
                text = introText,
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = MaterialTheme.typography.bodyMedium.fontSize * INTRO_LINE_HEIGHT,
                maxLines = if (folded) INTRO_FOLDED_LINES else Int.MAX_VALUE,
                overflow = if (folded) TextOverflow.Ellipsis else TextOverflow.Clip,
            )
            if (foldable) {
                TextButton(onClick = { introExpanded = !introExpanded }) {
                    Text(
                        text = stringResource(
                            if (introExpanded) R.string.kakuyomu_intro_collapse else R.string.kakuyomu_intro_expand,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        // 显示本地化文案，点击跳转用站点原文（标签页路径按原文拼接才能命中）
        val tagLabels = detail.tags
            .map { raw -> raw to kakuyomuTagTextOf(raw) }
            .filter { (_, label) -> label.isNotEmpty() }
        if (tagLabels.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tagLabels.forEach { (raw, label) ->
                    Surface(
                        onClick = { onOpenTag(raw) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
        if (publications.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            KakuyomuPublicationSection(
                publications = publications,
                onOpenPublication = { publication ->
                    onOpenPublication(publication.slug, publication.title)
                },
            )
        }
        WorkCatalogSection(
            total = total,
            readUntil = readUntil,
            hasProgress = hasProgress,
            descending = descending,
            catalogCountText = catalogCountText,
            catalogQuery = catalogQuery,
            onQueryChange = onQueryChange,
            unreadOnly = unreadOnly,
            onToggleUnreadOnly = onToggleUnreadOnly,
            onToggleOrder = onToggleOrder,
            hits = hits,
        )
        Spacer(modifier = Modifier.height(6.dp))
    }
}
