package app.excoda.legacy

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room3.withWriteTransaction
import app.excoda.data.db.ExcodaDatabase
import app.excoda.data.db.ScoreEntity
import app.excoda.data.db.TabEntity
import app.excoda.data.files.ScoreFileNameParser
import app.excoda.data.settings.BooleanCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LegacyImport @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: ExcodaDatabase,
) {
    private val legacyStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val legacyStores = mutableMapOf<String, DataStore<Preferences>>()

    suspend fun run(): Boolean = withContext(Dispatchers.IO) {
        try {
            if (database.appSettingDao().readValue(DONE_KEY) == null) {
                importRemaining()
            }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (expected: Exception) {
            Log.w(TAG, "the legacy import failed at the database; the next launch retries", expected)
            false
        }
    }

    private suspend fun importRemaining() {
        val appSettingDao = database.appSettingDao()
        val appStatePrefs = readLegacyStore(APP_STATE_STORE)
        val globalPrefs = readLegacyStore(GLOBAL_SETTINGS_STORE)
        val syncPrefs = readLegacyStore(SYNC_SETTINGS_STORE)
        val fileSettingsPrefs = readLegacyStore(EXCODA_SETTINGS_STORE)
        val appState = (appStatePrefs.stringKeyedMap()[APP_STATE_KEY] as? String)?.let(LegacyJson::parseAppState)
        val stores = listOf(appStatePrefs, globalPrefs, syncPrefs, fileSettingsPrefs)
        if (stores.all { it == null }) {
            appSettingDao.upsert(DONE_KEY, DONE_VALUE)
            return
        }
        database.withWriteTransaction {
            appState?.let { importAppState(it, fileSettingsPrefs) }
            LegacyGlobalRows.of(globalPrefs.stringKeyedMap()).forEach { (key, value) ->
                appSettingDao.upsert(key, value)
            }
            LegacySyncRows.of(syncPrefs.stringKeyedMap()).forEach { (key, value) ->
                appSettingDao.upsert(key, value)
            }
            appSettingDao.upsert(DONE_KEY, DONE_VALUE)
        }
    }

    private suspend fun importAppState(state: LegacyAppState, fileSettingsPrefs: Preferences?) {
        val tabDao = database.tabDao()
        val scoreDao = database.scoreDao()
        val stateDao = database.launcherStateDao()
        val createdAt = System.currentTimeMillis()
        val tabIds = mutableMapOf<String, Long>()
        val importedUris = mutableSetOf<String>()
        state.tabs.forEachIndexed { position, tab ->
            val tabId = tabDao.insertTab(TabEntity(name = tab.name, position = position, createdAt = createdAt))
            tabIds[tab.id] = tabId
            scoreDao.insertScores(
                tab.files.mapIndexed { filePosition, file ->
                    val parsed = ScoreFileNameParser.parse(file.fileName)
                    ScoreEntity(
                        tabId = tabId,
                        name = parsed.display,
                        extension = parsed.extension,
                        fileUri = file.uri,
                        position = filePosition,
                    )
                },
            )
            importedUris += tab.files.map { it.uri }
            stateDao.upsertTabPosition(tabId, tab.scrollIndex, tab.scrollOffset)
            tab.files.firstOrNull { it.id == tab.lastOpenedFileId }?.let { lastOpened ->
                scoreDao.scoresInTab(tabId).firstOrNull { it.fileUri == lastOpened.uri }?.let { score ->
                    stateDao.upsertLastOpened(tabId, score.id)
                }
            }
        }
        val selectedTabId = state.tabs.firstOrNull { it.id == state.activeTabId }?.let { tabIds[it.id] }
        stateDao.upsert(
            selectedTabId = selectedTabId,
            tabRowFirstIndex = state.tabScrollIndex,
            tabRowFirstOffset = state.tabScrollOffset,
        )
        importReaderFileSettings(fileSettingsPrefs, importedUris)
    }

    private suspend fun importReaderFileSettings(fileSettingsPrefs: Preferences?, uris: Set<String>) {
        if (fileSettingsPrefs == null || uris.isEmpty()) return
        val legacy = fileSettingsPrefs.asMap()
            .mapNotNull { (key, value) -> (value as? String)?.let { key.name to it } }
            .toMap()
        val readerDao = database.readerFileSettingDao()
        uris.forEach { uri ->
            val fileId = LegacyFileId.of(uri)
            val module = legacy["$fileId:$ALPHATAB_MODULE"]?.let(LegacyJson::parseAlphaTabModule)
            val track = legacy.trackFor(fileId, module?.selectedTrackIndex)?.let(LegacyJson::parseAlphaTabTrack)
            LegacyAlphaTabRows.of(module, track).forEach { (key, value) ->
                readerDao.upsertGated(uri, key, value)
            }
            legacy["$fileId:$PDF_MODULE"]?.let(LegacyJson::parsePdf)?.let { pdf ->
                LegacyPdfRows.of(pdf).forEach { (key, value) ->
                    readerDao.upsertGated(uri, key, value)
                }
            }
        }
    }

    private suspend fun readLegacyStore(name: String): Preferences? {
        val file = File(context.filesDir, "datastore/$name.preferences_pb")
        if (!file.exists()) return null
        val dataStore = synchronized(legacyStores) {
            legacyStores.getOrPut(name) {
                PreferenceDataStoreFactory.create(scope = legacyStoreScope, produceFile = { file })
            }
        }
        return try {
            dataStore.data.first()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (expected: Exception) {
            Log.w(TAG, "the legacy $name store could not be read; it is skipped", expected)
            null
        }
    }

    private fun Map<String, String>.trackFor(fileId: String, selectedTrackIndex: Int?): String? {
        val prefix = "$fileId:$ALPHATAB_MODULE:track"
        val trackKeys = keys.filter { it.startsWith(prefix) }
        val selected = selectedTrackIndex
            ?.let { index -> trackKeys.firstOrNull { it.removePrefix(prefix) == index.toString() } }
            ?: trackKeys.singleOrNull()
        return selected?.let { this[it] }
    }

    private fun Preferences?.stringKeyedMap(): Map<String, Any> = this?.asMap()?.mapKeys { it.key.name }.orEmpty()

    private companion object {
        const val TAG = "LegacyImport"
        const val DONE_KEY = "legacy_import.done"
        val DONE_VALUE = BooleanCodec.encode(true)
        const val APP_STATE_STORE = "app_state"
        const val GLOBAL_SETTINGS_STORE = "global_settings"
        const val SYNC_SETTINGS_STORE = "sync_settings"
        const val EXCODA_SETTINGS_STORE = "excoda_settings"
        const val APP_STATE_KEY = "app_state"
        const val ALPHATAB_MODULE = "AlphaTab"
        const val PDF_MODULE = "NativePdf"
    }
}
