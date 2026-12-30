package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuWorkDetail
import com.Yunmeng.love.core.kakuyomu.formatKakuyomuDate
import com.Yunmeng.love.core.translate.AutoTranslate
import kotlinx.coroutines.flow.first

@Composable
internal fun WorkHeaderSummary(
    detail: KakuyomuWorkDetail,
    initialRank: Int,
    total: Int,
    hasProgress: Boolean,
    resumeIndex: Int,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    onOpenAuthor: (screenName: String, authorName: String) -> Unit,
) {
    val headerDisplay = rememberWorkHeaderDisplay(
        detail.id,
        detail.title,
        detail.catchphrase,
        detail.introduction,
    )
    val catchphraseText = headerDisplay?.catchphrase?.ifBlank { detail.catchphrase }
        ?: detail.catchphrase
    if (catchphraseText.isNotBlank()) {
        Text(
            text = catchphraseText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(6.dp))
    }
    // 作者名可点进作者主页；取不到账号时退回纯文本，与旧版一致
    val authorScreenName = detail.authorScreenName.trim()
    val authorLinkColor = MaterialTheme.colorScheme.primary
    val meta = buildList {
        if (initialRank > 0) add(stringResource(R.string.kakuyomu_rank, initialRank) to false)
        // 作者名也走翻译：名字是站点日文时按人名翻，@账号保持原文
        val authorDisplayName = if (detail.authorName.isBlank()) {
            ""
        } else {
            rememberCardText(workAuthorNameKey(detail.id), detail.authorName)
        }
        if (authorDisplayName.isNotBlank()) add(authorDisplayName to authorScreenName.isNotEmpty())
        if (detail.episodeCount > 0) add(stringResource(R.string.kakuyomu_episode_count, detail.episodeCount) to false)
        if (detail.characterCount > 0) add(stringResource(R.string.kakuyomu_char_count, detail.characterCount) to false)
    }
    if (meta.isNotEmpty()) {
        val metaText = buildAnnotatedString {
            meta.forEachIndexed { index, item ->
                if (index > 0) append(" · ")
                if (item.second) {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "author",
                            styles = TextLinkStyles(style = SpanStyle(color = authorLinkColor)),
                            linkInteractionListener = {
                                onOpenAuthor(authorScreenName, detail.authorName)
                            },
                        ),
                    ) {
                        append(item.first)
                    }
                } else {
                    append(item.first)
                }
            }
        }
        Text(
            text = metaText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
    }
    if (!detail.updatedAt.isNullOrBlank()) {
        Text(
            text = stringResource(R.string.kakuyomu_recent_update, formatKakuyomuDate(detail.updatedAt.orEmpty())),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (total > 0) {
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasProgress && resumeIndex > 0) {
                OutlinedButton(
                    onClick = {
                        val first = detail.episodes.first()
                        onOpenEpisode(
                            detail.id,
                            first.id,
                            AutoTranslate.episodeTitle(first.id, first.title),
                        )
                    },
                ) {
                    Text(text = stringResource(R.string.kakuyomu_start_from_beginning))
                }
            }
            Button(
                onClick = {
                    val target = detail.episodes[resumeIndex]
                    onOpenEpisode(
                        detail.id,
                        target.id,
                        AutoTranslate.episodeTitle(target.id, target.title),
                    )
                },
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (hasProgress) {
                        stringResource(R.string.kakuyomu_continue_reading, resumeIndex + 1)
                    } else {
                        stringResource(R.string.kakuyomu_start_reading)
                    },
                )
            }
        }
    }
}
