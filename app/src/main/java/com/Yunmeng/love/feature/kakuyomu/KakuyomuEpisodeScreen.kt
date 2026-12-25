package com.Yunmeng.love.feature.kakuyomu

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeContent
import com.Yunmeng.love.core.reader.ReaderPage
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.translate.TranslateSettings
import com.Yunmeng.love.feature.reader.EditorReaderPagedBody
import com.Yunmeng.love.feature.reader.rememberEditorReaderTextStyles


/**
 * 正文页：一话正文，与章节编辑器的阅读模式完全同源（样式、分页、翻页交互、页码位置一致）。
 *
 * 正文段落来自章节页 .widget-episodeBody，段落之间保留空行；注音标签已丢弃。
 * 非简体正文会自动翻译后替换原文，不弹面板；翻页翻到边界时切上一话/下一话。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuEpisodeScreen(
    workId: String,
    episodeId: String,
    initialTitle: String,
    onBack: () -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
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
    val title = when (val current = state) {
        is KakuyomuEpisodeUiState.Success -> current.content.title.ifBlank { initialTitle }
        else -> initialTitle
    }
    // 与章节编辑器的阅读模式一致：进入默认显示顶栏，点正文中部切换。
    var chromeVisible by remember { mutableStateOf(true) }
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
                                episodeId = episodeId,
                                workId = workId,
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
                    )
                }
            }
        }
    }
}

/**
 * 轻小说正文阅读：与章节编辑器的阅读模式完全同源，正文样式、分页、翻页交互、页码位置取同一套，
 * 非简体正文自动翻译后直接替换原文，不弹任何面板。
 */
@Composable
private fun EpisodeReaderBody(
    content: KakuyomuEpisodeContent,
    episodeId: String,
    workId: String,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    onTapBody: () -> Unit,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    // 正文排版完全取写作台章节编辑器的偏好，轻小说阅读不再有自己的排版口径。
    val editorStyle by application.container.editorPreferences.style
        .collectAsStateWithLifecycle(initialValue = EditorStyle())
    val displayText = rememberAutoTranslatedText(episodeId = episodeId, content = content)
    val readerStyles = rememberEditorReaderTextStyles(chapterText = displayText, style = editorStyle)
    var pages by remember(displayText) { mutableStateOf<List<ReaderPage>>(emptyList()) }
    var pageIndex by remember(displayText) { mutableIntStateOf(0) }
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

/**
 * 非简体正文自动翻译：正文不是简体中文且翻译接口已配置时请求一次，译文直接替换原文；
 * 简体正文、未配置接口或翻译失败都原样返回原文，不打扰阅读。
 */
@Composable
private fun rememberAutoTranslatedText(
    episodeId: String,
    content: KakuyomuEpisodeContent,
): String {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val settings by application.container.translatePreferences.settings
        .collectAsStateWithLifecycle(initialValue = TranslateSettings())
    var translated by remember(episodeId) { mutableStateOf(AutoTranslate.cached(episodeId)) }
    LaunchedEffect(episodeId, settings) {
        if (translated != null) return@LaunchedEffect
        if (!settings.configured) return@LaunchedEffect
        val source = content.text
        if (source.isBlank() || !AutoTranslate.needsTranslation(source)) return@LaunchedEffect
        AutoTranslate.translate(
            client = application.container.translateClient,
            settings = settings,
            source = source,
        ).getOrNull()?.let { text ->
            AutoTranslate.store(episodeId, text)
            translated = text
        }
    }
    return translated ?: content.text
}
