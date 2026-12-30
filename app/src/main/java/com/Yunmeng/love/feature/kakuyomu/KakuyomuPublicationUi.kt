package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.Yunmeng.love.R
import com.Yunmeng.love.core.image.YunmengImageLoader
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationKind


/** 封面宽高比，与站点书籍封面一致（约 0.703）。 */
private const val COVER_ASPECT = 0.703f

/**
 * 书籍封面。
 *
 * 给了 url 就按站点封面原图地址加载真图：加载期间露占位底色与书图标，成功后真图盖住；
 * 失败才叠一层重试图标（retryable 时点一下重新请求）。没 url 时保持占位块，卡片高度不跳。
 * fullWidth 时铺满父布局并按原图比例完整显示，用于简介页把封面整张摆在上方。
 */
@Composable
fun KakuyomuCoverImage(
    width: Dp = 0.dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 6.dp,
    tint: Color? = null,
    url: String? = null,
    compact: Boolean = true,
    retryable: Boolean = false,
    contentDescription: String? = null,
    fullWidth: Boolean = false,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { YunmengImageLoader.get(context) }
    val requestUrl = remember(url, compact) { coverRequestUrl(url = url, compact = compact) }
    var attempt by remember(requestUrl) { mutableIntStateOf(0) }
    var failed by remember(requestUrl) { mutableStateOf(false) }
    val canRetry = retryable && requestUrl != null
    // 整宽封面由图片自身比例定高；没有图时才退回 0.703 的占位比例，避免高度塌成 0。
    val sizeModifier = if (fullWidth) {
        Modifier
            .fillMaxWidth()
            .then(if (requestUrl == null) Modifier.aspectRatio(COVER_ASPECT) else Modifier)
    } else {
        Modifier.width(width).aspectRatio(COVER_ASPECT)
    }
    Box(
        modifier = modifier
            .then(sizeModifier)
            .clip(RoundedCornerShape(cornerRadius))
            .background(tint ?: MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(
                if (canRetry && failed) {
                    Modifier.clickable {
                        attempt += 1
                        failed = false
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxSize(0.42f),
        )
        if (requestUrl != null) {
            key(attempt) {
                AsyncImage(
                    model = requestUrl,
                    imageLoader = imageLoader,
                    contentDescription = contentDescription,
                    modifier = if (fullWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
                    contentScale = if (fullWidth) ContentScale.Fit else ContentScale.Crop,
                    onSuccess = { failed = false },
                    onError = { failed = true },
                )
            }
        }
        if (canRetry && failed) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.kakuyomu_cover_retry),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * 封面一律按站点原图地址取：列表、相关书籍、简介页都不再换缩略图，避免糊图；
 * compact 参数只为兼容既有调用点保留。地址不像 http(s) 的一律当没有封面。
 */
private fun coverRequestUrl(url: String?, compact: Boolean): String? {
    val trimmed = url?.trim().orEmpty()
    if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
    return trimmed
}

/** 介质角标（小说 / 漫画 / 影像 / 书籍）。 */
@Composable
fun KakuyomuPublicationKindBadge(kind: KakuyomuPublicationKind) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = kind.label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

/** 预约中的书要单独标出来，已发售的不占这个位置。 */
@Composable
fun KakuyomuPublicationUpcomingBadge(container: Color, content: Color) {
    Surface(shape = RoundedCornerShape(4.dp), color = container, contentColor = content) {
        Text(
            text = stringResource(R.string.kakuyomu_publication_upcoming),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

/**
 * 作品页顶部的书籍化作品。
 *
 * 站点在作品页顶部是横排几本，这里换成竖排卡片：手机上横排会把标题压成省略号。
 */
@Composable
fun KakuyomuPublicationSection(
    publications: List<KakuyomuPublication>,
    onOpenPublication: (KakuyomuPublication) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.kakuyomu_publications),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.kakuyomu_publication_count, publications.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        publications.forEachIndexed { index, publication ->
            if (index > 0) Spacer(modifier = Modifier.height(8.dp))
            KakuyomuPublicationCard(
                publication = publication,
                onClick = { onOpenPublication(publication) },
            )
        }
    }
}

@Composable
private fun KakuyomuPublicationCard(
    publication: KakuyomuPublication,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant, shape = shape)
            .clickable(onClick = onClick)
            .heightIn(min = 66.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KakuyomuCoverImage(width = 52.dp, url = publication.coverUrl)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rememberCardText(publicationTitleKey(publication.slug), publication.title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOf(
                publication.kind.label,
                rememberCardText(
                    publicationStateKey(publication.slug),
                    publication.releaseStateLabel,
                ),
            )
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (subtitle.isNotEmpty()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** 出版信息的一行：左标签定宽，右值可换行。 */
@Composable
fun KakuyomuProductInfoRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    if (value.isBlank()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                // 站点上「レーベル」「ジャンル」这两行是链接，这里也给同样的点击区域
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            )
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = if (onClick != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.weight(1f),
        )
    }
}