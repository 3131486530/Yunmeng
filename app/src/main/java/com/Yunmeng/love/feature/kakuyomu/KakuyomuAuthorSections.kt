package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuAuthor
import com.Yunmeng.love.core.kakuyomu.KakuyomuAuthorWork
import com.Yunmeng.love.core.kakuyomu.formatKakuyomuDate
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.kakuyomu.kakuyomuSerialStatusTextOf
import androidx.compose.foundation.lazy.rememberLazyListState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AuthorContent(
    author: KakuyomuAuthor,
    currentWorkId: String,
    loadingMore: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenWork: (workId: String, title: String) -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleWorks = remember(author.works, currentWorkId) {
        if (currentWorkId.isBlank()) author.works else author.works.filterNot { it.id == currentWorkId }
    }
    val hiddenCurrent = visibleWorks.size < author.works.size

    val listState = rememberLazyListState()
    CardTextTranslator(authorCardTexts(author, rememberListFirstVisibleIndex(listState)))
    BodyTextTranslator(authorBodyTexts(author))

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = modifier,
    ) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            item(key = "author-header") {
                AuthorHeader(
                    author = author,
                    visibleCount = visibleWorks.size,
                    hiddenCurrent = hiddenCurrent,
                )
                HorizontalDivider()
            }
            if (visibleWorks.isEmpty()) {
                // 空态撑满一屏，列表仍可下拉刷新
                item(key = "author-empty") {
                    Box(
                        modifier = Modifier
                            .fillParentMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.kakuyomu_author_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(items = visibleWorks, key = { work -> work.id }) { work ->
                    AuthorWorkRow(
                        work = work,
                        onOpen = { onOpenWork(work.id, work.title) },
                        onOpenPublication = onOpenPublication,
                    )
                    HorizontalDivider()
                }
                item(key = "author-footer") {
                    AuthorFooter(
                        hasNextPage = author.hasNextPage,
                        loadingMore = loadingMore,
                        onLoadMore = onLoadMore,
                    )
                }
            }
        }
    }
}

/** 列表尾部：还有下一页就给按钮，正在取下一页就给转圈，到底了给一句说明。 */
@Composable
private fun AuthorFooter(
    hasNextPage: Boolean,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.kakuyomu_author_load_more),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            hasNextPage -> TextButton(onClick = onLoadMore) {
                Text(text = stringResource(R.string.kakuyomu_author_load_more))
            }

            else -> Text(
                text = stringResource(R.string.kakuyomu_author_no_more),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AuthorHeader(
    author: KakuyomuAuthor,
    visibleCount: Int,
    hiddenCurrent: Boolean,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(
            text = rememberCardText(authorDisplayNameKey(author.screenName), author.displayName),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "@${author.screenName}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        // 站点统计的总数、当前已载入多少、是否隐去了正在看的那一部
        val summary = buildList {
            add(stringResource(R.string.kakuyomu_author_total, maxOf(author.totalWorks, author.works.size)))
            add(stringResource(R.string.kakuyomu_author_loaded, visibleCount))
            if (hiddenCurrent) add(stringResource(R.string.kakuyomu_author_hidden_current))
        }
        Text(
            text = summary.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (author.profile.isNotBlank()) {
            val revision = AutoTranslate.revision.intValue
            val shownProfile = remember(author.screenName, author.profile, revision) {
                bodyTextOf(authorProfileKey(author.screenName), author.profile)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = shownProfile,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AuthorWorkRow(
    work: KakuyomuAuthorWork,
    onOpen: () -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = AutoTranslate.workTitle(
                work.id,
                rememberCardText(authorWorkTitleKey(work.id), work.title),
            ),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = buildList {
            if (work.serialStatusLabel.isNotBlank()) add(kakuyomuSerialStatusTextOf(work.serialStatusLabel))
            if (work.episodeCount > 0) add(stringResource(R.string.kakuyomu_episode_count, work.episodeCount))
            if (work.characterCount > 0) add(stringResource(R.string.kakuyomu_char_count, work.characterCount))
            val updated = formatKakuyomuDate(work.updatedAt)
            if (updated.isNotBlank()) add(stringResource(R.string.kakuyomu_recent_update, updated))
        }
        if (meta.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = meta.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (work.catchphrase.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = rememberCardText(authorWorkCatchphraseKey(work.id), work.catchphrase),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 已书籍化的作品给一个直接进书籍详情页的入口，与作品页里的书籍化区块同源
        if (work.hasPublication) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.kakuyomu_publications),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable {
                    onOpenPublication(work.publicationSlug, work.title)
                },
            )
        }
    }
}