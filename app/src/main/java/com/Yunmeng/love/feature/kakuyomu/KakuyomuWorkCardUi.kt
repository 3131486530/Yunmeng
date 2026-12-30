
/** 作品列表卡片与其徽章绘制。 */
package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.translate.AutoTranslate
import com.Yunmeng.love.core.kakuyomu.KakuyomuWork
import com.Yunmeng.love.core.kakuyomu.kakuyomuGenreLabelOf
import java.time.Instant
import java.time.ZoneId


/** 榜单条目：名次、标题、状态徽标一行，元信息与简介依次往下。 */
@Composable
fun WorkCard(work: KakuyomuWork, read: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // 详情页翻过的标题与简介，回到榜单继续用译文显示，不再跳回原文。
    val revision = AutoTranslate.revision.intValue
    // 标题优先用作品页头部译文，其次用榜单批次的短文本译文，最后回退原文；
    // 卡片里不再各自发请求，避免一屏多张卡抢同一份请求额度。
    val title = AutoTranslate.workTitle(
        work.id,
        rememberCardText(workListTitleKey(work.id), work.title),
    )
    // 简介优先用旧的整块头部译文，其次用正文通道的译文（榜单预取走的就是这条），最后回退原文
    val introSource = work.introduction.trim()
    val introduction = AutoTranslate.workIntroduction(
        work.id,
        rememberBodyCardText(workIntroBodyKey(work.id), work.introduction),
    )
    // 卡上就该是中文：批量请求里漏掉的那几条，由这张卡自己单独补发一次，别一直挂日文
    CardBodyTranslator(workIntroBodyKey(work.id), introSource)
    val status = work.serialStatusLabel
    val hasStatus = status.isNotBlank() && status != "状態不明" && status != "状态不明"
    val episodeMeta = if (work.episodeCount > 0) {
        stringResource(R.string.kakuyomu_episode_count, work.episodeCount)
    } else {
        ""
    }
    val characterMeta = if (work.characterCount > 0) {
        stringResource(R.string.kakuyomu_character_count, work.characterCount)
    } else {
        ""
    }
    val updatedMeta = updatedDay(work.updatedAt)
        ?.let { day -> stringResource(R.string.kakuyomu_updated_prefix, day) }
        .orEmpty()
    val meta = listOf(
        rememberCardText(workAuthorNameKey(work.id), work.author),
        kakuyomuGenreLabelOf(work.genre),
        episodeMeta,
        characterMeta,
        updatedMeta,
    ).filter { it.isNotBlank() }.joinToString(separator = " · ")

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.clickable(onClick = onClick).padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                if (work.rank > 0) {
                    RankBadge(rank = work.rank)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (read) {
                    Spacer(Modifier.width(8.dp))
                    ReadBadge()
                }
                if (hasStatus) {
                    Spacer(Modifier.width(8.dp))
                    StatusBadge(label = status)
                }
            }
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (introduction.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = introduction.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}


/** 榜单名次徽标：前三名用强调色区分，其余走中性色。 */
@Composable
private fun RankBadge(rank: Int) {
    val colors = MaterialTheme.colorScheme
    val top = rank <= 3
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (top) colors.tertiaryContainer else colors.secondaryContainer,
    ) {
        Text(
            text = stringResource(R.string.kakuyomu_rank_position, rank),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (top) colors.onTertiaryContainer else colors.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}


/** 本地有阅读进度就标一个「已读」。 */
@Composable
private fun ReadBadge() {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Text(
            text = stringResource(R.string.kakuyomu_read_badge),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}


/** 连载状态徽标：站点状态文案固定映射配色，未知状态走中性灰。 */
@Composable
private fun StatusBadge(label: String) {
    val color = kakuyomuStatusColor(label)
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}


private fun kakuyomuStatusColor(label: String): Color = when (label) {
    "連載中", "连载中" -> Color(0xFF1B7F4B)
    "完結", "完结" -> Color(0xFF1B5E9B)
    "休載中", "休载中" -> Color(0xFF9A5B00)
    "公開終了", "公开结束" -> Color(0xFF6B6B6B)
    else -> Color(0xFF7A7A7A)
}

/**
 * 首页四个入口收成一行快捷键。
 *
 * 原来四张竖排大卡占掉两百多 dp，首页列表几乎没地方滚；改成一行图标卡，
 * 入口一个不少，固定区高度砍掉四分之三。
 */


/** 站点时间转「月/日」；认不出来就不显示。 */
private fun updatedDay(raw: String?): String? {
    val millis = parseKakuyomuTimestamp(raw) ?: return null
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return "${date.monthValue}/${date.dayOfMonth}"
}
