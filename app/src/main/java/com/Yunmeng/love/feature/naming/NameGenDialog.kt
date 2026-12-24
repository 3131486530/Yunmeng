package com.Yunmeng.love.feature.naming

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.GeneratedNameEntity
import com.Yunmeng.love.core.naming.NameGenerator
import com.Yunmeng.love.core.naming.NameStyle
import kotlinx.coroutines.launch




/**
 * 随机取名面板。
 *
 * 完全离线：词库在本地，生成结果落库去重，支持收藏与一键复制，
 * 复制走系统剪贴板，不申请任何额外权限。
 */
@Composable
fun NameGenDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val application = context.applicationContext as YunmengApplication
    val dao = application.container.generatedNameDao
    val scope = rememberCoroutineScope()

    var style by remember { mutableStateOf(NameStyle.Classic) }
    var batch by remember { mutableStateOf<List<String>>(emptyList()) }
    val saved by dao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())

    fun regenerate() {
        scope.launch {
            val exclude = dao.listNames().toSet()
            val names = NameGenerator.generate(style = style, count = BATCH_SIZE, exclude = exclude)
            if (names.isNotEmpty()) {
                val now = System.currentTimeMillis()
                dao.insertIgnore(
                    names.map { GeneratedNameEntity(name = it, style = style.key, createdAt = now) },
                )
            }
            batch = names
        }
    }

    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.name_gen_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.name_gen_close))
                    }
                }
                Text(
                    text = stringResource(R.string.name_gen_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NameStyle.entries.forEach { item ->
                        FilterChip(
                            selected = style == item,
                            onClick = { style = item },
                            label = { Text(stringResource(item.labelRes())) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { regenerate() }) {
                        Text(stringResource(R.string.name_gen_generate))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            scope.launch {
                                dao.clearUnfavorited()
                                batch = emptyList()
                            }
                        },
                    ) {
                        Text(stringResource(R.string.name_gen_clear))
                    }
                }

                if (batch.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.name_gen_batch),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        batch.forEach { name ->
                            AssistChip(
                                onClick = { copyName(context, name) },
                                label = { Text(name) },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.name_gen_saved),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (saved.isEmpty()) {
                    Text(
                        text = stringResource(R.string.name_gen_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    saved.take(MAX_SAVED_ROWS).forEach { entity ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = entity.name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(NameStyle.ofKey(entity.style).labelRes()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = { copyName(context, entity.name) }) {
                                Text(
                                    text = stringResource(R.string.name_gen_copy),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            TextButton(
                                onClick = { scope.launch { dao.setFavorite(entity.id, !entity.favorite) } },
                            ) {
                                Text(
                                    text = if (entity.favorite) {
                                        stringResource(R.string.name_gen_unfavorite)
                                    } else {
                                        stringResource(R.string.name_gen_favorite)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (entity.favorite) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            TextButton(onClick = { scope.launch { dao.deleteById(entity.id) } }) {
                                Text(
                                    text = stringResource(R.string.name_gen_delete),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val BATCH_SIZE = 12
private const val MAX_SAVED_ROWS = 60

private fun copyName(context: Context, name: String) {
    val manager = context.getSystemService(ClipboardManager::class.java)
    manager?.setPrimaryClip(ClipData.newPlainText("yunmeng_name", name))
    Toast.makeText(context, context.getString(R.string.name_gen_copied, name), Toast.LENGTH_SHORT).show()
}

private fun NameStyle.labelRes(): Int = when (this) {
    NameStyle.Classic -> R.string.name_gen_style_classic
    NameStyle.Elegant -> R.string.name_gen_style_elegant
    NameStyle.Japanese -> R.string.name_gen_style_japanese
    NameStyle.Fantasy -> R.string.name_gen_style_fantasy
    NameStyle.Modern -> R.string.name_gen_style_modern
}
