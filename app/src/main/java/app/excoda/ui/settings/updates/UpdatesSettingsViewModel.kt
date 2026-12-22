package app.excoda.ui.settings.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.data.updates.InstalledVersion
import app.excoda.data.updates.UpdateFailureReason
import app.excoda.data.updates.UpdateRelease
import app.excoda.data.updates.UpdateRepository
import app.excoda.data.updates.UpdatesCheckOutcome
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface UpdatesCheckState {
    data object Idle : UpdatesCheckState
    data object Running : UpdatesCheckState
    data object UpToDate : UpdatesCheckState
    data object VersionUnknown : UpdatesCheckState
    data class Available(val release: UpdateRelease) : UpdatesCheckState
    data class Failed(val reason: UpdateFailureReason) : UpdatesCheckState
}

data class UpdatesSettingsUiState(
    val currentVersion: String = "",
    val loaded: Boolean = false,
    val check: UpdatesCheckState = UpdatesCheckState.Idle,
)

@HiltViewModel
class UpdatesSettingsViewModel @Inject constructor(
    private val repository: UpdateRepository,
    private val installedVersion: InstalledVersion,
) : ViewModel() {

    private val _uiState = MutableStateFlow(UpdatesSettingsUiState())
    val uiState: StateFlow<UpdatesSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                currentVersion = installedVersion.versionName().orEmpty(),
                loaded = true,
            )
        }
    }

    fun check() {
        val state = _uiState.value
        if (!state.loaded || state.check == UpdatesCheckState.Running) return
        if (state.currentVersion.isBlank()) {
            _uiState.value = state.copy(check = UpdatesCheckState.VersionUnknown)
            return
        }
        _uiState.value = state.copy(check = UpdatesCheckState.Running)
        viewModelScope.launch {
            val outcome = repository.latestRelease(state.currentVersion)
            _uiState.value = _uiState.value.copy(check = outcome.toCheckState())
        }
    }
}

private fun UpdatesCheckOutcome.toCheckState(): UpdatesCheckState = when (this) {
    is UpdatesCheckOutcome.Available -> UpdatesCheckState.Available(release)
    is UpdatesCheckOutcome.UpToDate -> UpdatesCheckState.UpToDate
    is UpdatesCheckOutcome.Failed -> UpdatesCheckState.Failed(reason)
}
