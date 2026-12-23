package com.Yunmeng.love.feature.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.BuildConfig
import com.Yunmeng.love.R
import com.Yunmeng.love.core.update.UpdateInstaller
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar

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
                }
            }
        }
    }
}
