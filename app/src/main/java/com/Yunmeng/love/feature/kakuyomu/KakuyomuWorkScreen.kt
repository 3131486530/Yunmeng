@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import com.Yunmeng.love.core.kakuyomu.formatKakuyomuDate
import com.Yunmeng.love.core.kakuyomu.kakuyomuTagTextOf
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuWorkScreen(
    workId: String,
    initialTitle: String,
    initialRank: Int,
    onBack: () -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
    onOpenAuthor: (screenName: String, authorName: String) -> Unit,
    onOpenTag: (tag: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: KakuyomuWorkViewModel = viewModel(
        key = workId,
        factory = kakuyomuWorkViewModelFactory(workId = workId, store = application.container.kakuyomuLocal),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val favorite by viewModel.favorite.collectAsStateWithLifecycle()
    val publications by viewModel.publications.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    // 从阅读页回到作品页时，进度是在阅读页里写进去的，必须重读本地才能把「开始阅读」换成「继续阅读」。
    // Navigation 3 的场景生命周期在转场结束时会回到 RESUMED，被盖住的作品页会被移出组合，
    // 因此这里不做「首次跳过」：每次 RESUMED 都重读一次，读者路径上多读一次本地进度没有成本。
    DisposableEffect(viewModel, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshLocal()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val favoritedHint = stringResource(R.string.kakuyomu_favorited_hint)
    val unfavoritedHint = stringResource(R.string.kakuyomu_unfavorited_hint)
    val undoLabel = stringResource(R.string.kakuyomu_undo)
    // 作品页只在这里翻译一次：标题、宣传语、简介一个请求翻完，正文区与顶栏都用译文。
    val detailOfHeader = (state as? KakuyomuWorkUiState.Content)?.detail
    val detailTitle = detailOfHeader?.title.orEmpty()
    val translatedHeader = rememberWorkHeaderDisplay(
        workId = workId,
        title = detailTitle,
        catchphrase = detailOfHeader?.catchphrase.orEmpty(),
        introduction = detailOfHeader?.introduction.orEmpty(),
    )
    // 顶栏标题：详情标题翻好了就用译文；还没翻好就先用列表页传进来的那个名字。
    // 以前这里只要详情加载完就把 initialTitle 换掉，翻译没跟上时顶栏会从榜单上的中文名
    // 掉回日文原文，等半天才换回来，看起来就是「点进去标题还是原文」。
    val headerTranslatedTitle = translatedHeader?.title.orEmpty()
    val headerTitle = when {
        headerTranslatedTitle.isNotBlank() && headerTranslatedTitle != detailTitle -> headerTranslatedTitle
        initialTitle.isNotBlank() -> initialTitle
        else -> headerTranslatedTitle
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val result = snackbarHostState.showSnackbar(
                message = if (event.favorited) favoritedHint else unfavoritedHint,
                actionLabel = if (event.favorited) null else undoLabel,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoFavoriteRemoval()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = headerTitle.ifBlank { stringResource(R.string.kakuyomu_work_title) },
                onBack = onBack,
                actions = {
                        if (state is KakuyomuWorkUiState.Content) {
                            IconButton(onClick = viewModel::toggleFavorite) {
                                Icon(
                                    imageVector = if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = stringResource(
                                        if (favorite) R.string.kakuyomu_unfavorite else R.string.kakuyomu_favorite,
                                    ),
                modifier = Modifier.size(22.dp),
                                    tint = if (favorite) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                },
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when (val current = state) {
                    is KakuyomuWorkUiState.Loading -> LoadingState(modifier = Modifier.padding(padding))
                    is KakuyomuWorkUiState.Failure -> FailureState(
                        message = current.message.ifBlank { stringResource(R.string.kakuyomu_work_failed) },
                        onRetry = viewModel::load,
                        modifier = Modifier.padding(padding),
                    )
                    is KakuyomuWorkUiState.Content -> KakuyomuWorkContent(
                        detail = current.detail.withHeader(translatedHeader),
                        initialRank = initialRank,
                        progress = progress,
                        publications = publications,
                        onOpenEpisode = onOpenEpisode,
                        onOpenPublication = onOpenPublication,
                        onOpenAuthor = onOpenAuthor,
                        onOpenTag = onOpenTag,
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator()
    }
}

@Composable
private fun FailureState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(onClick = onRetry) {
            Text(text = stringResource(R.string.kakuyomu_retry))
        }
    }
}
