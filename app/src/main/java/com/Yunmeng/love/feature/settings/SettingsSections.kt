package com.Yunmeng.love.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.BuildConfig
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.crash.CrashArchive
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.sync.SyncSettings
import com.Yunmeng.love.core.theme.AppearanceSettings
import com.Yunmeng.love.core.theme.INTERFACE_FONT_SCALE_MAX
import com.Yunmeng.love.core.theme.INTERFACE_FONT_SCALE_MIN
import com.Yunmeng.love.core.theme.INTERFACE_FONT_SCALE_STEP
import com.Yunmeng.love.core.theme.INTERFACE_TEXT_COLOR_FOLLOW_THEME
import com.Yunmeng.love.core.theme.InterfaceTextColor
import com.Yunmeng.love.core.theme.ThemeMode
import com.Yunmeng.love.core.theme.ThemePalette
import com.Yunmeng.love.core.translate.TranslateSettings
import com.Yunmeng.love.core.update.UpdateInstaller
import com.Yunmeng.love.feature.editor.EditorColorPanel
import com.Yunmeng.love.feature.editor.EditorFontSelector
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveAlertDialog
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow
import com.Yunmeng.love.ui.ExpressiveStepperRow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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


@Composable
internal fun UpdateSection(
    updateState: UpdateUiState,
    downloadState: DownloadUiState,
    onCheckUpdate: () -> Unit,
    onDownloadAndInstall: () -> Unit,
) {
    Text(
        text = stringResource(R.string.settings_section_about),
        style = MaterialTheme.typography.titleMedium,
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_version),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.settings_brand),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onCheckUpdate,
                    enabled = updateState !is UpdateUiState.Checking,
                ) {
                    Text(text = stringResource(R.string.settings_check_update))
                }
                if (updateState is UpdateUiState.Checking) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(16.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            val statusText = when (val state = updateState) {
                is UpdateUiState.Idle -> null
                is UpdateUiState.Checking -> stringResource(R.string.settings_update_checking)
                is UpdateUiState.Available -> stringResource(
                    R.string.settings_update_available,
                    state.versionName,
                )

                is UpdateUiState.UpToDate -> stringResource(
                    R.string.settings_update_latest,
                    state.versionName,
                )

                is UpdateUiState.Failed -> stringResource(
                    R.string.settings_update_failed,
                    state.reason,
                )
            }
            if (statusText != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val available = updateState as? UpdateUiState.Available
            if (available != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = onDownloadAndInstall,
                        enabled = downloadState !is DownloadUiState.Downloading,
                    ) {
                        Text(text = stringResource(R.string.settings_download_install))
                    }
                    if (downloadState is DownloadUiState.Downloading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(start = 12.dp)
                                .size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                }
                val downloadText = when (val state = downloadState) {
                    is DownloadUiState.Idle -> null
                    is DownloadUiState.Downloading ->
                        stringResource(R.string.settings_downloading, state.percent)

                    is DownloadUiState.NeedPermission ->
                        stringResource(R.string.settings_install_permission)

                    is DownloadUiState.Ready -> stringResource(R.string.settings_install_launched)
                    is DownloadUiState.Failed ->
                        stringResource(R.string.settings_download_failed, state.reason)
                }
                if (downloadText != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = downloadText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun InterfaceFontSheet(
    expanded: Boolean,
    appearance: AppearanceSettings,
    importedFonts: List<File>,
    showColorPanel: Boolean,
    onDismiss: () -> Unit,
    onShowColorPanel: () -> Unit,
    onBackFromColor: () -> Unit,
    onSelectFont: (String) -> Unit,
    onSetTextColor: (Int) -> Unit,
    onSetFontScale: (Float) -> Unit,
    onImportFont: () -> Unit,
    onDeleteFont: (File) -> Unit,
) {
    ExpressiveMenuSheet(
        expanded = expanded,
        onDismissRequest = onDismiss,
        title = stringResource(
            if (showColorPanel) {
                R.string.settings_interface_font_color
            } else {
                R.string.settings_interface_font
            },
        ),
    ) {
        if (showColorPanel) {
            val currentArgb = appearance.interfaceTextColorArgb
            val followArgb = followingInterfaceColorArgb()
            val interfaceColors = InterfaceTextColor.entries
            val swatches = interfaceColorSwatches(currentArgb, followArgb)
            EditorColorPanel(
                swatches = swatches,
                argb = if (currentArgb == INTERFACE_TEXT_COLOR_FOLLOW_THEME) {
                    followArgb
                } else {
                    currentArgb
                },
                onPickSwatch = { swatch ->
                    // 按色块在列表中的位置回查档位，「跟随主题」色块只是借用未染色前景色预览。
                    val picked = interfaceColors.getOrNull(swatches.indexOf(swatch))
                    if (picked != null) {
                        onSetTextColor(picked.argb)
                    }
                },
                onApplyCustom = { argb ->
                    onSetTextColor(argb)
                },
                onBack = onBackFromColor,
            )
        } else {
            Text(
                text = stringResource(R.string.settings_interface_font_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
            // 界面字体只换界面文字，正文、章节标题、阅读页正文各自在排版面板里独立选字体。
            EditorFontSelector(
                fontId = appearance.fontId,
                importedFonts = importedFonts,
                onSelect = onSelectFont,
                onImportFont = onImportFont,
                onDeleteFont = onDeleteFont,
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            // 界面字号只缩放主题排版，正文与标题字号在写作台排版面板里单独调。
            ExpressiveStepperRow(
                label = stringResource(R.string.settings_interface_font_size),
                value = interfaceFontScaleLabel(appearance.interfaceFontScale),
                onDecrease = {
                    onSetFontScale(
                        quantizeFontScale(appearance.interfaceFontScale - INTERFACE_FONT_SCALE_STEP),
                    )
                },
                onIncrease = {
                    onSetFontScale(
                        quantizeFontScale(appearance.interfaceFontScale + INTERFACE_FONT_SCALE_STEP),
                    )
                },
                canDecrease = appearance.interfaceFontScale > INTERFACE_FONT_SCALE_MIN,
                canIncrease = appearance.interfaceFontScale < INTERFACE_FONT_SCALE_MAX,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onShowColorPanel() }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_interface_font_color),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = interfaceColorName(appearance.interfaceTextColorArgb),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(interfaceColorPreview(appearance.interfaceTextColorArgb)),
                )
                Spacer(modifier = Modifier.width(8.dp))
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
internal fun SyncSection(
    syncViewModel: SyncSettingsViewModel,
    syncDraft: SyncSettings,
    syncStatus: SyncStatus,
    lastSyncAt: Long,
) {
    Text(
        text = stringResource(R.string.settings_section_sync),
        style = MaterialTheme.typography.titleMedium,
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.settings_sync_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = syncDraft.serverUrl,
                onValueChange = syncViewModel::setServerUrl,
                label = { Text(text = stringResource(R.string.settings_sync_server)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = syncDraft.username,
                onValueChange = syncViewModel::setUsername,
                label = { Text(text = stringResource(R.string.settings_sync_username)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = syncDraft.password,
                onValueChange = syncViewModel::setPassword,
                label = { Text(text = stringResource(R.string.settings_sync_password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = syncDraft.fileName,
                onValueChange = syncViewModel::setFileName,
                label = { Text(text = stringResource(R.string.settings_sync_file)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val syncBusy = syncStatus is SyncStatus.Running
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = syncViewModel::testConnection,
                    enabled = !syncBusy,
                ) {
                    Text(text = stringResource(R.string.settings_sync_test))
                }
                Button(
                    onClick = syncViewModel::smartSync,
                    enabled = !syncBusy,
                ) {
                    Text(text = stringResource(R.string.settings_sync_now))
                }
                if (syncBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .size(16.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = syncViewModel::uploadLocal,
                    enabled = !syncBusy,
                ) {
                    Text(text = stringResource(R.string.settings_sync_upload))
                }
                TextButton(
                    onClick = syncViewModel::downloadRemote,
                    enabled = !syncBusy,
                ) {
                    Text(text = stringResource(R.string.settings_sync_download))
                }
            }
            val statusText = when (val state = syncStatus) {
                is SyncStatus.Idle -> null
                is SyncStatus.Running -> state.label
                is SyncStatus.Done -> state.message
                is SyncStatus.Failed -> state.message
            }
            if (statusText != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (syncStatus is SyncStatus.Failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (lastSyncAt <= 0L) {
                    stringResource(R.string.settings_sync_never)
                } else {
                    stringResource(
                        R.string.settings_sync_last,
                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                            .format(Date(lastSyncAt)),
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun TranslateSection(
    translateViewModel: TranslateSettingsViewModel,
    translateDraft: TranslateSettings,
    translateStatus: TranslateStatus,
) {
    Text(
        text = stringResource(R.string.settings_section_translate),
        style = MaterialTheme.typography.titleMedium,
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.settings_translate_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = translateDraft.endpoint,
                onValueChange = translateViewModel::setEndpoint,
                label = { Text(text = stringResource(R.string.settings_translate_endpoint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = translateDraft.model,
                onValueChange = translateViewModel::setModel,
                label = { Text(text = stringResource(R.string.settings_translate_model)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = translateDraft.apiKey,
                onValueChange = translateViewModel::setApiKey,
                label = { Text(text = stringResource(R.string.settings_translate_key)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = translateDraft.targetLanguage,
                onValueChange = translateViewModel::setTargetLanguage,
                label = { Text(text = stringResource(R.string.settings_translate_target)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = translateDraft.requestsPerMinute.toString(),
                onValueChange = translateViewModel::setRequestsPerMinute,
                label = { Text(text = stringResource(R.string.settings_translate_rpm)) },
                supportingText = {
                    Text(text = stringResource(R.string.settings_translate_rpm_hint))
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(4.dp))
            // 顶栏额度牌开关：默认开启；关掉后顶栏右下角不再画牌子，限速与排队照旧
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_translate_quota_chip),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.settings_translate_quota_chip_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = translateDraft.showQuotaChip,
                    onCheckedChange = translateViewModel::setShowQuotaChip,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            // 上下文窗口：默认 512K，调小就把整屏一刀的字数一起压下去
            OutlinedTextField(
                value = translateDraft.contextWindowTokens
                    .takeIf { it > 0 }
                    ?.toString()
                    .orEmpty(),
                onValueChange = translateViewModel::setContextWindowTokens,
                label = { Text(text = stringResource(R.string.settings_translate_context_window)) },
                supportingText = {
                    Text(text = stringResource(R.string.settings_translate_context_window_hint))
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            // 最大输出：默认 65,536，直接当 max_tokens 发；服务端不认时客户端自动撤掉重发
            OutlinedTextField(
                value = translateDraft.maxOutputTokens
                    .takeIf { it > 0 }
                    ?.toString()
                    .orEmpty(),
                onValueChange = translateViewModel::setMaxOutputTokens,
                label = { Text(text = stringResource(R.string.settings_translate_max_output)) },
                supportingText = {
                    Text(text = stringResource(R.string.settings_translate_max_output_hint))
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            val translateBusy = translateStatus is TranslateStatus.Running ||
                translateStatus is TranslateStatus.Queued
            Spacer(modifier = Modifier.height(8.dp))
            // 风格要求可编辑：只换语气、称呼、术语，分行与段数的格式约束由客户端写死，改不到
            OutlinedTextField(
                value = translateDraft.stylePrompt,
                onValueChange = translateViewModel::setStylePrompt,
                label = { Text(text = stringResource(R.string.settings_translate_style)) },
                // 默认要求本身已经填在框里，这里只说明哪些写得到、哪些写不到
                supportingText = {
                    Text(text = stringResource(R.string.settings_translate_style_hint))
                },
                minLines = 3,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                onClick = translateViewModel::resetStylePrompt,
                enabled = translateDraft.stylePrompt.trim() != TranslateSettings.DEFAULT_STYLE_PROMPT,
            ) {
                Text(text = stringResource(R.string.settings_translate_style_reset))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = translateViewModel::saveAndTest,
                    enabled = !translateBusy,
                ) {
                    Text(text = stringResource(R.string.settings_translate_test))
                }
                if (translateBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .size(16.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            val translateStatusText = when (val state = translateStatus) {
                is TranslateStatus.Idle -> null
                is TranslateStatus.Running -> stringResource(R.string.settings_translate_running)
                is TranslateStatus.Queued -> stringResource(
                    R.string.settings_translate_queued,
                    state.waitSeconds,
                )
                is TranslateStatus.Done -> state.message
                is TranslateStatus.Failed -> state.message
            }
            if (translateStatusText != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = translateStatusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (translateStatus is TranslateStatus.Failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))
            val cacheStats by translateViewModel.cacheStats.collectAsStateWithLifecycle()
            val cacheCleared by translateViewModel.cacheCleared.collectAsStateWithLifecycle()
            val (cacheChars, cacheCount) = cacheStats
            var confirmClearCache by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { translateViewModel.refreshCacheStats() }
            Text(
                text = if (cacheCleared) {
                    stringResource(R.string.settings_translate_cache_cleared)
                } else {
                    stringResource(R.string.settings_translate_cache_hint, cacheChars, cacheCount)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(
                onClick = { confirmClearCache = true },
                enabled = cacheCount > 0,
            ) {
                Text(
                    text = stringResource(R.string.settings_translate_cache_clear),
                    color = if (cacheCount > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (confirmClearCache) {
                ExpressiveAlertDialog(
                    onDismissRequest = { confirmClearCache = false },
                    title = { Text(text = stringResource(R.string.settings_translate_cache_clear)) },
                    text = { Text(text = stringResource(R.string.settings_translate_cache_clear_confirm)) },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirmClearCache = false
                                translateViewModel.clearCache()
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.settings_translate_cache_clear),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmClearCache = false }) {
                            Text(text = stringResource(R.string.action_cancel))
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun ThemeSheet(
    expanded: Boolean,
    appearance: AppearanceSettings,
    onDismiss: () -> Unit,
    onSelectMode: (ThemeMode) -> Unit,
    onSelectPalette: (ThemePalette) -> Unit,
) {
    ExpressiveMenuSheet(
        expanded = expanded,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.settings_theme),
    ) {
        ThemeMode.entries.forEach { mode ->
            ExpressiveSheetChoiceRow(
                label = stringResource(modeLabelRes(mode)),
                selected = appearance.mode == mode,
                onClick = { onSelectMode(mode) },
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.settings_theme_palette),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
        )
        ThemePalette.entries.forEach { palette ->
            ExpressiveSheetChoiceRow(
                label = stringResource(paletteLabelRes(palette)),
                selected = appearance.palette == palette,
                onClick = { onSelectPalette(palette) },
            )
        }
    }
}
