@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import com.Yunmeng.love.core.reader.ReaderPositionStore
import com.Yunmeng.love.core.translate.AutoTranslate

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
                            EpisodeLoadingView()
                        }

                        is KakuyomuEpisodeUiState.Failure -> {
                            EpisodeFailureView(
                                message = current.message,
                                onRetry = viewModel::load,
                            )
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
                // 顶栏浮在正文之上，点正文中部显隐，不占正文高度，与阅读页完全一致。
                EpisodeTopBarChrome(
                    visible = chromeVisible,
                    title = title,
                    onBack = onBack,
                    onOpenComments = { commentsOpen = true },
                    onOpenCatalog = { catalogOpen = true },
                )
            }
        }
    }
    // 阅读页目录与读者评论两个底部面板，宿主状态留在本函数。
    EpisodeCatalogSheet(
        expanded = catalogOpen,
        onDismiss = { catalogOpen = false },
        workId = workId,
        episodes = catalogEpisodes,
        currentId = episodeId,
        onOpen = { episode ->
            catalogOpen = false
            onOpenEpisode(workId, episode.id, AutoTranslate.episodeTitle(episode.id, episode.title))
        },
    )
    EpisodeCommentsSheet(
        expanded = commentsOpen,
        onDismiss = { commentsOpen = false },
        state = comments,
        translations = commentTranslations,
        onOpenAuthor = onOpenAuthor,
    )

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
