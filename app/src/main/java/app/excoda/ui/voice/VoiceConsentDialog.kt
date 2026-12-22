package app.excoda.ui.voice

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.excoda.R
import app.excoda.ui.ConsentDialog

@Composable
fun VoiceConsentDialog(onAccept: () -> Unit, onDecline: () -> Unit) {
    ConsentDialog(
        title = stringResource(R.string.voice_consent_title),
        body = stringResource(R.string.voice_consent_body),
        acceptLabel = stringResource(R.string.gestures_consent_accept),
        declineLabel = stringResource(R.string.gestures_consent_decline),
        onAccept = onAccept,
        onDecline = onDecline,
    )
}
