package app.excoda.ui.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import app.excoda.R
import app.excoda.ui.reader.chrome.ReaderToolbarItem
import app.excoda.ui.theme.FaceTrackingOk

internal object VoiceToolbarTokens {
    const val WAITING_CONTENT_ALPHA = 0.6f
}

data class VoiceToolbarWiring(
    val on: Boolean,
    val listening: Boolean,
    val supported: Boolean,
    val waitingTint: Color?,
    val onToggle: () -> Unit,
)

internal fun voiceToolbarItem(
    contentDescription: String,
    stateOn: String,
    stateOff: String,
    stateUnavailable: String,
    wiring: VoiceToolbarWiring,
): ReaderToolbarItem.Action = ReaderToolbarItem.Action(
    contentDescription = contentDescription,
    stateDescription = when {
        !wiring.supported -> stateUnavailable
        wiring.on -> stateOn
        else -> stateOff
    },
    role = Role.Switch,
    iconRes = if (wiring.on) R.drawable.ic_voice_listening else R.drawable.ic_voice_muted,
    enabled = wiring.supported,
    active = wiring.listening,
    tint = if (wiring.on && !wiring.listening) wiring.waitingTint else null,
    activeTint = FaceTrackingOk,
    onClick = wiring.onToggle,
)
