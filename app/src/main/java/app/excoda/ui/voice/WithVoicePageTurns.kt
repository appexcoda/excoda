package app.excoda.ui.voice

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.ui.PermissionPhase
import app.excoda.ui.PermissionRationaleAlert
import app.excoda.ui.PermissionState
import app.excoda.ui.openAppSettings
import app.excoda.ui.rememberMicrophonePermissionState

@Composable
internal fun WithVoicePageTurns(
    controller: VoicePageTurnController,
    host: VoicePageTurnHost,
    onShowSnackbar: (String) -> Unit,
    permissionOverride: PermissionState? = null,
    onUserDisabled: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val isEnabled by controller.isEnabled.collectAsStateWithLifecycle()
    val failedMessage = stringResource(R.string.voice_failed)
    val downloadingMessage = stringResource(R.string.voice_model_downloading)
    val stoppedMessage = stringResource(R.string.voice_stopped_interruptions)
    val rationale = stringResource(R.string.voice_microphone_rationale)
    val currentOnShowSnackbar by rememberUpdatedState(onShowSnackbar)
    val currentOnUserDisabled by rememberUpdatedState(onUserDisabled)
    val context = LocalContext.current

    DisposableEffect(host, controller, failedMessage, downloadingMessage, stoppedMessage, rationale) {
        host.setFailureListener { failure ->
            val message = when (failure) {
                VoiceFailure.Permission -> rationale
                VoiceFailure.Downloading -> downloadingMessage
                VoiceFailure.Exhausted -> stoppedMessage
                VoiceFailure.NoSpeech, VoiceFailure.Interrupted, VoiceFailure.Unavailable -> failedMessage
            }
            handleVoiceFailure(controller, failure) { currentOnShowSnackbar(message) }
            currentOnUserDisabled?.invoke()
        }
        onDispose { host.clearFailureListener() }
    }

    content()

    if (isEnabled) {
        val permission = permissionOverride ?: rememberMicrophonePermissionState { granted ->
            if (!granted) VoiceLog.w(VoiceLog.TAG, "Microphone permission denied")
        }
        LaunchedEffect(permission.granted) {
            host.setEnabled(permission.granted)
        }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            host.setEnabled(false)
        }
        LifecycleEventEffect(Lifecycle.Event.ON_START) {
            if (controller.isEnabled.value && permission.granted) host.setEnabled(true)
        }
        if (permission.phase != PermissionPhase.Granted && permission.phase != PermissionPhase.Pending) {
            PermissionRationaleAlert(
                rationale = rationale,
                phase = permission.phase,
                onRequest = permission.request,
                onOpenSettings = { context.openAppSettings() },
                onDismiss = {
                    controller.disable()
                    currentOnUserDisabled?.invoke()
                },
            )
        }
    }
}

internal fun handleVoiceFailure(
    controller: VoicePageTurnController,
    failure: VoiceFailure,
    onShowSnackbar: () -> Unit,
) {
    VoiceLog.e(VoiceLog.TAG, "Voice page turns failed: $failure")
    controller.disable()
    onShowSnackbar()
}
