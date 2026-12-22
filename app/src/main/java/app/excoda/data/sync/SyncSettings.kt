package app.excoda.data.sync

import app.excoda.data.settings.AppSettingValue
import app.excoda.data.settings.AppSettings
import app.excoda.data.settings.StringCodec
import app.excoda.data.settings.toEncoded

data class SyncSettings(
    val server: String = "",
    val username: String = "",
    val password: String = "",
    val remoteFolder: String = "",
    val localFolder: String = "",
) {
    val usable: Boolean
        get() = server.isNotBlank() &&
            remoteFolder.isNotBlank() &&
            username.isNotBlank() &&
            localFolder.isNotBlank()
}

internal suspend fun readSyncSettings(store: AppSettings): SyncSettings = SyncSettingsRegistry.read(
    store.readAll(SyncSettingsRegistry.SECTION_ID, SyncSettingsRegistry.values),
)

object SyncSettingsRegistry {
    const val SECTION_ID = "sync"

    val SERVER = AppSettingValue("server", StringCodec)
    val USERNAME = AppSettingValue("username", StringCodec)
    val PASSWORD = AppSettingValue("password", StringCodec)
    val REMOTE_FOLDER = AppSettingValue("remoteFolder", StringCodec)
    val LOCAL_FOLDER = AppSettingValue("localFolder", StringCodec)

    val values: List<AppSettingValue<*>> = listOf(
        SERVER,
        USERNAME,
        PASSWORD,
        REMOTE_FOLDER,
        LOCAL_FOLDER,
    )

    fun encode(settings: SyncSettings): List<Pair<AppSettingValue<*>, String>> = listOf(
        SERVER toEncoded settings.server,
        USERNAME toEncoded settings.username,
        PASSWORD toEncoded settings.password,
        REMOTE_FOLDER toEncoded settings.remoteFolder,
        LOCAL_FOLDER toEncoded settings.localFolder,
    )

    fun read(stored: Map<String, Any>): SyncSettings {
        val base = SyncSettings()
        return base.copy(
            server = stored[SERVER.id] as? String ?: base.server,
            username = stored[USERNAME.id] as? String ?: base.username,
            password = stored[PASSWORD.id] as? String ?: base.password,
            remoteFolder = stored[REMOTE_FOLDER.id] as? String ?: base.remoteFolder,
            localFolder = stored[LOCAL_FOLDER.id] as? String ?: base.localFolder,
        )
    }
}
