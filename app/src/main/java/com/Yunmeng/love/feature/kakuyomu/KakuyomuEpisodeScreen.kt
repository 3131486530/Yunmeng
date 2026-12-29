@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeComment
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeContent
import com.Yunmeng.love.core.reader.ReaderEntryIntent
import com.Yunmeng.love.core.reader.ReaderPage
import com.Yunmeng.love.core.reader.ReaderPositionStore
import com.Yunmeng.love.core.reader.ReadingEntry
import com.Yunmeng.love.core.reader.ReadingSession
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.feature.editor.EditorIconButton
import com.Yunmeng.love.feature.reader.EditorReaderPagedBody
import com.Yunmeng.love.feature.reader.consumeReaderOverlayTouches
import com.Yunmeng.love.feature.reader.rememberEditorReaderTextStyles
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState

/**
 * 正文页：一话正文，与章节编辑器的阅读模式完全同源（样式、分页、翻页交互、页码位置一致）。
 *
 * 正文段落来自章节页 .widget-episodeBody，段落之间保留空行；注音标签已丢弃。
 * 非简体正文会自动翻译后替换原文，不弹面板；翻页翻到边界时切上一话/下一话。
 * 再次打开同一话回到上次那一页；顶栏评论区可以看本话读者评论，读者名字可点击进主页。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuEpisodeScreen(
    workId: String,
    episodeId: String,
    initialTitle: String,
    onBack: () -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    onOpenAuthor: (screenName: String, authorName: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: KakuyomuEpisodeViewModel = viewModel(
        key = "$workId/$episodeId",
        factory = kakuyomuEpisodeViewModelFactory(
            workId = workId,
            episodeId = episodeId,
            store = (LocalContext.current.applicationContext as YunmengApplication).container.kakuyomuLocal,
        ),
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val content = (state as? KakuyomuEpisodeUiState.Success)?.content
    // 标题与整章正文在同一个请求里翻好，顶栏标题也用译文。
    val display = rememberEpisodeDisplay(
        workId = workId,
        episodeId = episodeId,
        title = content?.title.orEmpty(),
        source = content?.text.orEmpty(),
    )
    val title = display.title.ifBlank { initialTitle }
    // 正文一到手就先记一次「读到这一话」：跨话回翻再次进入这一话时 ViewModel 被 Activity 复用，
    // init 不再执行，只在分页结算时记的话，分页还没跑完就返回仍会漏记，继续阅读留在原来那一话。
    val context = LocalContext.current
    LaunchedEffect(workId, episodeId, content != null) {
        if (content != null) {
            // 这一话还没有阅读位置时从第一页起算。
            viewModel.onPageTurned(ReaderPositionStore.read(context, workId, episodeId) ?: 0)
        }
    }
    // 进入阅读即沉浸：顶栏默认隐藏，点正文中部才唤出；换话重新回到隐藏。
    var chromeVisible by rememberSaveable(episodeId) { mutableStateOf(false) }
    var commentsOpen by remember(episodeId) { mutableStateOf(false) }
    var catalogOpen by remember(episodeId) { mutableStateOf(false) }
    val catalogEpisodes = rememberEpisodeCatalog(workId = workId, enabled = catalogOpen)
    val comments = rememberEpisodeComments(workId = workId, episodeId = episodeId, enabled = commentsOpen)
    // 评论随整章一起翻好，面板里直接显示译文。
    val commentTranslations = rememberCommentTranslations(episodeId = episodeId)
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier.fillMaxSize(),
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    when (val current = state) {
                        is KakuyomuEpisodeUiState.Loading -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                LoadingIndicator()
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.kakuyomu_episode_loading),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        is KakuyomuEpisodeUiState.Failure -> {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(64.dp),
                                    tint = MaterialTheme.colorScheme.outline,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.kakuyomu_episode_failed),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = current.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(24.dp))
                                Button(onClick = viewModel::load) {
                                    Text(stringResource(R.string.kakuyomu_retry))
                                }
                            }
                        }

                        is KakuyomuEpisodeUiState.Success -> {
                            EpisodeReaderBody(
                                content = current.content,
                                workId = workId,
                                episodeId = episodeId,
                                text = display.text,
                                onPageTurned = viewModel::onPageTurned,
                                onOpenEpisode = onOpenEpisode,
                                onTapBody = { chromeVisible = !chromeVisible },
                            )
                        }
                    }
                }
                // 顶栏浮在正文之上，点正文中部显隐，不占正文高度，与阅读页完全一致。
                if (chromeVisible) {
                    KakuyomuCompactTopBar(
                        title = title.ifBlank { stringResource(R.string.kakuyomu_episode_title) },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .consumeReaderOverlayTouches(),
                        onBack = onBack,
                        actions = {
                            // 图标按钮统一走 EditorIconButton：短按执行，长按显示图标名。
                            EditorIconButton(
                                icon = Icons.Outlined.ChatBubbleOutline,
                                label = stringResource(R.string.kakuyomu_comments_open),
                                onClick = { commentsOpen = true },
                                buttonSize = 34.dp,
                            )
                            EditorIconButton(
                                icon = Icons.Outlined.FormatListBulleted,
                                label = stringResource(R.string.kakuyomu_catalog),
                                onClick = { catalogOpen = true },
                                buttonSize = 34.dp,
                            )
                        },
                    )
                }
            }
        }
    }
    // 阅读页目录：底部面板，点一行跳到那一话，当前话高亮并自动滚到眼前。
    ExpressiveMenuSheet(
        expanded = catalogOpen,
        onDismissRequest = { catalogOpen = false },
        title = stringResource(R.string.kakuyomu_catalog),
    ) {
        CatalogContent(
            episodes = catalogEpisodes,
            currentId = episodeId,
            onOpen = { episode ->
                catalogOpen = false
                onOpenEpisode(workId, episode.id, AutoTranslate.episodeTitle(episode.id, episode.title))
            },
        )
    }
    // 本话读者评论：底部面板，读者名字点一下进作者主页。
    ExpressiveMenuSheet(
        expanded = commentsOpen,
        onDismissRequest = { commentsOpen = false },
        title = stringResource(R.string.kakuyomu_comments_title),
    ) {
        CommentsContent(
            state = comments,
            translations = commentTranslations,
            onOpenAuthor = onOpenAuthor,
        )
    }
    // 当前话翻译有结论后，提前把下一话整章翻好；翻到下一话时它再预翻译它自己的下一话。
    PrefetchNextEpisode(
        workId = workId,
        next = content?.next,
        enabled = display.settled,
    )
}

/** 整部作品的目录：面板第一次打开时拉一次，拉不到就给空列表。 */
@Composable
private fun rememberEpisodeCatalog(workId: String, enabled: Boolean): List<KakuyomuEpisode> {
    var episodes by remember(workId) { mutableStateOf<List<KakuyomuEpisode>>(emptyList()) }
    LaunchedEffect(workId, enabled) {
        if (!enabled || episodes.isNotEmpty()) return@LaunchedEffect
        val loaded = runCatching { KakuyomuClient.fetchAllEpisodes(workId) }.getOrDefault(emptyList())
        if (loaded.isNotEmpty()) episodes = loaded
    }
    return episodes
}

/** 目录面板内容：当前话高亮，打开时把当前话滚到眼前。 */
@Composable
private fun CatalogContent(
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
                        text = AutoTranslate.episodeTitle(episode.id, episode.title),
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

/** 评论区内容：加载中、失败、空评论与评论列表四种状态。 */
@Composable
private fun CommentsContent(
    state: KakuyomuCommentsState,
    translations: Map<String, String>,
    onOpenAuthor: (screenName: String, authorName: String) -> Unit,
) {
    when (state) {
        is KakuyomuCommentsState.Loading -> {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
            }
        }

        is KakuyomuCommentsState.Failure -> {
            Text(
                text = state.message.ifBlank { stringResource(R.string.kakuyomu_comments_failed) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            )
        }

        is KakuyomuCommentsState.Success -> {
            if (state.comments.isEmpty()) {
                Text(
                    text = stringResource(R.string.kakuyomu_comments_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    state.comments.forEach { comment ->
                        CommentRow(
                            comment = comment,
                            translatedText = translations[comment.text.trim()],
                            translatedReply = comment.reply?.text?.trim()?.let { translations[it] },
                            onOpenAuthor = onOpenAuthor,
                        )
                    }
                }
            }
        }
    }
}

/** 一条读者评论：读者名字（可点击）、日期、正文，作者回复跟在同一块里。 */
@Composable
private fun CommentRow(
    comment: KakuyomuEpisodeComment,
    translatedText: String?,
    translatedReply: String?,
    onOpenAuthor: (screenName: String, authorName: String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = comment.authorName,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clickable(enabled = comment.authorScreenName.isNotBlank()) {
                        onOpenAuthor(comment.authorScreenName, comment.authorName)
                    },
            )
            if (comment.dateText.isNotBlank()) {
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = comment.dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (comment.text.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = translatedText ?: comment.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        val reply = comment.reply
        if (reply != null && reply.text.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(modifier = Modifier.fillMaxWidth().padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = reply.authorName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable(enabled = reply.authorScreenName.isNotBlank()) {
                                onOpenAuthor(reply.authorScreenName, reply.authorName)
                            },
                    )
                    if (reply.dateText.isNotBlank()) {
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = reply.dateText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = translatedReply ?: reply.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * 轻小说正文阅读：与章节编辑器的阅读模式完全同源，正文样式、分页、翻页交互、页码位置都取同一套，
 * 非简体正文自动翻译后直接替换原文，不弹任何面板。
 *
 * 阅读位置只有一条链路：
 * 1. 进入这一话时同步从 [ReaderPositionStore] 读到上次页码，不依赖任何异步初值；
 * 2. 分页结果一到，[ReadingSession] 结算一次，直接定位到上次页码；
 * 3. 用户真的翻页时才写回，先写内存立即生效，apply() 不阻塞渲染线程。
 *
 * 因此不存在「先定位到 0 再被覆盖」的时序，也没有末页占位推断与 ViewModel 复用带来的过期初值。
 */
@Composable
private fun EpisodeReaderBody(
    content: KakuyomuEpisodeContent,
    workId: String,
    episodeId: String,
    text: String,
    onPageTurned: (Int) -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    onTapBody: () -> Unit,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val context = LocalContext.current
    // 正文排版完全取写作台章节编辑器的偏好，轻小说阅读不再有自己的排版口径。
    val editorStyle by application.container.editorPreferences.style
        .collectAsStateWithLifecycle(initialValue = EditorStyle())
    val readerStyles = rememberEditorReaderTextStyles(chapterText = text, style = editorStyle)
    // 会话按话创建、不按正文创建：原文换成译文只是重排，不能连阅读位置一起换掉。
    val session = remember(workId, episodeId) {
        // 换话是换路由、换新的阅读页实例，续读意图按话 id 暂存一次再取走：
        // 从上一话末页翻过来就从第一页开始，从下一话第一页翻回去就停在末页；
        // 没有意图（自己点开这一话、从目录进入）才按这一话记住的页码进入。
        val intent = ReaderEntryIntent.consume(episodeId)
        ReadingSession(
            workId = workId,
            contentId = episodeId,
            restoredPage = if (intent == ReadingEntry.Restore) {
                ReaderPositionStore.read(context, workId, episodeId)
            } else {
                null
            },
            entryIntent = intent,
        )
    }
    EditorReaderPagedBody(
        styledChapter = readerStyles.styledChapter,
        bodyStyle = readerStyles.bodyStyle,
        style = editorStyle,
        lineRuleColor = readerStyles.lineRuleColor,
        pageIndex = session.pageIndex,
        emptyText = stringResource(R.string.reader_chapter_empty),
        onPaginated = { paginated ->
            session.onPaginated(episodeId, paginated)
            if (session.pages.isNotEmpty()) {
                // 结算出来的这一页就是屏幕上正在显示的那一页，直接记下来。
                // 以前只有「用户翻页成功」才写盘，跨话翻到上一话后停在末页而不翻，这一话就被当成没读过，
                // 返回后再进来还是原来那一话，要再翻一次才记上。
                val settled = session.pageIndex
                if (ReaderPositionStore.read(context, workId, episodeId) != settled) {
                    ReaderPositionStore.save(context, workId, episodeId, settled)
                }
                // 结算页就是屏幕上显示的那一页，无论阅读位置有没有变化都要对账一次进度：
                // 位置存储早就记着这一话的页码时，如果跟着跳过回调，跨话回到这一话就不会被记成
                // 「读到这一话」，继续阅读于是仍进原来那一话。
                onPageTurned(settled)
            }
        },
        onRequestPage = { delta ->
            // 分页没就绪时不能当成翻到边界，否则一进页面就被带去下一话。
            if (session.pages.isNotEmpty()) {
                val target = session.turn(delta)
                if (target != null) {
                    ReaderPositionStore.save(context, workId, episodeId, target)
                    onPageTurned(target)
                } else {
                    val next = content.next
                    val previous = content.previous
                    when {
                        delta > 0 && next != null -> {
                            // 连续阅读从末页翻到下一话：下一话从第一页开始，不接着这一话记着的页码
                            ReaderEntryIntent.request(next.id, ReadingEntry.FirstPage)
                            onOpenEpisode(workId, next.id, next.title)
                        }
                        delta < 0 && previous != null -> {
                            // 连续阅读从第一页翻回上一话：上一话停在末页
                            ReaderEntryIntent.request(previous.id, ReadingEntry.LastPage)
                            onOpenEpisode(workId, previous.id, previous.title)
                        }
                    }
                }
            }
        },
        onTapBody = onTapBody,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = editorStyle.horizontalPaddingDp.dp,
        // 上下留白、页码位置与阅读页完全一致，底部留白同样不取章节编辑器的。
        verticalPadding = 16.dp,
        footerHeight = 26.dp,
        bottomPadding = 0.dp,
        footer = { index, count ->
            Row(
                modifier = Modifier.fillMaxWidth().height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = stringResource(
                        R.string.reader_page_position,
                        index + 1,
                        count.coerceAtLeast(1),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}
