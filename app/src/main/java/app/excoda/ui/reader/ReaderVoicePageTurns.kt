package app.excoda.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.ui.PermissionState
import app.excoda.ui.voice.VoiceLog
import app.excoda.ui.voice.VoicePageTurnHost
import app.excoda.ui.voice.VoicePageTurns
import app.excoda.ui.voice.VoiceToggle
import app.excoda.ui.voice.WithVoicePageTurns
import app.excoda.ui.voice.rememberVoiceToggle
import app.excoda.ui.voice.voicePageTurnHandler

private object ReaderVoiceTags {
    const val TAG = "Reader"
}

@Composable
fun ReaderVoicePageTurns(
    voice: VoicePageTurns,
    fileUri: String,
    isDocumentReady: Boolean,
    onShowSnackbar: (String) -> Unit,
    permissionOverride: PermissionState? = null,
    onUserDisabled: (() -> Unit)? = null,
    content: @Composable (VoiceToggle) -> Unit,
) {
    var wanted by rememberSaveable(fileUri) { mutableStateOf(false) }
    val supported by voice.controller.isSupported.collectAsStateWithLifecycle()
    val toggle = rememberVoiceToggle(voice.controller, onUserToggle = { enabled -> wanted = enabled })

    DisposableEffect(voice) {
        onDispose {
            VoiceLog.d(ReaderVoiceTags.TAG, "Disabling voice page turns on reader exit")
            voice.controller.disable()
        }
    }

    LaunchedEffect(voice) {
        voice.controller.detectSupport()
    }

    LaunchedEffect(fileUri, wanted, isDocumentReady, supported) {
        if (wanted && isDocumentReady) voice.controller.enable() else voice.controller.disable()
    }

    WithVoicePageTurns(
        controller = voice.controller,
        host = voice.host,
        onShowSnackbar = onShowSnackbar,
        permissionOverride = permissionOverride,
        onUserDisabled = {
            wanted = false
            onUserDisabled?.invoke()
        },
        content = { content(toggle) },
    )
}

@Composable
internal fun VoicePageTurnEffect(
    host: VoicePageTurnHost,
    playbackActive: Boolean = false,
    suppressed: Boolean = false,
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit,
) {
    val handler = remember(playbackActive, suppressed, onNextPage, onPreviousPage) {
        voicePageTurnHandler(
            playbackActive = playbackActive,
            suppressed = suppressed,
            onNextPage = onNextPage,
            onPreviousPage = onPreviousPage,
        )
    }
    DisposableEffect(host, handler) {
        host.setPageTurnHandler(handler)
        onDispose { host.clearPageTurnHandler() }
    }
}
