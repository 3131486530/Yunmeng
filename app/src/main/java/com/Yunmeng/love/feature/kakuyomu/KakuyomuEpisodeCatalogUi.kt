@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import com.Yunmeng.love.core.translate.AutoTranslate
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.runtime.remember

/** 目录面板内容：当前话高亮，打开时把当前话滚到眼前。 */
@Composable
internal fun CatalogContent(
    workId: String,
    episodes: List<KakuyomuEpisode>,
    currentId: String,
    onOpen: (KakuyomuEpisode) -> Unit,
) {
    // 译文落缓存后重新取标题，读一次版本号即可在重组时拿到最新译名。
    val titleRevision = AutoTranslate.revision.intValue
    val listState = rememberLazyListState()
    val currentIndex = episodes.indexOfFirst { it.id == currentId }
    LaunchedEffect(episodes, currentIndex) {
        if (currentIndex > 2) listState.scrollToItem(currentIndex - 2)
    }
    // 阅读页目录以前只读缓存，作品详细页翻过的能命中，没翻过的就一直是原文；
    // 这里把当前话前后这一屏的话标题按与详细页相同的键送一次批量请求，翻好即换字。
    val firstVisible = rememberListFirstVisibleIndex(listState)
    CardTextPrefetcher(
        items = remember(workId, episodes, currentIndex, firstVisible) {
            episodeCatalogTexts(workId, episodes, currentIndex, firstVisible)
        },
    )
    if (episodes.isEmpty()) {
        Text(
            text = stringResource(R.string.kakuyomu_episode_loading),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        )
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            state = listState,
            cacheWindow = LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp),
        ) {
            items(episodes, key = { "${it.id}#$titleRevision" }) { episode ->
                val selected = episode.id == currentId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(episode) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = AutoTranslate.episodeTitle(
                            episode.id,
                            rememberCardText(episodeRowTitleKey(workId, episode.id), episode.title),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
