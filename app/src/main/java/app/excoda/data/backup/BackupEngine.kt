package app.excoda.data.backup

import android.util.Log
import androidx.room3.withWriteTransaction
import app.excoda.data.db.ExcodaDatabase
import app.excoda.data.updates.InstalledVersion
import app.excoda.data.updates.isNewerVersion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

private const val TAG = "DatabaseBackupEngine"

sealed interface ExportOutcome {
    data object Done : ExportOutcome
    data object Failed : ExportOutcome
}

enum class RefusalReason {
    Unreadable,
    Malformed,
    UnknownFormat,
    BadVersion,
    NewerVersion,
}

sealed interface ImportReadResult {
    data class Validated(val file: BackupFile) : ImportReadResult
    data class Refused(val reason: RefusalReason) : ImportReadResult
}

enum class ApplyOutcome {
    Done,
    Failed,
}

interface BackupEngine {
    suspend fun exportTo(stream: OutputStream): ExportOutcome
    suspend fun readBackup(stream: InputStream): ImportReadResult
    suspend fun applyBackup(file: BackupFile): ApplyOutcome
}

class DatabaseBackupEngine(
    private val database: ExcodaDatabase,
    private val installedVersion: InstalledVersion,
    private val json: Json,
) : BackupEngine {
    @Suppress("TooGenericExceptionCaught")
    override suspend fun exportTo(stream: OutputStream): ExportOutcome = withContext(Dispatchers.IO) {
        val versionName = installedVersion.versionName()
        if (versionName == null || !readsAsAppVersion(versionName)) {
            return@withContext ExportOutcome.Failed
        }
        try {
            val file = BackupFile(
                formatVersion = BackupFile.FORMAT_VERSION,
                appVersionName = versionName,
                tabs = database.tabDao().readAllRows(),
                scores = database.scoreDao().readAllRows(),
                launcherState = database.launcherStateDao().read(),
                tabStates = database.launcherStateDao().readAllTabStates(),
                readerFileSettings = database.readerFileSettingDao().readAllRows(),
                pdfInk = database.pdfInkDao().readAllRows(),
                alphaTabInk = database.alphaTabInkDao().readAllRows(),
                pdfTextNotes = database.pdfTextNoteDao().readAllRows(),
                pdfPageCrops = database.pdfPageCropDao().readAllRows(),
                appSettings = database.appSettingDao().readAllRows(),
            )
            val text = json.encodeToString(file)
            stream.use { out -> out.write(text.toByteArray(Charsets.UTF_8)) }
            ExportOutcome.Done
        } catch (e: CancellationException) {
            throw e
        } catch (expected: Exception) {
            Log.w(TAG, "backup export failed", expected)
            ExportOutcome.Failed
        }
    }

    @Suppress("TooGenericExceptionCaught")
    override suspend fun readBackup(stream: InputStream): ImportReadResult = withContext(Dispatchers.IO) {
        val current = installedVersion.versionName()
        if (current == null || !readsAsAppVersion(current)) {
            return@withContext ImportReadResult.Refused(RefusalReason.BadVersion)
        }
        val text = try {
            stream.use { input -> input.readBytes() }.decodeToString()
        } catch (e: CancellationException) {
            throw e
        } catch (expected: Exception) {
            Log.w(TAG, "backup read failed", expected)
            return@withContext ImportReadResult.Refused(RefusalReason.Unreadable)
        }
        val file = try {
            json.decodeFromString<BackupFile>(text)
        } catch (e: CancellationException) {
            throw e
        } catch (expected: Exception) {
            Log.w(TAG, "backup decode failed", expected)
            return@withContext ImportReadResult.Refused(RefusalReason.Malformed)
        }
        if (file.formatVersion != BackupFile.FORMAT_VERSION) {
            return@withContext ImportReadResult.Refused(RefusalReason.UnknownFormat)
        }
        if (!readsAsAppVersion(file.appVersionName)) {
            return@withContext ImportReadResult.Refused(RefusalReason.BadVersion)
        }
        if (isNewerVersion(file.appVersionName, current)) {
            return@withContext ImportReadResult.Refused(RefusalReason.NewerVersion)
        }
        ImportReadResult.Validated(file)
    }

    @Suppress("TooGenericExceptionCaught")
    override suspend fun applyBackup(file: BackupFile): ApplyOutcome = withContext(Dispatchers.IO) {
        try {
            database.withWriteTransaction {
                database.scoreDao().deleteAllRows()
                database.launcherStateDao().clearTabStates()
                database.readerFileSettingDao().deleteAllRows()
                database.pdfInkDao().deleteAllRows()
                database.alphaTabInkDao().deleteAllRows()
                database.pdfTextNoteDao().deleteAllRows()
                database.pdfPageCropDao().deleteAllRows()
                database.tabDao().deleteAllRows()
                database.launcherStateDao().clearLauncherState()
                database.appSettingDao().deleteAll()

                file.tabs.forEach { tab -> database.tabDao().insertTab(tab) }
                database.scoreDao().insertScores(file.scores)
                database.launcherStateDao().insertAllTabStates(file.tabStates)
                file.launcherState?.let { state ->
                    database.launcherStateDao().upsert(
                        singletonId = state.id,
                        selectedTabId = state.selectedTabId,
                        tabRowFirstIndex = state.tabRowFirstIndex,
                        tabRowFirstOffset = state.tabRowFirstOffset,
                    )
                }
                database.readerFileSettingDao().insertAllRows(file.readerFileSettings)
                database.pdfInkDao().insertAllRows(file.pdfInk)
                database.alphaTabInkDao().insertAllRows(file.alphaTabInk)
                database.pdfTextNoteDao().insertAllRows(file.pdfTextNotes)
                database.pdfPageCropDao().insert(file.pdfPageCrops)
                file.appSettings.forEach { setting ->
                    database.appSettingDao().upsert(setting.settingKey, setting.settingValue)
                }
            }
            ApplyOutcome.Done
        } catch (e: CancellationException) {
            throw e
        } catch (expected: Exception) {
            Log.w(TAG, "backup import failed", expected)
            ApplyOutcome.Failed
        }
    }
}
