package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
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
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeComment
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeContent
import com.Yunmeng.love.core.reader.ReaderPage
import com.Yunmeng.love.feature.reader.EditorReaderPagedBody
import com.Yunmeng.love.feature.reader.rememberEditorReaderTextStyles
import com.Yunmeng.love.ui.ExpressiveMenuSheet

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
        factory = kakuyomuEpisodeViewModelFactory(
            workId = workId,
            episodeId = episodeId,
            store = (LocalContext.current.applicationContext as YunmengApplication).container.kakuyomuLocal,
        ),
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val initialPage by viewModel.initialPage.collectAsStateWithLifecycle()
    val content = (state as? KakuyomuEpisodeUiState.Success)?.content
    // 标题与整章正文在同一个请求里翻好，顶栏标题也用译文。
    val display = rememberEpisodeDisplay(
        workId = workId,
        episodeId = episodeId,
        title = content?.title.orEmpty(),
        source = content?.text.orEmpty(),
    )
    val title = display.title.ifBlank { initialTitle }
    // 与章节编辑器的阅读模式一致：进入默认显示顶栏，点正文中部切换。
    var chromeVisible by remember { mutableStateOf(true) }
    var commentsOpen by remember(episodeId) { mutableStateOf(false) }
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
                                CircularProgressIndicator()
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
                                text = display.text,
                                initialPage = initialPage,
                                onPageChanged = viewModel::savePage,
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
                            .pointerInput(Unit) { detectTapGestures { } },
                        onBack = onBack,
                        actions = {
                            IconButton(
                                onClick = { commentsOpen = true },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = stringResource(R.string.kakuyomu_comments_open),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
                    )
                }
            }
        }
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
 * 轻小说正文阅读：与章节编辑器的阅读模式完全同源，正文样式、分页、翻页交互、页码位置取同一套，
 * 非简体正文自动翻译后直接替换原文，不弹任何面板；页码变化写回进度，下次进来接着看。
 */
@Composable
private fun EpisodeReaderBody(
    content: KakuyomuEpisodeContent,
    workId: String,
    text: String,
    initialPage: Int,
    onPageChanged: (Int) -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    onTapBody: () -> Unit,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    // 正文排版完全取写作台章节编辑器的偏好，轻小说阅读不再有自己的排版口径。
    val editorStyle by application.container.editorPreferences.style
        .collectAsStateWithLifecycle(initialValue = EditorStyle())
    val readerStyles = rememberEditorReaderTextStyles(chapterText = text, style = editorStyle)
    var pages by remember(text) { mutableStateOf<List<ReaderPage>>(emptyList()) }
    var pageIndex by remember(text) { mutableIntStateOf(0) }
    var restored by remember(text) { mutableStateOf(false) }
    // 分页完成后回到上次读到的那一页；译文替换原文后重新分页时只做越界收敛，不再跳回。
    LaunchedEffect(pages, initialPage) {
        if (pages.isEmpty()) return@LaunchedEffect
        val safe = pageIndex.coerceIn(0, pages.lastIndex)
        if (!restored) {
            pageIndex = initialPage.coerceIn(0, pages.lastIndex)
            restored = true
        } else if (safe != pageIndex) {
            pageIndex = safe
        }
    }
    LaunchedEffect(pageIndex, restored) {
        if (restored) onPageChanged(pageIndex)
    }
    EditorReaderPagedBody(
        styledChapter = readerStyles.styledChapter,
        bodyStyle = readerStyles.bodyStyle,
        style = editorStyle,
        lineRuleColor = readerStyles.lineRuleColor,
        pageIndex = pageIndex,
        emptyText = stringResource(R.string.reader_chapter_empty),
        onPaginated = { paginated -> pages = paginated },
        onRequestPage = { delta ->
            val target = pageIndex + delta
            val next = content.next
            val previous = content.previous
            when {
                target in pages.indices -> pageIndex = target
                delta > 0 && next != null -> onOpenEpisode(workId, next.id, next.title)
                delta < 0 && previous != null -> onOpenEpisode(workId, previous.id, previous.title)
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
