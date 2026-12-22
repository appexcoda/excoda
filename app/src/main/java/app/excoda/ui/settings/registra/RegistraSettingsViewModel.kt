package app.excoda.ui.settings.registra

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.data.registra.CertificateInfo
import app.excoda.data.registra.RegistraCertificateStore
import app.excoda.data.registra.RegistraCheckState
import app.excoda.data.registra.RegistraConnectionProbe
import app.excoda.data.registra.RegistraSettingsRegistry
import app.excoda.data.registra.readCredentials
import app.excoda.data.settings.AppSettingValue
import app.excoda.data.settings.AppSettings
import app.excoda.data.settings.SequentialWriter
import app.excoda.data.settings.write
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RegistraSettingsUiState(
    val host: String = "",
    val apiKey: String = "",
    val loaded: Boolean = false,
    val check: RegistraCheckState = RegistraCheckState.Idle,
    val certificate: CertificateInfo? = null,
    val writeFailed: Boolean = false,
)

@HiltViewModel
class RegistraSettingsViewModel @Inject constructor(
    private val store: AppSettings,
    private val probe: RegistraConnectionProbe,
    private val certificateStore: RegistraCertificateStore,
    private val writes: SequentialWriter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegistraSettingsUiState())
    val uiState: StateFlow<RegistraSettingsUiState> = _uiState.asStateFlow()

    private val touched = mutableSetOf<String>()
    private var attempt = 0

    init {
        writes.enqueueLatest(RESTORE_KEY) {
            val stored = readCredentials(store)
            _uiState.update { current ->
                current.copy(
                    host = keepOrRestore(current.host, stored.host, RegistraSettingsRegistry.HOST.id),
                    apiKey = keepOrRestore(current.apiKey, stored.apiKey, RegistraSettingsRegistry.API_KEY.id),
                    loaded = true,
                )
            }
        }
    }

    private fun keepOrRestore(current: String, restored: String, field: String): String =
        if (field in touched) current else restored

    fun onHostChange(value: String) = field(RegistraSettingsRegistry.HOST, value) { it.copy(host = value) }

    fun onApiKeyChange(value: String) = field(RegistraSettingsRegistry.API_KEY, value) { it.copy(apiKey = value) }

    fun onScanResult(url: String, key: String) {
        touched += RegistraSettingsRegistry.HOST.id
        touched += RegistraSettingsRegistry.API_KEY.id
        _uiState.update { it.copy(host = url, apiKey = key, check = RegistraCheckState.Idle, certificate = null) }
        writes.enqueueLatest(RegistraSettingsRegistry.HOST.id) { persist(RegistraSettingsRegistry.HOST, url) }
        writes.enqueueLatest(RegistraSettingsRegistry.API_KEY.id) { persist(RegistraSettingsRegistry.API_KEY, key) }
    }

    fun check() {
        if (_uiState.value.check == RegistraCheckState.Running) return
        val submittedHost = _uiState.value.host.trim()
        val submittedKey = _uiState.value.apiKey.trim()
        if (submittedHost.isBlank() || submittedKey.isBlank()) {
            _uiState.update { it.copy(check = RegistraCheckState.NotConfigured) }
            return
        }
        val mine = beginAttempt()
        _uiState.update { it.copy(check = RegistraCheckState.Running, certificate = null) }
        viewModelScope.launch {
            val result = probe.check(submittedHost, submittedKey)
            _uiState.update { current ->
                if (mine == attempt && current.submits(submittedHost, submittedKey)) {
                    current.copy(check = result, certificate = (result as? RegistraCheckState.Failed)?.certificate)
                } else {
                    current
                }
            }
        }
    }

    fun onCertificateAccepted() {
        val info = _uiState.value.certificate ?: return
        _uiState.update { it.copy(certificate = null, check = RegistraCheckState.Idle) }
        viewModelScope.launch {
            val stored = certificateStore.storeFingerprint(
                RegistraSettingsRegistry.normalizedHost(info.host),
                info.fingerprint,
            )
            if (!stored) {
                _uiState.update { it.copy(writeFailed = true) }
                return@launch
            }
            check()
        }
    }

    fun onCertificateRejected() {
        _uiState.update { it.copy(certificate = null) }
    }

    private fun beginAttempt(): Int {
        attempt++
        return attempt
    }

    private fun RegistraSettingsUiState.submits(host: String, key: String): Boolean =
        this.host.trim() == host && this.apiKey.trim() == key

    private companion object {
        val RESTORE_KEY = Any()
    }

    private suspend fun persist(value: AppSettingValue<String>, raw: String) {
        val stored = try {
            store.write(RegistraSettingsRegistry.SECTION_ID, value, raw)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        _uiState.update { it.copy(writeFailed = !stored) }
    }

    private fun field(
        value: AppSettingValue<String>,
        raw: String,
        edit: (RegistraSettingsUiState) -> RegistraSettingsUiState,
    ) {
        touched += value.id
        _uiState.update { edit(it).copy(check = RegistraCheckState.Idle, certificate = null) }
        writes.enqueueLatest(value.id) { persist(value, raw) }
    }
}
