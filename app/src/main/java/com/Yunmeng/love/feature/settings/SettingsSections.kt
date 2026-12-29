package com.Yunmeng.love.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.crash.CrashArchive
import com.Yunmeng.love.core.theme.AppearanceSettings
import com.Yunmeng.love.ui.ExpressiveAlertDialog

@Composable
internal fun AppearanceSection(
    appearance: AppearanceSettings,
    onThemeClick: () -> Unit,
    onFontClick: () -> Unit,
) {
    val context = LocalContext.current
    Text(
        text = stringResource(R.string.settings_section_appearance),
        style = MaterialTheme.typography.titleMedium,
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onThemeClick)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_theme),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(modeLabelRes(appearance.mode)) +
                            " · " +
                            stringResource(paletteLabelRes(appearance.palette)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onFontClick)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_interface_font),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = globalFontName(context, appearance.fontId) +
                            " · " +
                            interfaceFontScaleLabel(appearance.interfaceFontScale) +
                            " · " +
                            interfaceColorName(appearance.interfaceTextColorArgb),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun CrashSection(
    records: List<CrashArchive.Record>,
    onOpen: () -> Unit,
) {
    Text(
        text = stringResource(R.string.settings_section_diagnostics),
        style = MaterialTheme.typography.titleMedium,
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_crash_log),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (records.isEmpty()) {
                        stringResource(R.string.settings_crash_log_empty)
                    } else {
                        stringResource(
                            R.string.settings_crash_log_count,
                            records.size,
                            records.first().timeLabel,
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = onOpen,
                enabled = records.isNotEmpty(),
            ) {
                Text(text = stringResource(R.string.settings_crash_log_view))
            }
        }
    }
}

@Composable
internal fun CrashLogDialog(
    records: List<CrashArchive.Record>,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }
    val context = LocalContext.current
    ExpressiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.settings_crash_log_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (records.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_crash_log_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                records.forEachIndexed { index, record ->
                    if (index > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    Text(
                        text = record.timeLabel,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = record.content,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        val dump = records.joinToString("\n\n") {
                            it.timeLabel + "\n" + it.content
                        }
                        val clipboard = context.getSystemService(
                            android.content.Context.CLIPBOARD_SERVICE,
                        ) as? android.content.ClipboardManager
                        clipboard?.setPrimaryClip(
                            android.content.ClipData.newPlainText("crash", dump),
                        )
                    },
                    enabled = records.isNotEmpty(),
                ) {
                    Text(text = stringResource(R.string.settings_crash_log_copy))
                }
                TextButton(
                    onClick = onDismiss,
                ) {
                    Text(text = stringResource(R.string.settings_crash_log_close))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (records.isNotEmpty()) {
                        if (confirmClear) {
                            onClear()
                            confirmClear = false
                        } else {
                            confirmClear = true
                        }
                    }
                },
                enabled = records.isNotEmpty(),
            ) {
                Text(
                    text = stringResource(
                        if (confirmClear) {
                            R.string.settings_crash_log_clear_confirm
                        } else {
                            R.string.settings_crash_log_clear
                        },
                    ),
                )
            }
        },
    )
}
