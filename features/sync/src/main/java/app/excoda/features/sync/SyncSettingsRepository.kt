package app.excoda.features.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.syncSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sync_settings"
)

data class SyncSettings(
    val name: String = "",
    val password: String = "",
    val serverName: String = "",
    val remoteFolder: String = "",
    val localFolder: String = ""
)

@Singleton
class SyncSettingsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val dataStore = context.syncSettingsDataStore

    private val nameKey = stringPreferencesKey("sync_name")
    private val passwordKey = stringPreferencesKey("sync_password")
    private val serverNameKey = stringPreferencesKey("sync_server_name")
    private val remoteFolderKey = stringPreferencesKey("sync_remote_folder")
    private val localFolderKey = stringPreferencesKey("sync_local_folder")

    val settings: Flow<SyncSettings> = dataStore.data.map { preferences ->
        SyncSettings(
            name = preferences[nameKey] ?: "",
            password = preferences[passwordKey] ?: "",
            serverName = preferences[serverNameKey] ?: "",
            remoteFolder = preferences[remoteFolderKey] ?: "",
            localFolder = preferences[localFolderKey] ?: ""
        )
    }

    suspend fun updateSettings(settings: SyncSettings) {
        dataStore.edit { preferences ->
            preferences[nameKey] = settings.name
            preferences[passwordKey] = settings.password
            preferences[serverNameKey] = settings.serverName
            preferences[remoteFolderKey] = settings.remoteFolder
            preferences[localFolderKey] = settings.localFolder
        }
    }
}