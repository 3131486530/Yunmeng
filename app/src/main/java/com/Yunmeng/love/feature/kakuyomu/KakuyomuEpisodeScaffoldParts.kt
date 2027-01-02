@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisode
import com.Yunmeng.love.feature.editor.EditorIconButton
import com.Yunmeng.love.feature.reader.consumeReaderOverlayTouches
import com.Yunmeng.love.ui.ExpressiveMenuSheet

/**
 * 正文页的骨架分块：加载/失败占位、浮在正文之上的紧凑顶栏、目录与评论两个底部面板。
 *
 * 全部为无状态 Composable，状态与副作用由 [KakuyomuEpisodeScreen] 持有，通过参数回调下发。
 */

@Composable
internal fun EpisodeLoadingView() {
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

@Composable
internal fun EpisodeFailureView(message: String, onRetry: () -> Unit) {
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
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onRetry) {
                Text(stringResource(R.string.kakuyomu_retry))
            }
        }
}

@Composable
internal fun BoxScope.EpisodeTopBarChrome(
    visible: Boolean,
    title: String,
    onBack: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenCatalog: () -> Unit,
) {
        if (visible) {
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
                        onClick = onOpenComments,
                        buttonSize = COMPACT_TOP_BAR_ROW_HEIGHT,
                    )
                    EditorIconButton(
                        icon = Icons.Outlined.FormatListBulleted,
                        label = stringResource(R.string.kakuyomu_catalog),
                        onClick = onOpenCatalog,
                        buttonSize = COMPACT_TOP_BAR_ROW_HEIGHT,
                    )
                },
            )
        }
}

@Composable
internal fun EpisodeCatalogSheet(
    expanded: Boolean,
    onDismiss: () -> Unit,
    workId: String,
    episodes: List<KakuyomuEpisode>,
    currentId: String,
    onOpen: (KakuyomuEpisode) -> Unit,
) {
    ExpressiveMenuSheet(
        expanded = expanded,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.kakuyomu_catalog),
    ) {
        CatalogContent(
            workId = workId,
            episodes = episodes,
            currentId = currentId,
            onOpen = onOpen,
        )
    }
}

@Composable
internal fun EpisodeCommentsSheet(
    expanded: Boolean,
    onDismiss: () -> Unit,
    state: KakuyomuCommentsState,
    translations: Map<String, String>,
    onOpenAuthor: (screenName: String, authorName: String) -> Unit,
) {
    ExpressiveMenuSheet(
        expanded = expanded,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.kakuyomu_comments_title),
    ) {
        CommentsContent(
            state = state,
            translations = translations,
            onOpenAuthor = onOpenAuthor,
        )
    }
}
