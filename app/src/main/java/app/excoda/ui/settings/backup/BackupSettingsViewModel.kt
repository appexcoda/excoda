package app.excoda.ui.settings.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.R
import app.excoda.data.backup.ApplyOutcome
import app.excoda.data.backup.BackupEngine
import app.excoda.data.backup.BackupFile
import app.excoda.data.backup.ExportOutcome
import app.excoda.data.backup.ImportReadResult
import app.excoda.data.backup.RefusalReason
import app.excoda.data.updates.InstalledVersion
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val TAG = "BackupSettingsViewModel"

sealed interface BackupStatus {
    @get:StringRes val resId: Int
}

internal data object ExportDone : BackupStatus {
    override val resId = R.string.backup_status_export_done
}

internal data object ExportFailed : BackupStatus {
    override val resId = R.string.backup_status_export_failed
}

internal data object ImportDone : BackupStatus {
    override val resId = R.string.backup_status_import_done
}

internal data object ImportFailed : BackupStatus {
    override val resId = R.string.backup_status_import_failed
}

internal data class ImportRefused(val reason: RefusalReason) : BackupStatus {
    override val resId = when (reason) {
        RefusalReason.Unreadable -> R.string.backup_status_refused_bad_file
        RefusalReason.Malformed -> R.string.backup_status_refused_bad_file
        RefusalReason.UnknownFormat -> R.string.backup_status_refused_format
        RefusalReason.BadVersion -> R.string.backup_status_refused_version
        RefusalReason.NewerVersion -> R.string.backup_status_refused_newer_app
    }
}

data class BackupUiState(
    val currentVersion: String = "",
    val loaded: Boolean = false,
    val busy: Boolean = false,
    val status: BackupStatus? = null,
    val confirmingImport: Boolean = false,
)

@HiltViewModel
class BackupSettingsViewModel @Inject constructor(
    private val engine: BackupEngine,
    installedVersion: InstalledVersion,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private var pendingFile: BackupFile? = null

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                currentVersion = installedVersion.versionName().orEmpty(),
                loaded = true,
            )
        }
    }

    @Suppress("TooGenericExceptionCaught")
    fun onExportClicked(uri: Uri?) {
        if (uri == null || !_uiState.value.loaded || _uiState.value.busy) return
        _uiState.value = _uiState.value.copy(busy = true)
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.let { target -> engine.exportTo(target) }
                        ?: ExportOutcome.Failed
                } catch (e: CancellationException) {
                    throw e
                } catch (expected: Exception) {
                    Log.w(TAG, "backup export open failed", expected)
                    ExportOutcome.Failed
                }
            }
            _uiState.value = _uiState.value.copy(
                busy = false,
                status = when (outcome) {
                    ExportOutcome.Done -> ExportDone
                    ExportOutcome.Failed -> ExportFailed
                },
            )
        }
    }

    @Suppress("TooGenericExceptionCaught")
    fun onImportPicked(uri: Uri) {
        if (!_uiState.value.loaded || _uiState.value.busy) return
        _uiState.value = _uiState.value.copy(busy = true)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.let { source -> engine.readBackup(source) }
                        ?: ImportReadResult.Refused(RefusalReason.Unreadable)
                } catch (e: CancellationException) {
                    throw e
                } catch (expected: Exception) {
                    Log.w(TAG, "backup import open failed", expected)
                    ImportReadResult.Refused(RefusalReason.Unreadable)
                }
            }
            when (result) {
                is ImportReadResult.Validated -> {
                    pendingFile = result.file
                    _uiState.value = _uiState.value.copy(busy = false, confirmingImport = true)
                }

                is ImportReadResult.Refused -> {
                    _uiState.value = _uiState.value.copy(busy = false, status = ImportRefused(result.reason))
                }
            }
        }
    }

    fun onImportConfirmed() {
        val file = pendingFile ?: return
        pendingFile = null
        _uiState.value = _uiState.value.copy(busy = true)
        viewModelScope.launch {
            val outcome = engine.applyBackup(file)
            _uiState.value = _uiState.value.copy(
                busy = false,
                confirmingImport = false,
                status = when (outcome) {
                    ApplyOutcome.Done -> ImportDone
                    ApplyOutcome.Failed -> ImportFailed
                },
            )
        }
    }

    fun onImportCancelled() {
        pendingFile = null
        _uiState.value = _uiState.value.copy(confirmingImport = false)
    }
}
