package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeComment

/** 评论区内容：加载中、失败、空评论与评论列表四种状态。 */
@Composable
internal fun CommentsContent(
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
            // 读者名也要翻：先送首屏这一批，和正文译文共用一个限流通道
            // 评论可以翻很多页，作者名只送最近的一批，不值得为它把额度全用掉
            CardTextTranslator(commentAuthorTexts(state.comments.take(COMMENT_NAME_LIMIT)))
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
                text = rememberCardText(commentAuthorNameKey(comment.id), comment.authorName),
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
                        text = rememberCardText(
                            commentAuthorNameKey(comment.id + "-reply"),
                            reply.authorName,
                        ),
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

/** 评论区一次最多送多少条读者名去翻译。 */
private const val COMMENT_NAME_LIMIT = 24
