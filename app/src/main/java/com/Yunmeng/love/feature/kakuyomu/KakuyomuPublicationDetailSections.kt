@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationDetail
import com.Yunmeng.love.core.translate.AutoTranslate

/** 简介超过这个字数才折叠，短文不占按钮。 */
private const val INTRO_FOLD_THRESHOLD = 240
private const val INTRO_FOLDED_LINES = 8

@Composable
internal fun PublicationHeader(detail: KakuyomuPublicationDetail) {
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
                text = rememberCardText(publicationTitleKey(detail.slug), detail.title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (detail.catchphrase.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = rememberCardText(
                        publicationCatchphraseKey(detail.slug),
                        detail.catchphrase,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (detail.authors.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                detail.authors.forEachIndexed { index, author ->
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
                                    text = rememberCardText(
                                        publicationAuthorRoleKey(detail.slug, index),
                                        author.role,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Text(
                            text = rememberCardText(
                                publicationAuthorNameKey(detail.slug, index),
                                author.name,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PublicationIntro(introduction: String, slug: String) {
    var expanded by remember(slug) { mutableStateOf(false) }
    BodyTextTranslator(listOf(publicationIntroKey(slug) to introduction))
    val revision = AutoTranslate.revision.intValue
    val shown = remember(slug, introduction, revision) {
        bodyTextOf(publicationIntroKey(slug), introduction)
    }
    val foldable = shown.length > INTRO_FOLD_THRESHOLD
    val folded = foldable && !expanded
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(text = stringResource(R.string.kakuyomu_publication_intro))
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = shown,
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

/** 站点给的是 #RRGGBB 或 #AARRGGBB，解析不出来就用主题色。 */
private fun parseHexColor(value: String): Color? {
    val text = value.trim().removePrefix("#")
    if (text.length != 6 && text.length != 8) return null
    val parsed = text.toLongOrNull(16) ?: return null
    return if (text.length == 6) Color(0xFF000000L or parsed) else Color(parsed)
}

