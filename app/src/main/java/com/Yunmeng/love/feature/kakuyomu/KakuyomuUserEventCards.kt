package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEvent
import com.Yunmeng.love.core.kakuyomu.KakuyomuUserEventWork
import com.Yunmeng.love.core.kakuyomu.kakuyomuGenreTextOf
import com.Yunmeng.love.core.kakuyomu.kakuyomuSerialStatusTextOf
import androidx.compose.runtime.setValue

/** 卡片上企划说明最多两行，长说明留给详情页。 */
private const val EVENT_DESCRIPTION_LINES = 2
private const val WORK_INTRODUCTION_LINES = 2

/** 首页入口卡：与赛事入口同一种卡片语言，图标换成喇叭，表示用户自己办的企划。 */
@Composable
fun UserEventEntryCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Campaign,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(6.dp).size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.kakuyomu_user_event_list_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.kakuyomu_user_event_list_entry_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 企划卡片：标题、状态、件数、截止与说明摘要，点整张卡进详情。 */
@Composable
internal fun UserEventCard(event: KakuyomuUserEvent, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val title = rememberCardText(userEventTitleKey(event.id), event.title)
            val deadlineNote = rememberCardText(userEventDeadlineKey(event.id), event.deadlineNote)
            val briefDescription = rememberUserEventBrief(event)
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (event.hasStatusLabel) {
                    Spacer(Modifier.width(8.dp))
                    UserEventStatusBadge(
                        label = rememberCardText(userEventStatusKey(event.id), event.statusLabel),
                        ended = event.ended,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (event.hasWorkCount) {
                    Text(
                        text = stringResource(
                            R.string.kakuyomu_user_event_work_count,
                            event.workCount.toString(),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (event.hasDeadline) {
                    Text(
                        text = stringResource(
                            R.string.kakuyomu_user_event_deadline,
                            deadlineNote,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (event.hasDescription) {
                Text(
                    text = briefDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = EVENT_DESCRIPTION_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 详情头部：标题、状态、主办、作成时间、件数与截止。 */
@Composable
internal fun UserEventHeadCard(
    event: KakuyomuUserEvent?,
    organizerName: String,
    createdNote: String,
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val title = rememberCardText(userEventTitleKey(event?.id.orEmpty()), event?.title.orEmpty())
            val deadlineNote = rememberCardText(
                userEventDeadlineKey(event?.id.orEmpty()),
                event?.deadlineNote.orEmpty(),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (event != null && event.hasStatusLabel) {
                    UserEventStatusBadge(
                        label = rememberCardText(userEventStatusKey(event.id), event.statusLabel),
                        ended = event.ended,
                    )
                }
                if (event != null && event.hasWorkCount) {
                    Text(
                        text = stringResource(
                            R.string.kakuyomu_user_event_work_count,
                            event.workCount.toString(),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (organizerName.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.kakuyomu_user_event_detail_organizer,
                        rememberCardText(userEventOrganizerKey(event?.id.orEmpty()), organizerName),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (event != null && event.hasDeadline) {
                Text(
                    text = stringResource(R.string.kakuyomu_user_event_deadline, deadlineNote),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (createdNote.isNotEmpty()) {
                Text(
                    text = rememberCardText(
                        userEventCreatedKey(event?.id.orEmpty()),
                        createdNote,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 参加作品卡片：标题、作者、题材与状态、集数字数、简介两行。 */
@Composable
internal fun UserEventWorkCard(work: KakuyomuUserEventWork, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = rememberCardText(userEventWorkTitleKey(work.workId), work.title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildList {
                if (work.hasAuthor) {
                    add(rememberCardText(workAuthorNameKey(work.workId), work.authorName))
                }
                if (work.genreLabel.isNotEmpty()) add(kakuyomuGenreTextOf(work.genreLabel))
                if (work.serialStatusLabel.isNotEmpty()) add(kakuyomuSerialStatusTextOf(work.serialStatusLabel))
                if (work.episodeCount > 0) {
                    add(stringResource(R.string.kakuyomu_user_event_work_episodes, work.episodeCount.toString()))
                }
                if (work.reviewPoints.isNotEmpty()) add(work.reviewPoints)
            }
            if (meta.isNotEmpty()) {
                Text(
                    text = meta.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (work.hasIntroduction) {
                Text(
                    text = rememberCardText(userEventWorkIntroKey(work.workId), work.briefIntroduction),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = WORK_INTRODUCTION_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 状态徽章：開催中用强调色，終了用中性底，避免已结束的企划抢眼。 */
@Composable
private fun UserEventStatusBadge(label: String, ended: Boolean) {
    Surface(
        color = if (ended) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        shape = RoundedCornerShape(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (ended) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
