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
import com.Yunmeng.love.core.theme.INTERFACE_FONT_SCALE_MAX
import com.Yunmeng.love.core.theme.INTERFACE_FONT_SCALE_MIN
import com.Yunmeng.love.core.theme.INTERFACE_FONT_SCALE_STEP
import com.Yunmeng.love.core.theme.INTERFACE_TEXT_COLOR_FOLLOW_THEME
import com.Yunmeng.love.core.theme.InterfaceTextColor
import com.Yunmeng.love.core.theme.ThemeMode
import com.Yunmeng.love.core.theme.ThemePalette
import com.Yunmeng.love.core.update.UpdateInstaller
import com.Yunmeng.love.feature.editor.EditorColorPanel
import com.Yunmeng.love.feature.editor.EditorFontSelector
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow
import com.Yunmeng.love.ui.ExpressiveStepperRow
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
                )
            }
        },
    )
    val appearance by appearanceViewModel.settings.collectAsStateWithLifecycle()
    var showThemeSheet by remember { mutableStateOf(false) }
    var showFontSheet by remember { mutableStateOf(false) }
    // 界面字体颜色在同一个底部面板里切换成取色内容，不叠第二层面板
    var showInterfaceColor by remember { mutableStateOf(false) }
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
                    appearanceViewModel.setInterfaceFont(EditorFontCatalog.idOf(imported))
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

    LaunchedEffect(Unit) {
        crashRecords = CrashArchive.records(context)
    }

    if (showCrashDialog) {
        CrashLogDialog(
            records = crashRecords,
            onClear = {
                CrashArchive.clear(context)
                crashRecords = CrashArchive.records(context)
            },
            onDismiss = { showCrashDialog = false },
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
                    AppearanceSection(
                        appearance = appearance,
                        onThemeClick = { showThemeSheet = true },
                        onFontClick = { showFontSheet = true },
                    )
                    UpdateSection(
                        updateState = updateState,
                        downloadState = downloadState,
                        onCheckUpdate = viewModel::checkForUpdate,
                        onDownloadAndInstall = viewModel::downloadAndInstall,
                    )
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
                    CrashSection(
                        records = crashRecords,
                        onOpen = { showCrashDialog = true },
                    )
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
            InterfaceFontSheet(
                expanded = showFontSheet,
                appearance = appearance,
                importedFonts = importedFonts,
                showColorPanel = showInterfaceColor,
                onDismiss = {
                    showFontSheet = false
                    showInterfaceColor = false
                },
                onShowColorPanel = { showInterfaceColor = true },
                onBackFromColor = { showInterfaceColor = false },
                onSelectFont = appearanceViewModel::setInterfaceFont,
                onSetTextColor = appearanceViewModel::setInterfaceTextColor,
                onSetFontScale = appearanceViewModel::setInterfaceFontScale,
                onImportFont = {
                    fontImportLauncher.launch(
                        arrayOf("font/ttf", "font/otf", "font/ttc", "application/octet-stream"),
                    )
                },
                onDeleteFont = { file ->
                    val id = EditorFontCatalog.idOf(file)
                    if (appearance.fontId == id) {
                        appearanceViewModel.setInterfaceFont(EditorFontCatalog.SYSTEM_FONT_ID)
                    } else {
                        fontScope.launch(Dispatchers.IO) {
                            EditorFontCatalog.deleteFont(context, id)
                            withContext(Dispatchers.Main) { fontLibraryVersion++ }
                        }
                    }
                },
            )
        }
    }
}
