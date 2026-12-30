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
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationGenre
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.kakuyomu.kakuyomuDaysUntilRelease
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi

@Composable
internal fun ProductInfoCard(
    detail: KakuyomuPublicationDetail,
    onOpenGenre: ((KakuyomuPublicationGenre) -> Unit)? = null,
    /** 点「书系」行：跳到同书系的书籍化列表，和站点 レーベル 链接同一个口径。 */
    onOpenLabel: ((id: String, name: String) -> Unit)? = null,
) {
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
                // 书系（レーベル）在站点上是分类链接，本地也做成可点：跳到同书系的书籍列表
                val labelName = rememberCardText(publicationLabelNameKey(detail.slug), detail.labelName)
                    .ifBlank { detail.labelName }
                KakuyomuProductInfoRow(
                    label = stringResource(R.string.kakuyomu_publication_label),
                    value = labelName,
                    onClick = onOpenLabel
                        ?.takeIf { detail.labelId.isNotBlank() && labelName.isNotBlank() }
                        ?.let { open -> { open(detail.labelId, labelName) } },
                )
                // 站点这一行写的是「ジャンル ラブコメ」：以前整行没解析，出版信息里缺一块。
                // 题材取站点枚举，本地就有中文，不必再等翻译
                val genre = detail.genre
                if (detail.genreName.isNotBlank() && genre != KakuyomuPublicationGenre.All) {
                    KakuyomuProductInfoRow(
                        label = stringResource(R.string.kakuyomu_publication_genre),
                        value = genre.label,
                        onClick = onOpenGenre?.let { open -> { open(genre) } },
                    )
                }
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
                // 原作是作品页的同一本书：书名一律按作品标题键取译文，和作品页、榜单、作者页
                // 共用一份译名；只有作品 ID 缺失时才退回本页按 slug 建的键
                val titleSource = detail.sourceWorkTitle.ifBlank { detail.title }
                val titleViaWork = if (detail.sourceWorkId.isNotBlank()) {
                    AutoTranslate.workTitle(detail.sourceWorkId, titleSource)
                } else {
                    titleSource
                }
                Text(
                    text = if (titleViaWork != titleSource) {
                        titleViaWork
                    } else {
                        rememberCardText(publicationSourceWorkKey(detail.slug), titleSource)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildList {
                    if (detail.sourceWorkAuthorName.isNotBlank()) {
                        // 原作者名同样先按作品作者名键取，翻好了就是全站同一份译名
                        val authorSource = detail.sourceWorkAuthorName
                        val authorViaWork = if (detail.sourceWorkId.isNotBlank()) {
                            AutoTranslate.shortText(workAuthorNameKey(detail.sourceWorkId), authorSource)
                        } else {
                            authorSource
                        }
                        add(
                            if (authorViaWork != authorSource) {
                                authorViaWork
                            } else {
                                rememberCardText(
                                    publicationSourceWorkAuthorKey(detail.slug),
                                    authorSource,
                                )
                            },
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
