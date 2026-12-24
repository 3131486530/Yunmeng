package com.Yunmeng.love.core.sync

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 云同步配置，持久化在 DataStore。密码仅存在应用私有目录。 */
data class SyncSettings(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val fileName: String = WebDavClient.Config.DEFAULT_FILE_NAME,
    val lastSyncAt: Long = 0L,
    val lastSyncSummary: String = "",
) {
    val configured: Boolean
        get() = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()

    fun toConfig(): WebDavClient.Config = WebDavClient.Config(
        baseUrl = serverUrl,
        username = username,
        password = password,
        fileName = fileName.ifBlank { WebDavClient.Config.DEFAULT_FILE_NAME },
    )
}

private val Context.syncDataStore by preferencesDataStore(name = "sync_preferences")

private val KEY_SERVER_URL = stringPreferencesKey("server_url")
private val KEY_USERNAME = stringPreferencesKey("username")
private val KEY_PASSWORD = stringPreferencesKey("password")
private val KEY_FILE_NAME = stringPreferencesKey("file_name")
private val KEY_LAST_SYNC_AT = longPreferencesKey("last_sync_at")
private val KEY_LAST_SUMMARY = stringPreferencesKey("last_sync_summary")

class SyncPreferences(private val context: Context) {

    val settings: Flow<SyncSettings> = context.syncDataStore.data.map { prefs ->
        SyncSettings(
            serverUrl = prefs[KEY_SERVER_URL].orEmpty(),
            username = prefs[KEY_USERNAME].orEmpty(),
            password = prefs[KEY_PASSWORD].orEmpty(),
            fileName = prefs[KEY_FILE_NAME] ?: WebDavClient.Config.DEFAULT_FILE_NAME,
            lastSyncAt = prefs[KEY_LAST_SYNC_AT] ?: 0L,
            lastSyncSummary = prefs[KEY_LAST_SUMMARY].orEmpty(),
        )
    }

    suspend fun save(settings: SyncSettings) {
        context.syncDataStore.edit { prefs ->
            prefs[KEY_SERVER_URL] = settings.serverUrl.trim()
            prefs[KEY_USERNAME] = settings.username.trim()
            prefs[KEY_PASSWORD] = settings.password
            prefs[KEY_FILE_NAME] = settings.fileName.trim().ifBlank {
                WebDavClient.Config.DEFAULT_FILE_NAME
            }
        }
    }

    suspend fun recordSync(at: Long, summary: String) {
        context.syncDataStore.edit { prefs ->
            prefs[KEY_LAST_SYNC_AT] = at
            prefs[KEY_LAST_SUMMARY] = summary
        }
    }
}
