package app.excoda.ui.settings.sync

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.data.files.ScoreFileStore
import app.excoda.data.files.WritableUriPermissionGranter
import app.excoda.data.settings.AppSettingValue
import app.excoda.data.settings.AppSettings
import app.excoda.data.settings.SequentialWriter
import app.excoda.data.settings.read
import app.excoda.data.settings.write
import app.excoda.data.sync.SyncConnectionProbe
import app.excoda.data.sync.SyncProbeRequest
import app.excoda.data.sync.SyncProbeResult
import app.excoda.data.sync.SyncSettings
import app.excoda.data.sync.SyncSettingsRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

sealed interface SyncTestState {
    data object Idle : SyncTestState
    data object Running : SyncTestState
    data class Connected(val host: String) : SyncTestState
    data object Failed : SyncTestState
    data object NotConfigured : SyncTestState
    data object LocalNetworkNotGranted : SyncTestState
}

data class SyncSettingsUiState(
    val settings: SyncSettings = SyncSettings(),
    val folderLabel: String = "",
    val folderLabelPending: Boolean = false,
    val test: SyncTestState = SyncTestState.Idle,
    val writeFailed: Boolean = false,
    val folderWriteFailed: Boolean = false,
    val loaded: Boolean = false,
)

@HiltViewModel
class SyncSettingsViewModel @Inject constructor(
    private val store: AppSettings,
    private val fileStore: ScoreFileStore,
    private val writableGranter: WritableUriPermissionGranter,
    private val probe: SyncConnectionProbe,
    private val writes: SequentialWriter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SyncSettingsUiState())
    val uiState: StateFlow<SyncSettingsUiState> = _uiState.asStateFlow()

    private var attempt = 0

    init {
        writes.enqueueLatest(RESTORE_KEY) {
            val restored = SyncSettingsRegistry.read(
                store.readAll(SyncSettingsRegistry.SECTION_ID, SyncSettingsRegistry.values),
            )
            val label = restored.localFolder
                .takeIf { it.isNotBlank() }
                ?.let { boundedLabel(it.toUri()) }
                .orEmpty()
            _uiState.update { state ->
                state.copy(settings = restored, folderLabel = label, loaded = true)
            }
        }
    }

    private suspend fun labelFor(uri: Uri): String = fileStore.resolveDevicePath(uri)
        ?: fileStore.resolveDisplayName(uri)
        ?: fileStore.folderNameOf(uri).orEmpty()

    private suspend fun boundedLabel(uri: Uri): String = withTimeoutOrNull(LABEL_BOUND) {
        labelFor(uri)
    }.orEmpty()

    fun onServerChange(value: String) = field(SyncSettingsRegistry.SERVER, value, PROBED) { it.copy(server = value) }

    fun onUsernameChange(value: String) =
        field(SyncSettingsRegistry.USERNAME, value, PROBED) { it.copy(username = value) }

    fun onPasswordChange(value: String) =
        field(SyncSettingsRegistry.PASSWORD, value, PROBED) { it.copy(password = value) }

    fun onRemoteFolderChange(value: String) =
        field(SyncSettingsRegistry.REMOTE_FOLDER, value, PROBED) { it.copy(remoteFolder = value) }

    fun onFolderPicked(uri: Uri) {
        val value = uri.toString()
        _uiState.update {
            it.copy(settings = it.settings.copy(localFolder = value), folderLabelPending = true)
        }
        writes.enqueueLatest(SyncSettingsRegistry.LOCAL_FOLDER.id) {
            val stored = try {
                writableGranter.grantReadWrite(uri) &&
                    store.write(SyncSettingsRegistry.SECTION_ID, SyncSettingsRegistry.LOCAL_FOLDER, value)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            reportFolderWrite(stored, value)
        }
        viewModelScope.launch {
            val label = boundedLabel(uri)
            if (_uiState.value.settings.localFolder == value) {
                _uiState.update { it.copy(folderLabel = label, folderLabelPending = false) }
            }
        }
    }

    fun onTest() {
        if (_uiState.value.test == SyncTestState.Running) return
        val submitted = _uiState.value.settings
        val mine = beginAttempt()
        _uiState.update { it.copy(test = SyncTestState.Running) }
        viewModelScope.launch {
            val result = probe.probe(
                SyncProbeRequest(
                    host = submitted.server,
                    shareName = submitted.remoteFolder,
                    username = submitted.username,
                    password = submitted.password,
                ),
            )
            _uiState.update { current ->
                if (mine == attempt && current.settings.probedValuesOf(submitted)) {
                    current.copy(test = verdictOn(submitted, result))
                } else {
                    current
                }
            }
        }
    }

    private fun verdictOn(submitted: SyncSettings, result: SyncProbeResult): SyncTestState = when (result) {
        SyncProbeResult.Connected -> SyncTestState.Connected(submitted.server.trim())
        SyncProbeResult.NotConfigured -> SyncTestState.NotConfigured
        SyncProbeResult.LocalNetworkNotGranted -> SyncTestState.LocalNetworkNotGranted
        SyncProbeResult.Failed -> SyncTestState.Failed
    }

    private fun beginAttempt(): Int {
        attempt++
        return attempt
    }

    private fun SyncSettings.probedValuesOf(other: SyncSettings): Boolean = server == other.server &&
        username == other.username &&
        password == other.password &&
        remoteFolder == other.remoteFolder

    private fun field(
        value: AppSettingValue<String>,
        raw: String,
        probed: Set<String>,
        edit: (SyncSettings) -> SyncSettings,
    ) {
        _uiState.update { state ->
            val settings = edit(state.settings)
            state.copy(settings = settings, test = if (value.id in probed) SyncTestState.Idle else state.test)
        }
        writes.enqueueLatest(value.id) {
            val stored = try {
                store.write(SyncSettingsRegistry.SECTION_ID, value, raw)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            reportWrite(stored)
        }
    }

    private fun reportWrite(stored: Boolean) {
        _uiState.update { it.copy(writeFailed = !stored) }
    }

    private suspend fun reportFolderWrite(stored: Boolean, picked: String) {
        if (stored) {
            _uiState.update { it.copy(writeFailed = false, folderWriteFailed = false) }
            return
        }
        _uiState.update { it.copy(folderWriteFailed = true) }
        val restored = store
            .read(SyncSettingsRegistry.SECTION_ID, SyncSettingsRegistry.LOCAL_FOLDER)
            .orEmpty()
        val label = restored
            .takeIf { it.isNotBlank() }
            ?.let { boundedLabel(it.toUri()) }
            .orEmpty()
        if (_uiState.value.settings.localFolder == picked) {
            _uiState.update { state ->
                state.copy(
                    settings = state.settings.copy(localFolder = restored),
                    folderLabel = label,
                    folderLabelPending = false,
                )
            }
        }
    }

    private companion object {
        val RESTORE_KEY = Any()
        val LABEL_BOUND: Duration = 5.seconds
        val PROBED = setOf(
            SyncSettingsRegistry.SERVER.id,
            SyncSettingsRegistry.USERNAME.id,
            SyncSettingsRegistry.PASSWORD.id,
            SyncSettingsRegistry.REMOTE_FOLDER.id,
        )
    }
}
