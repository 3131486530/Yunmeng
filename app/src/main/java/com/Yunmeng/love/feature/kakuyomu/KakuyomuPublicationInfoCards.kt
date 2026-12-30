@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationDetail
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.kakuyomu.kakuyomuDaysUntilRelease
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi

@Composable
internal fun ProductInfoCard(detail: KakuyomuPublicationDetail) {
    val days = kakuyomuDaysUntilRelease(detail.releasedDate)
    val releaseValue = when {
        detail.releasedDate == null -> ""
        days == null -> detail.releasedDateLabel
        days > 0 -> stringResource(
            R.string.kakuyomu_publication_release_in_days,
            detail.releasedDateLabel,
            days,
        )
        days == 0 -> stringResource(R.string.kakuyomu_publication_release_today)
        else -> stringResource(
            R.string.kakuyomu_publication_release_passed,
            detail.releasedDateLabel,
            -days,
        )
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(text = stringResource(R.string.kakuyomu_publication_product_info))
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                KakuyomuProductInfoRow(
                    label = stringResource(
                        if (detail.isUpcoming) R.string.kakuyomu_publication_release_date_upcoming
                        else R.string.kakuyomu_publication_release_date,
                    ),
                    value = releaseValue,
                )
                KakuyomuProductInfoRow(
                    label = stringResource(R.string.kakuyomu_publication_publisher),
                    value = rememberCardText(publicationPublisherKey(detail.slug), detail.publisher)
                        .ifBlank { detail.publisherLabel },
                )
                KakuyomuProductInfoRow(
                    label = stringResource(R.string.kakuyomu_publication_label),
                    value = rememberCardText(publicationLabelNameKey(detail.slug), detail.labelName),
                )
                KakuyomuProductInfoRow(
                    label = stringResource(R.string.kakuyomu_publication_format),
                    value = rememberCardText(publicationFormatKey(detail.slug), detail.bookFormat),
                )
                KakuyomuProductInfoRow(
                    label = stringResource(R.string.kakuyomu_publication_isbn),
                    value = detail.isbn,
                )
                KakuyomuProductInfoRow(
                    label = stringResource(R.string.kakuyomu_publication_price),
                    value = detail.priceTag,
                )
            }
        }
    }
}

@Composable
internal fun SourceWorkCard(
    detail: KakuyomuPublicationDetail,
    onOpenWork: (workId: String, title: String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(text = stringResource(R.string.kakuyomu_publication_source))
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                // 原作是作品页的同一本书，优先用作品头部译文，其次才用本页批次译文
                Text(
                    text = AutoTranslate.workTitle(
                        detail.sourceWorkId,
                        rememberCardText(
                            publicationSourceWorkKey(detail.slug),
                            detail.sourceWorkTitle.ifBlank { detail.title },
                        ),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildList {
                    if (detail.sourceWorkAuthorName.isNotBlank()) {
                        // 原作者名：作品页作者名有译文就直接复用，其次用本页批次译文，最后才是原文
                        add(
                            rememberCardText(
                                workAuthorNameKey(detail.sourceWorkId),
                                rememberCardText(
                                    publicationSourceWorkAuthorKey(detail.slug),
                                    detail.sourceWorkAuthorName,
                                ),
                            ),
                        )
                    }
                    if (detail.sourceWorkEpisodeCount > 0) {
                        add(
                            stringResource(
                                R.string.kakuyomu_publication_source_episodes,
                                detail.sourceWorkEpisodeCount,
                            ),
                        )
                    }
                }
                if (meta.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = meta.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(onClick = { onOpenWork(detail.sourceWorkId, detail.sourceWorkTitle) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.kakuyomu_publication_source_read))
                }
            }
        }
    }
}
