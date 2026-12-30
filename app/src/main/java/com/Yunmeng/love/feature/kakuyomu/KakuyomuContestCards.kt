package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuContest
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestWork
import com.Yunmeng.love.core.kakuyomu.kakuyomuGenreTextOf
import com.Yunmeng.love.core.kakuyomu.kakuyomuSerialStatusTextOf

/** 赛事卡片：整宽赛事图在上，状态、件数、宣传语在下面；整张卡片点开就是参赛作品榜，要项走榜页右上角。 */
@Composable
internal fun ContestCard(
    contest: KakuyomuContest,
    onOpenWorks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.clickable(onClick = onOpenWorks).padding(12.dp)) {
            // 赛事图整宽摆上面，跟赛事要项页同一个版式；标题、赛况、宣传语都排在图片下面。
            ContestPoster(url = contest.coverUrl)
            Spacer(Modifier.height(12.dp))
            Text(
                text = rememberCardText(contestTitleKey(contest.slug), contest.title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                contest.statuses.forEach { status ->
                    ContestStatusBadge(status)
                    Spacer(Modifier.width(6.dp))
                }
                if (contest.hasWorkCount) {
                    Text(
                        text = stringResource(R.string.kakuyomu_contest_work_count, contest.workCountText),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (contest.closed && contest.closedLabel.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.kakuyomu_contest_closed_label, contest.closedLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (contest.hasCatchphrase) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = rememberCardText(contestCatchphraseKey(contest.slug), contest.catchphrase),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 参赛作品行：名次在最左，标题与作者逐行，宣传语只在有空间时露出两行。 */
@Composable
internal fun ContestWorkCard(
    work: KakuyomuContestWork,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (work.hasFresh) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(
                        text = "NEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (work.hasRank) {
                        Text(
                            text = work.rank.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = rememberCardText(contestWorkTitleKey(work.workId), work.titleLabel),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (work.hasAward) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = rememberCardText(contestWorkAwardKey(work.workId), work.awardLabel),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                val meta = listOf(
                    rememberCardText(workAuthorNameKey(work.workId), work.authorName),
                    kakuyomuGenreTextOf(work.genreLabel),
                    kakuyomuSerialStatusTextOf(work.serialStatusLabel),
                    work.episodeLabel,
                    work.reviewLabel,
                    work.updatedLabel,
                ).filter { it.isNotBlank() }.joinToString(separator = " · ")
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (work.hasCatchphrase) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = rememberCardText(contestWorkCatchphraseKey(work.workId), work.catchphrase),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
