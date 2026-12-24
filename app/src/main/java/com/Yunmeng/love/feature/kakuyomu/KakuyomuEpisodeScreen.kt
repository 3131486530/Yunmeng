package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode


/**
 * 正文页：一话纯文本正文，底部可切换上一话/下一话。
 *
 * 正文段落来自章节页 .widget-episodeBody，段落之间保留空行；注音标签已丢弃。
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
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier.fillMaxSize(),
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = title.ifBlank { stringResource(R.string.kakuyomu_episode_title) },
                onBack = onBack,
            )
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
                            val content = current.content
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 32.dp),
                            ) {
                                item {
                                    Text(
                                        text = content.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontSize = 17.sp,
                                        lineHeight = 30.sp,
                                    )
                                }
                                item {
                                    Spacer(modifier = Modifier.height(28.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        EpisodeSwitchButton(
                                            modifier = Modifier.weight(1f),
                                            label = stringResource(R.string.kakuyomu_prev_episode),
                                            leading = true,
                                            episode = content.previous,
                                            workId = workId,
                                            onOpenEpisode = onOpenEpisode,
                                        )
                                        EpisodeSwitchButton(
                                            modifier = Modifier.weight(1f),
                                            label = stringResource(R.string.kakuyomu_next_episode),
                                            leading = false,
                                            episode = content.next,
                                            workId = workId,
                                            onOpenEpisode = onOpenEpisode,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 上一话/下一话按钮：没有相邻话时禁用，不隐藏，保持两栏等宽。 */
@Composable
private fun EpisodeSwitchButton(
    modifier: Modifier,
    label: String,
    leading: Boolean,
    episode: KakuyomuEpisode?,
    workId: String,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
) {
    OutlinedButton(
        modifier = modifier,
        onClick = {
            if (episode != null) onOpenEpisode(workId, episode.id, episode.title)
        },
        enabled = episode != null,
    ) {
        if (leading) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.NavigateBefore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(text = label, maxLines = 1)
        if (!leading) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}