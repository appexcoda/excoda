package app.excoda.ui.gestures

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ToggleOutcome {
    data object Toggled : ToggleOutcome

    data object ConsentRequired : ToggleOutcome
}

interface FaceGestureController {
    val isEnabled: StateFlow<Boolean>

    fun configure(supportsFaceGestures: Boolean)

    fun enable()

    fun disable()

    suspend fun requestToggle(): ToggleOutcome

    suspend fun acceptConsentAndEnable(): ToggleOutcome
}

@Singleton
@Suppress("ClassSignature")
class GestureController @Inject constructor(private val host: FaceGestureHost, private val consent: Consent) :
    FaceGestureController {

    private val supportsGestures = MutableStateFlow(false)
    private val mutableEnabled = MutableStateFlow(false)
    override val isEnabled: StateFlow<Boolean> = mutableEnabled

    override fun configure(supportsFaceGestures: Boolean) {
        supportsGestures.value = supportsFaceGestures
        if (!supportsFaceGestures) disable()
    }

    override fun enable() {
        if (!supportsGestures.value) return
        mutableEnabled.value = true
        host.setEnabled(true)
    }

    override fun disable() {
        mutableEnabled.value = false
        host.setEnabled(false)
    }

    override suspend fun requestToggle(): ToggleOutcome {
        if (!consent.consentGiven()) return ToggleOutcome.ConsentRequired
        if (mutableEnabled.value) disable() else enable()
        return ToggleOutcome.Toggled
    }

    override suspend fun acceptConsentAndEnable(): ToggleOutcome {
        consent.recordConsent()
        enable()
        return ToggleOutcome.Toggled
    }
}
