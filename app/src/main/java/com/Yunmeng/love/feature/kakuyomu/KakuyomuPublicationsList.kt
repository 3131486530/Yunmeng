package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.kakuyomuReleaseStateLabelOf

/** 封面墙列数：三列一屏能多看见几部，书名两行放得下。 */
internal const val WALL_COLUMNS = 3
internal const val WALL_SPACING_DP = 10

@Composable
internal fun MonthHeader(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.kakuyomu_publication_list_month_count, count),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun WallTile(publication: KakuyomuPublication, onClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tileWidth = maxWidth
            Box {
                KakuyomuCoverImage(
                    width = tileWidth,
                    url = publication.coverUrl,
                    contentDescription = publication.title,
                    retryable = true,
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                    contentColor = Color.White,
                    modifier = Modifier.padding(6.dp),
                ) {
                    Text(
                        text = publication.kind.label,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = rememberCardText(publicationTitleKey(publication.slug), publication.title),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (publication.authorsText.isNotBlank()) {
            Text(
                text = rememberCardText(
                    publicationAuthorsTextKey(publication.slug),
                    publication.authorsText,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val releaseLabel = kakuyomuReleaseStateLabelOf(publication.releasedDate)
        if (releaseLabel.isNotEmpty()) {
            Text(
                text = releaseLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (publication.isUpcoming) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun CompactRow(publication: KakuyomuPublication, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            // 小封面固定 52dp 宽，同一列的书名起点才对得齐
            KakuyomuCoverImage(
                width = 52.dp,
                cornerRadius = 4.dp,
                url = publication.coverUrl,
                contentDescription = publication.title,
                retryable = true,
            )
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                contentColor = Color.White,
                modifier = Modifier.padding(3.dp),
            ) {
                Text(
                    text = publication.kind.label,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rememberCardText(publicationTitleKey(publication.slug), publication.title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (publication.authorsText.isNotBlank()) {
                Text(
                    text = rememberCardText(
                        publicationAuthorsTextKey(publication.slug),
                        publication.authorsText,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (publication.catchphrase.isNotBlank()) {
                Text(
                    text = publication.catchphrase,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val releaseLabel = kakuyomuReleaseStateLabelOf(publication.releasedDate)
            if (releaseLabel.isNotEmpty()) {
                Text(
                    text = releaseLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (publication.isUpcoming) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 按月切段：同一发售月连续排在一起，段头写月份与件数。 */
internal data class PublicationSection(
    val key: String,
    val items: List<KakuyomuPublication>,
)

internal fun sectionsOf(items: List<KakuyomuPublication>): List<PublicationSection> {
    if (items.isEmpty()) return emptyList()
    val sections = mutableListOf<PublicationSection>()
    var currentKey = KakuyomuPublicationsState.monthKeyOf(items.first())
    var bucket = mutableListOf<KakuyomuPublication>()
    items.forEach { item ->
        val key = KakuyomuPublicationsState.monthKeyOf(item)
        if (key != currentKey) {
            sections.add(PublicationSection(currentKey, bucket))
            bucket = mutableListOf()
            currentKey = key
        }
        bucket.add(item)
    }
    if (bucket.isNotEmpty()) sections.add(PublicationSection(currentKey, bucket))
    return sections
}
