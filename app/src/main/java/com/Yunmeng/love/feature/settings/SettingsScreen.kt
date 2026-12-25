package com.Yunmeng.love.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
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
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.core.editor.EditorTextColor
import com.Yunmeng.love.core.reader.ReaderStyle
import com.Yunmeng.love.core.theme.ThemeMode
import com.Yunmeng.love.core.theme.ThemePalette
import com.Yunmeng.love.core.update.UpdateInstaller
import com.Yunmeng.love.feature.editor.EditorColorPanel
import com.Yunmeng.love.feature.editor.EditorColorSwatch
import com.Yunmeng.love.feature.editor.EditorFontSelector
import com.Yunmeng.love.feature.editor.labelRes
import com.Yunmeng.love.feature.editor.toColor
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveAlertDialog
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow
import com.Yunmeng.love.ui.ExpressiveSwitchRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val viewModel: SettingsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    updateInstaller = UpdateInstaller(context.applicationContext),
                    currentVersionName = BuildConfig.VERSION_NAME,
                )
            }
        },
    )
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()

    val application = context.applicationContext as YunmengApplication
    val appearanceViewModel: AppearanceViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                AppearanceViewModel(
                    preferences = application.container.themePreferences,
                    editorPreferences = application.container.editorPreferences,
                    readerPreferences = application.container.readerPreferences,
                )
            }
        },
    )
    val appearance by appearanceViewModel.settings.collectAsStateWithLifecycle()
    var showThemeSheet by remember { mutableStateOf(false) }
    var showFontSheet by remember { mutableStateOf(false) }
    // 全局字体面板内再切一层取色面板，避免叠第二层底部面板。
    var showFontColorPanel by remember { mutableStateOf(false) }
    // 导入/删除字体后刷新已导入列表，与写作台字体选择器保持同一份目录。
    var fontLibraryVersion by remember { mutableStateOf(0) }
    val importedFonts = remember(context, fontLibraryVersion) {
        EditorFontCatalog.importedFonts(context)
    }
    val fontScope = rememberCoroutineScope()
    val fontImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        fontScope.launch(Dispatchers.IO) {
            val imported = EditorFontCatalog.importFont(context, uri)
            withContext(Dispatchers.Main) {
                if (imported != null) {
                    fontLibraryVersion++
                    appearanceViewModel.setGlobalFont(EditorFontCatalog.idOf(imported))
                }
            }
        }
    }
    val syncViewModel: SyncSettingsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SyncSettingsViewModel(
                    engine = application.container.syncEngine,
                    preferences = application.container.syncPreferences,
                    deviceName = android.os.Build.MODEL ?: "Android",
                )
            }
        },
    )
    val syncDraft by syncViewModel.draft.collectAsStateWithLifecycle()
    val syncStatus by syncViewModel.status.collectAsStateWithLifecycle()
    val lastSyncAt by syncViewModel.lastSyncAt.collectAsStateWithLifecycle()

    val translateViewModel: TranslateSettingsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                TranslateSettingsViewModel(
                    preferences = application.container.translatePreferences,
                    client = application.container.translateClient,
                )
            }
        },
    )
    val translateDraft by translateViewModel.draft.collectAsStateWithLifecycle()
    val translateStatus by translateViewModel.status.collectAsStateWithLifecycle()

    var crashRecords by remember { mutableStateOf<List<CrashArchive.Record>>(emptyList()) }
    var showCrashDialog by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        crashRecords = CrashArchive.records(context)
    }

    if (showCrashDialog) {
        ExpressiveAlertDialog(
            onDismissRequest = {
                showCrashDialog = false
                confirmClear = false
            },
            title = { Text(text = stringResource(R.string.settings_crash_log_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (crashRecords.isEmpty()) {
                        Text(
                            text = stringResource(R.string.settings_crash_log_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    crashRecords.forEachIndexed { index, record ->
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
                            val dump = crashRecords.joinToString("\n\n") {
                                it.timeLabel + "\n" + it.content
                            }
                            val clipboard = context.getSystemService(
                                android.content.Context.CLIPBOARD_SERVICE,
                            ) as? android.content.ClipboardManager
                            clipboard?.setPrimaryClip(
                                android.content.ClipData.newPlainText("crash", dump),
                            )
                        },
                        enabled = crashRecords.isNotEmpty(),
                    ) {
                        Text(text = stringResource(R.string.settings_crash_log_copy))
                    }
                    TextButton(
                        onClick = {
                            showCrashDialog = false
                            confirmClear = false
                        },
                    ) {
                        Text(text = stringResource(R.string.settings_crash_log_close))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (crashRecords.isNotEmpty()) {
                            if (confirmClear) {
                                CrashArchive.clear(context)
                                crashRecords = CrashArchive.records(context)
                                confirmClear = false
                            } else {
                                confirmClear = true
                            }
                        }
                    },
                    enabled = crashRecords.isNotEmpty(),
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

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.settings_title),
                onBack = onBack,
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Column(
                    modifier = Modifier
                        .padding(innerPadding)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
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
                                    .clickable { showThemeSheet = true }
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
                                    .clickable { showFontSheet = true }
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_global_font),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = globalFontName(context, appearance.fontId),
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
                                    onClick = viewModel::checkForUpdate,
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
                                        onClick = viewModel::downloadAndInstall,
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
                            val translateBusy = translateStatus is TranslateStatus.Running ||
                                translateStatus is TranslateStatus.Queued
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
                        }
                    }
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
                                    text = if (crashRecords.isEmpty()) {
                                        stringResource(R.string.settings_crash_log_empty)
                                    } else {
                                        stringResource(
                                            R.string.settings_crash_log_count,
                                            crashRecords.size,
                                            crashRecords.first().timeLabel,
                                        )
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = { showCrashDialog = true },
                                enabled = crashRecords.isNotEmpty(),
                            ) {
                                Text(text = stringResource(R.string.settings_crash_log_view))
                            }
                        }
                    }
                }
            }
            ExpressiveMenuSheet(
                expanded = showThemeSheet,
                onDismissRequest = { showThemeSheet = false },
                title = stringResource(R.string.settings_theme),
            ) {
                ThemeMode.entries.forEach { mode ->
                    ExpressiveSheetChoiceRow(
                        label = stringResource(modeLabelRes(mode)),
                        selected = appearance.mode == mode,
                        onClick = { appearanceViewModel.setMode(mode) },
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
                        onClick = { appearanceViewModel.setPalette(palette) },
                    )
                }
            }
            ExpressiveMenuSheet(
                expanded = showFontSheet,
                onDismissRequest = {
                    showFontSheet = false
                    showFontColorPanel = false
                },
                title = stringResource(R.string.settings_global_font),
            ) {
                Text(
                    text = stringResource(R.string.settings_global_font_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
                val editorStyle by appearanceViewModel.editorStyle.collectAsStateWithLifecycle()
                val readerStyle by appearanceViewModel.readerStyle.collectAsStateWithLifecycle()
                val themeTextColor = MaterialTheme.colorScheme.onSurface
                if (showFontColorPanel) {
                    // 颜色面板与字体列表共用同一底部面板，返回时切回字体设置。
                    val followThemeArgb =
                        EditorTextColor.Theme.toColor(themeTextColor, editorStyle.textColorCustomArgb).toArgb()
                    key(appearance.fontId, editorStyle.textColor) {
                        EditorColorPanel(
                            swatches = listOf(
                                EditorColorSwatch(
                                    label = stringResource(R.string.settings_font_color_follow_theme),
                                    argb = followThemeArgb,
                                    selected = editorStyle.textColor == EditorTextColor.Theme &&
                                        readerStyle.fontColorArgb == ReaderStyle.COLOR_FOLLOW_THEME,
                                ),
                            ) + EditorTextColor.entries
                                .filter { it != EditorTextColor.Theme && it != EditorTextColor.Custom }
                                .map { entry ->
                                    EditorColorSwatch(
                                        label = context.getString(entry.labelRes()),
                                        argb = entry.toColor(themeTextColor, editorStyle.textColorCustomArgb).toArgb(),
                                        selected = editorStyle.textColor == entry,
                                    )
                                },
                            argb = editorStyle.textColor
                                .toColor(themeTextColor, editorStyle.textColorCustomArgb)
                                .toArgb(),
                            onPickSwatch = { swatch ->
                                if (swatch.argb == followThemeArgb) {
                                    appearanceViewModel.resetGlobalFontColor()
                                } else {
                                    appearanceViewModel.setGlobalFontColor(swatch.argb)
                                }
                            },
                            onApplyCustom = { argb -> appearanceViewModel.setGlobalFontColor(argb) },
                            onBack = { showFontColorPanel = false },
                        )
                    }
                } else {
                    EditorFontSelector(
                        fontId = appearance.fontId,
                        importedFonts = importedFonts,
                        onSelect = { appearanceViewModel.setGlobalFont(it) },
                        onImportFont = {
                            fontImportLauncher.launch(
                                arrayOf("font/ttf", "font/otf", "font/ttc", "application/octet-stream"),
                            )
                        },
                        onDeleteFont = { file ->
                            val id = EditorFontCatalog.idOf(file)
                            if (appearance.fontId == id) {
                                appearanceViewModel.setGlobalFont(EditorFontCatalog.SYSTEM_FONT_ID)
                            }
                            fontScope.launch(Dispatchers.IO) {
                                EditorFontCatalog.deleteFont(context, id)
                                withContext(Dispatchers.Main) { fontLibraryVersion++ }
                            }
                        },
                    )
                    // 字号：写作台与阅读页共用一个值，拖动时只预览，松手才落库。
                    var fontSizePreview by remember(editorStyle.fontSizeSp) {
                        mutableStateOf(editorStyle.fontSizeSp.toFloat())
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_global_font_size),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(
                                R.string.settings_global_font_size_value,
                                fontSizePreview.toInt(),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Slider(
                        value = fontSizePreview,
                        onValueChange = { fontSizePreview = it },
                        onValueChangeFinished = {
                            appearanceViewModel.setGlobalFontSize(fontSizePreview.toInt())
                        },
                        valueRange = EditorStyle.MIN_FONT_SIZE.toFloat()..EditorStyle.MAX_FONT_SIZE.toFloat(),
                        steps = EditorStyle.MAX_FONT_SIZE - EditorStyle.MIN_FONT_SIZE - 1,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    val fontColorRowArgb = editorStyle.textColor
                        .toColor(themeTextColor, editorStyle.textColorCustomArgb)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showFontColorPanel = true }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_global_font_color),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(editorStyle.textColor.labelRes()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(fontColorRowArgb)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@androidx.annotation.StringRes
private fun modeLabelRes(mode: ThemeMode): Int = when (mode) {
    ThemeMode.System -> R.string.settings_theme_system
    ThemeMode.Light -> R.string.settings_theme_light
    ThemeMode.Dark -> R.string.settings_theme_dark
}

@androidx.annotation.StringRes
private fun paletteLabelRes(palette: ThemePalette): Int = when (palette) {
    ThemePalette.Cloud -> R.string.settings_theme_palette_cloud
    ThemePalette.Bamboo -> R.string.settings_theme_palette_bamboo
    ThemePalette.Ocean -> R.string.settings_theme_palette_ocean
    ThemePalette.Sunset -> R.string.settings_theme_palette_sunset
    ThemePalette.Ink -> R.string.settings_theme_palette_ink
    ThemePalette.Sakura -> R.string.settings_theme_palette_sakura
    ThemePalette.Amber -> R.string.settings_theme_palette_amber
    ThemePalette.Pine -> R.string.settings_theme_palette_pine
    ThemePalette.Glacier -> R.string.settings_theme_palette_glacier
    ThemePalette.Plum -> R.string.settings_theme_palette_plum
    ThemePalette.Coral -> R.string.settings_theme_palette_coral
    ThemePalette.Moss -> R.string.settings_theme_palette_moss
    ThemePalette.Iris -> R.string.settings_theme_palette_iris
    ThemePalette.Jade -> R.string.settings_theme_palette_jade
    ThemePalette.Cocoa -> R.string.settings_theme_palette_cocoa
    ThemePalette.Mint -> R.string.settings_theme_palette_mint
    ThemePalette.Wine -> R.string.settings_theme_palette_wine
    ThemePalette.Copper -> R.string.settings_theme_palette_copper
    ThemePalette.Slate -> R.string.settings_theme_palette_slate
    ThemePalette.Lilac -> R.string.settings_theme_palette_lilac
    ThemePalette.Sepia -> R.string.settings_theme_palette_sepia
    ThemePalette.Peach -> R.string.settings_theme_palette_peach
    ThemePalette.Indigo -> R.string.settings_theme_palette_indigo
    ThemePalette.Fern -> R.string.settings_theme_palette_fern
    ThemePalette.Cobalt -> R.string.settings_theme_palette_cobalt
    ThemePalette.Olive -> R.string.settings_theme_palette_olive
    ThemePalette.Cherry -> R.string.settings_theme_palette_cherry
    ThemePalette.Aurora -> R.string.settings_theme_palette_aurora
    ThemePalette.Graphite -> R.string.settings_theme_palette_graphite
    ThemePalette.Honey -> R.string.settings_theme_palette_honey
    ThemePalette.Quartz -> R.string.settings_theme_palette_quartz
    ThemePalette.Sandalwood -> R.string.settings_theme_palette_sandalwood
}

/** 全局字体的展示名：系统字体走字符串资源，导入字体显示文件名。 */
private fun globalFontName(context: android.content.Context, fontId: String): String =
    EditorFontCatalog.fileForId(context, fontId)?.nameWithoutExtension
        ?: context.getString(R.string.editor_style_font_system)
