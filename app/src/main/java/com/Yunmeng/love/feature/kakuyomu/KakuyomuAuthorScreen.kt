@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R

/**
 * 作者作品页：作者信息在头部，作品按站点给定的最后更新倒序排列，滚到底再取下一页。
 *
 * currentWorkId 是进来之前正在看的那部作品，与旧版一致从列表里隐去，避免点回自己。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuAuthorScreen(
    screenName: String,
    initialName: String,
    currentWorkId: String,
    onBack: () -> Unit,
    onOpenWork: (workId: String, title: String) -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuAuthorViewModel = viewModel(
        key = screenName,
        factory = kakuyomuAuthorViewModelFactory(screenName = screenName),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = when (val current = state) {
        is KakuyomuAuthorUiState.Content -> current.author.displayName
        else -> initialName.ifBlank { screenName }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = title,
                onBack = onBack,
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when (val current = state) {
                    is KakuyomuAuthorUiState.Loading -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator()
                    }

                    is KakuyomuAuthorUiState.Failure -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = current.message.ifBlank { stringResource(R.string.kakuyomu_author_failed) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = viewModel::retry) {
                            Text(text = stringResource(R.string.kakuyomu_retry))
                        }
                    }

                    is KakuyomuAuthorUiState.Content -> AuthorContent(
                        author = current.author,
                        currentWorkId = currentWorkId,
                        loadingMore = current.loadingMore,
                        refreshing = current.refreshing,
                        onRefresh = { viewModel.load(silent = true) },
                        onLoadMore = viewModel::loadMore,
                        onOpenWork = onOpenWork,
                        onOpenPublication = onOpenPublication,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                    )
                }
            }
        }
    }
}