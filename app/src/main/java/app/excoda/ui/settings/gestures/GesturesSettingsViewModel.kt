package app.excoda.ui.settings.gestures

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.data.settings.AppSettingValue
import app.excoda.data.settings.AppSettings
import app.excoda.data.settings.SequentialWriter
import app.excoda.data.settings.read
import app.excoda.ui.gestures.DelegateMode
import app.excoda.ui.gestures.FaceGestureType
import app.excoda.ui.gestures.HeadNodPreset
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GesturesSettingsUiState(val settings: GestureSettings = GestureSettings(), val loaded: Boolean = false)

@HiltViewModel
class GesturesSettingsViewModel @Inject constructor(
    private val store: AppSettings,
    private val writes: SequentialWriter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GesturesSettingsUiState())
    val uiState: StateFlow<GesturesSettingsUiState> = _uiState.asStateFlow()

    private val _consentRequired = Channel<Unit>(Channel.BUFFERED)
    val consentRequired: Flow<Unit> = _consentRequired.receiveAsFlow()

    private var baseline: Map<String, String> = emptyMap()
    private var armGeneration = 0

    init {
        writes.enqueueLatest(RESTORE_KEY) {
            val restored = GestureSettingsRegistry.read(
                store.readAll(GestureSettingsRegistry.SECTION_ID, GestureSettingsRegistry.values),
            )
            baseline = GestureSettingsRegistry.encode(restored).byId()
            _uiState.update { it.copy(settings = restored, loaded = true) }
        }
    }

    fun onShowPreviewChange(value: Boolean) = write { it.copy(showCameraPreview = value) }

    fun onDelegateModeSelect(mode: DelegateMode) = write { it.copy(delegateMode = mode) }

    fun onNodPresetSelect(preset: HeadNodPreset) = write { it.copy(headNodPreset = preset) }

    fun onGestureChosen(direction: Direction, gesture: FaceGestureType) = write { it.choosing(direction, gesture) }

    fun onToggleAutoEnable(enabled: Boolean) {
        armGeneration++
        if (!enabled) {
            write { it.copy(autoEnableGestures = false) }
            return
        }
        val mine = armGeneration
        viewModelScope.launch {
            writes.awaitPriorWrites()
            val given = store.read(
                GestureSettingsRegistry.SECTION_ID,
                GestureSettingsRegistry.GESTURE_CONSENT_GIVEN,
            ) ?: false
            if (mine != armGeneration) return@launch
            if (given) {
                write { it.copy(autoEnableGestures = true) }
            } else {
                _consentRequired.trySend(Unit)
            }
        }
    }

    fun onConsentAccepted() = write {
        it.copy(autoEnableGestures = true, gestureConsentGiven = true)
    }

    private fun write(transform: (GestureSettings) -> GestureSettings) {
        val next = transform(_uiState.value.settings)
        _uiState.update { it.copy(settings = next) }
        val encoded = GestureSettingsRegistry.encode(next)
        val changed = encoded.filter { baseline[it.first.id] != it.second }
        if (changed.isNotEmpty()) {
            writes.enqueue { store.writeAll(GestureSettingsRegistry.SECTION_ID, changed) }
        }
        baseline = encoded.byId()
    }

    private fun List<Pair<AppSettingValue<*>, String>>.byId(): Map<String, String> =
        associate { (value, raw) -> value.id to raw }

    private companion object {
        val RESTORE_KEY = Any()
    }
}
