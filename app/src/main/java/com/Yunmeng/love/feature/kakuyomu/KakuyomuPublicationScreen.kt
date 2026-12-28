@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationDetail
import com.Yunmeng.love.core.kakuyomu.kakuyomuDaysUntilRelease
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator


/** 简介超过这个字数才折叠，短文不占按钮。 */
private const val INTRO_FOLD_THRESHOLD = 240
private const val INTRO_FOLDED_LINES = 8

/** 相关书籍横排的固定高度，按封面加两行标题留足空间。 */
private val RELATED_ROW_HEIGHT = 214.dp

/**
 * 书籍化详情页。
 *
 * 与原作页来回跳：这里的「阅读原作」回到作品页，相关书籍则替换成本页的另一本书。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuPublicationScreen(
    slug: String,
    initialTitle: String,
    onBack: () -> Unit,
    onOpenWork: (workId: String, title: String) -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuPublicationViewModel =
        viewModel(key = slug, factory = kakuyomuPublicationViewModelFactory(slug = slug))
    val state by viewModel.state.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
        val headerPublicationTitle = when (val headerCurrent = state) {
            is KakuyomuPublicationUiState.Content -> headerCurrent.detail.title
            else -> initialTitle
        }.ifBlank { stringResource(R.string.kakuyomu_publications) }
            KakuyomuCompactTopBar(
                title = headerPublicationTitle,
                onBack = onBack,
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize(),
                ) {
                    when (val current = state) {
                        is KakuyomuPublicationUiState.Loading -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            LoadingIndicator()
                        }

                        is KakuyomuPublicationUiState.Failure -> Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = current.message.ifBlank {
                                    stringResource(R.string.kakuyomu_publication_failed)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            TextButton(onClick = viewModel::load) {
                                Text(text = stringResource(R.string.kakuyomu_retry))
                            }
                        }

                        is KakuyomuPublicationUiState.Content -> PublicationBody(
                            detail = current.detail,
                            onOpenWork = onOpenWork,
                            onOpenPublication = onOpenPublication,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicationBody(
    detail: KakuyomuPublicationDetail,
    onOpenWork: (workId: String, title: String) -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header") {
            PublicationHeader(detail = detail)
        }
        if (detail.introduction.isNotBlank()) {
            item(key = "intro") {
                PublicationIntro(introduction = detail.introduction, slug = detail.slug)
            }
        }
        if (detail.hasProductInfo) {
            item(key = "product") {
                ProductInfoCard(detail = detail)
            }
        }
        if (detail.hasSourceWork) {
            item(key = "source") {
                SourceWorkCard(detail = detail, onOpenWork = onOpenWork)
            }
        }
        if (detail.hasRelated) {
            item(key = "related") {
                RelatedSection(
                    publications = detail.relatedPublications,
                    onOpenPublication = onOpenPublication,
                )
            }
        }
    }
}

@Composable
private fun PublicationHeader(detail: KakuyomuPublicationDetail) {
    val accent = parseHexColor(detail.coverBackgroundColor) ?: MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.02f)),
                ),
            )
            .padding(14.dp),
    ) {
        // 书籍封面整张摆上面（原图比例、不裁边），书名与作者等信息排在封面下面。
        KakuyomuCoverImage(
            cornerRadius = 8.dp,
            tint = parseHexColor(detail.coverBackgroundColor),
            url = detail.coverUrl,
            compact = false,
            retryable = true,
            contentDescription = detail.title,
            fullWidth = true,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KakuyomuPublicationKindBadge(kind = detail.kind)
                if (detail.isUpcoming) {
                    KakuyomuPublicationUpcomingBadge(
                        container = MaterialTheme.colorScheme.primary,
                        content = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = detail.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (detail.catchphrase.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = detail.catchphrase,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (detail.authors.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                detail.authors.forEach { author ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (author.role.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = author.role,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Text(
                            text = author.name,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicationIntro(introduction: String, slug: String) {
    var expanded by remember(slug) { mutableStateOf(false) }
    val foldable = introduction.length > INTRO_FOLD_THRESHOLD
    val folded = foldable && !expanded
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(text = stringResource(R.string.kakuyomu_publication_intro))
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = introduction,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (folded) INTRO_FOLDED_LINES else Int.MAX_VALUE,
            overflow = if (folded) TextOverflow.Ellipsis else TextOverflow.Clip,
        )
        if (foldable) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(
                    text = stringResource(
                        if (expanded) R.string.kakuyomu_publication_intro_collapse
                        else R.string.kakuyomu_publication_intro_expand,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun ProductInfoCard(detail: KakuyomuPublicationDetail) {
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
                    value = detail.publisherLabel,
                )
                KakuyomuProductInfoRow(
                    label = stringResource(R.string.kakuyomu_publication_label),
                    value = detail.labelName,
                )
                KakuyomuProductInfoRow(
                    label = stringResource(R.string.kakuyomu_publication_format),
                    value = detail.bookFormat,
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
private fun SourceWorkCard(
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
                Text(
                    text = detail.sourceWorkTitle.ifBlank { detail.title },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildList {
                    if (detail.sourceWorkAuthorName.isNotBlank()) add(detail.sourceWorkAuthorName)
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

@Composable
private fun RelatedSection(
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
private fun RelatedTile(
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
            text = publication.title,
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

@Composable
private fun SectionTitle(text: String, trailing: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        if (trailing.isNotBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 站点给的是 #RRGGBB 或 #AARRGGBB，解析不出来就用主题色。 */
private fun parseHexColor(value: String): Color? {
    val text = value.trim().removePrefix("#")
    if (text.length != 6 && text.length != 8) return null
    val parsed = text.toLongOrNull(16) ?: return null
    return if (text.length == 6) Color(0xFF000000L or parsed) else Color(parsed)
}