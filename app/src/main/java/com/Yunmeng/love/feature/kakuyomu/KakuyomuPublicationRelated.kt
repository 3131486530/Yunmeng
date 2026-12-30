@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi

/** 相关书籍横排的固定高度，按封面加两行标题留足空间。 */
private val RELATED_ROW_HEIGHT = 214.dp

@Composable
internal fun RelatedSection(
    publications: List<KakuyomuPublication>,
    onOpenPublication: (slug: String, title: String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(
            text = stringResource(R.string.kakuyomu_publication_related),
            trailing = stringResource(R.string.kakuyomu_publication_count, publications.size),
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            modifier = Modifier.height(RELATED_ROW_HEIGHT),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items = publications, key = { publication -> publication.slug }) { publication ->
                RelatedTile(
                    publication = publication,
                    onClick = { onOpenPublication(publication.slug, publication.title) },
                )
            }
        }
    }
}

@Composable
internal fun RelatedTile(
    publication: KakuyomuPublication,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Box {
            KakuyomuCoverImage(width = 96.dp, url = publication.coverUrl)
            Box(modifier = Modifier.padding(4.dp)) {
                KakuyomuPublicationKindBadge(kind = publication.kind)
            }
            if (publication.isUpcoming) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                ) {
                    KakuyomuPublicationUpcomingBadge(
                        container = MaterialTheme.colorScheme.primary,
                        content = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = rememberCardText(publicationTitleKey(publication.slug), publication.title),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (publication.releaseStateLabel.isNotBlank()) {
            Text(
                text = publication.releaseStateLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
