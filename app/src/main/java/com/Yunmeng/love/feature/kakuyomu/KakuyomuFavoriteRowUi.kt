package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** 左滑取消收藏的触发距离。 */
private val DismissThreshold = 96.dp

/** 有更新小圆点。 */
private val UpdateDotSize = 8.dp

@Composable
internal fun SummaryRow(
    total: Int,
    updates: Int,
    onlyUpdated: Boolean,
    onToggleOnlyUpdated: () -> Unit,
) {
    if (total == 0) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.kakuyomu_favorites_summary, total),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (updates > 0) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.kakuyomu_favorites_updates, updates),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable(onClick = onToggleOnlyUpdated),
            )
        }
        if (onlyUpdated) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.kakuyomu_favorites_only_updated_suffix),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun FavoriteRowContent(
    entry: KakuyomuFavoriteEntry,
    onRemove: () -> Unit,
) {
    val favorite = entry.favorite
    // 作品页已经翻过的标题直接复用，没翻过的用收藏这一批翻好的；都没有就是站点原文
    val revision = AutoTranslate.revision.intValue
    val title = remember(favorite.workId, favorite.title, revision) {
        AutoTranslate.workTitle(
            favorite.workId,
            AutoTranslate.shortText(favoriteTitleKey(favorite.workId), displayTitleOf(favorite)),
        )
    }
    val meta = buildList {
        val author = favorite.authorName.trim()
        if (author.isNotEmpty()) add(author)
        entry.updatedAtMillis?.let {
            add(stringResource(R.string.kakuyomu_favorites_updated_at, formatFavoriteDate(it)))
        }
        if (entry.hasUpdate) add(stringResource(R.string.kakuyomu_favorites_has_update))
        add(stringResource(R.string.kakuyomu_favorites_saved_at, formatFavoriteDate(favorite.savedAt)))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (entry.hasUpdate) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(UpdateDotSize)
                            .background(MaterialTheme.colorScheme.error, CircleShape),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = meta.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            entry.progress?.let { progress ->
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdded,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = progressLine(progress),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = stringResource(R.string.kakuyomu_unfavorite),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun progressLine(progress: KakuyomuProgress): String {
    val day = formatRelativeDay(progress.readAt)
    return stringResource(R.string.kakuyomu_favorites_read_at, progress.index + 1, day)
}

/** 左滑露出删除底色，滑过阈值就取消收藏，没滑够弹回原位。 */
@Composable
internal fun SwipeableFavoriteRow(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipeRemove: () -> Unit,
    content: @Composable () -> Unit,
) {
    var offset by remember { mutableStateOf(0f) }
    val thresholdPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        DismissThreshold.toPx()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.errorContainer),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Icon(
            imageVector = Icons.Filled.Delete,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(end = 24.dp),
        )
        Box(
            modifier = Modifier
                .offset { IntOffset(offset.roundToInt(), 0) }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, dragAmount ->
                            offset = (offset + dragAmount).coerceIn(-thresholdPx * 2, 0f)
                        },
                        onDragEnd = {
                            if (offset <= -thresholdPx) onSwipeRemove()
                            offset = 0f
                        },
                        onDragCancel = { offset = 0f },
                    )
                }
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        ) {
            content()
        }
    }
}

/** 收藏页日期统一写成 yyyy-MM-dd，与旧版一致。 */
private fun formatFavoriteDate(millis: Long): String {
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val month = date.monthValue.toString().padStart(2, '0')
    val day = date.dayOfMonth.toString().padStart(2, '0')
    return "${date.year}-$month-$day"
}

/** 读到哪一话的时间：今天 / 昨天 / N 天前 / 具体日期。 */
private fun formatRelativeDay(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    val days = java.time.temporal.ChronoUnit.DAYS.between(date, today)
    return when {
        days <= 0L -> "今天"
        days == 1L -> "昨天"
        days < 7L -> "$days 天前"
        else -> formatFavoriteDate(millis)
    }
}
