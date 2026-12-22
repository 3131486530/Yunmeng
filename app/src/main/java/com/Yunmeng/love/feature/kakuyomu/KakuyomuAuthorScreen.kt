package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuAuthor
import com.Yunmeng.love.core.kakuyomu.KakuyomuAuthorWork
import com.Yunmeng.love.core.kakuyomu.formatKakuyomuDate

/**
 * 作者主页：展示作者信息与按最后更新倒序的公开作品，点作品进作品详情。
 *
 * [initialName] 是上一页已知的作者显示名，加载期先顶上，避免顶栏空一截。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuAuthorScreen(
    screenName: String,
    initialName: String,
    onBack: () -> Unit,
    onOpenWork: (workId: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuAuthorViewModel = viewModel(
        factory = kakuyomuAuthorViewModelFactory(screenName = screenName),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = when (val current = state) {
        is KakuyomuAuthorUiState.Content -> current.author.displayName
        else -> initialName.ifBlank { screenName }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.kakuyomu_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        when (val current = state) {
            is KakuyomuAuthorUiState.Loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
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
                Button(onClick = viewModel::load) {
                    Text(text = stringResource(R.string.kakuyomu_retry))
                }
            }

            is KakuyomuAuthorUiState.Content -> AuthorContent(
                author = current.author,
                onOpenWork = onOpenWork,
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun AuthorContent(
    author: KakuyomuAuthor,
    onOpenWork: (workId: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize()) {
        item(key = "author-header") {
            AuthorHeader(author = author)
            HorizontalDivider()
        }
        if (author.works.isEmpty()) {
            item(key = "author-empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 48.dp),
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
            items(items = author.works, key = { work -> work.id }) { work ->
                AuthorWorkRow(work = work, onOpen = { onOpenWork(work.id, work.title) })
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun AuthorHeader(author: KakuyomuAuthor) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(
            text = author.displayName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (author.screenName.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "@${author.screenName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        val summary = buildList {
            add(stringResource(R.string.kakuyomu_author_works_count, author.totalWorks))
            if (author.totalWorks > author.works.size) {
                add(stringResource(R.string.kakuyomu_author_works_hint, author.works.size))
            }
        }
        Text(
            text = summary.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (author.profile.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = author.profile,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun AuthorWorkRow(
    work: KakuyomuAuthorWork,
    onOpen: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = work.title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        val meta = buildList {
            if (work.serialStatusLabel.isNotBlank()) add(work.serialStatusLabel)
            if (work.episodeCount > 0) add(stringResource(R.string.kakuyomu_episode_count, work.episodeCount))
            if (work.characterCount > 0) add(stringResource(R.string.kakuyomu_char_count, work.characterCount))
        }
        if (meta.isNotEmpty()) {
            Text(
                text = meta.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val updated = formatKakuyomuDate(work.updatedAt)
        if (updated.isNotBlank()) {
            Text(
                text = stringResource(R.string.kakuyomu_recent_update, updated),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (work.catchphrase.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = work.catchphrase,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}