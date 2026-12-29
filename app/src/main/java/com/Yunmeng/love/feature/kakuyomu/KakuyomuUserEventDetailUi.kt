package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import androidx.compose.runtime.setValue

@Composable
internal fun UserEventTextSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        UserEventSectionTitle(title = title)
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun UserEventNoticesSection(title: String, notices: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        UserEventSectionTitle(title = title)
        notices.forEach { notice ->
            Text(
                text = "· $notice",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun UserEventSectionTitle(title: String, trailing: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (trailing.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 页脚：还有下一页就给按钮，翻页失败只在页脚说明，已经看到的企划不消失。 */
@Composable
internal fun UserEventClosedFooter(
    hasNext: Boolean,
    loadingMore: Boolean,
    error: String,
    total: Int,
    loaded: Int,
    onLoadMore: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (error.isNotEmpty()) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        when {
            loadingMore -> CircularProgressIndicator(modifier = Modifier.size(20.dp))
            hasNext -> TextButton(onClick = onLoadMore) {
                Text(stringResource(R.string.kakuyomu_user_event_load_more))
            }
            total > 0 -> Text(
                text = stringResource(
                    R.string.kakuyomu_user_event_section_matched,
                    loaded.toString(),
                    total.toString(),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
