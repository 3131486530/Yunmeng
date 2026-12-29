@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuWork
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi


/**
 * 轻小说首页：对齐旧版 KakuyomuPage 的层次。
 *
 * 标题、收藏入口、搜索框、最近搜索与筛选条都固定在顶部，只有作品列表滚动；
 * 关键词为空看榜单，有关键词看搜索结果，筛选项按模式切换成排序或题材周期篇幅。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuScreen(
    modifier: Modifier = Modifier,
    onOpenWork: (KakuyomuWork) -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    onOpenPublications: () -> Unit = {},
    onOpenContests: () -> Unit = {},
    onOpenUserEvents: () -> Unit = {},
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: KakuyomuViewModel = viewModel(
        factory = kakuyomuViewModelFactory(store = application.container.kakuyomuLocal),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshReadIds()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 输入框内容与已生效关键词分开：敲字时筛选条立刻切模式，回车才真正搜
    var draft by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.keyword) { draft = state.keyword }
    val searching = draft.trim().isNotEmpty()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.kakuyomu_title),
                actions = {
                    FilterBar(
                        searching = searching,
                        genre = state.genre,
                        period = state.period,
                        length = state.length,
                        order = state.order,
                        hideRead = state.hideRead,
                        onGenre = viewModel::setGenre,
                        onPeriod = viewModel::setPeriod,
                        onLength = viewModel::setLength,
                        onOrder = viewModel::setOrder,
                        onToggleHideRead = { viewModel.toggleHideRead() },
                    )
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 8.dp),
                ) {
                    EntryShortcutRow(
                        favoriteCount = state.favorites.size,
                        onOpenPublications = onOpenPublications,
                        onOpenContests = onOpenContests,
                        onOpenUserEvents = onOpenUserEvents,
                        onOpenFavorites = onOpenFavorites,
                    )
                    Spacer(Modifier.height(10.dp))
                    KakuyomuSearchField(
                        value = draft,
                        onValueChange = { draft = it },
                        onSubmit = { viewModel.submitSearch(draft) },
                        onClear = {
                            draft = ""
                            viewModel.clearSearch()
                        },
                    )
                    if (draft.isEmpty() && state.history.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        SearchHistoryRow(
                            history = state.history,
                            onPick = { keyword ->
                                draft = keyword
                                viewModel.submitSearch(keyword)
                            },
                            onClear = { viewModel.clearHistory() },
                        )
                    }
                }
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                FeedBody(
                    state = state,
                    onRefresh = { viewModel.refresh() },
                    onOpenWork = onOpenWork,
                )
            }
        }
    }
}
