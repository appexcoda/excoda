package app.excoda.ui

import android.Manifest
import androidx.compose.runtime.Composable

@Composable
fun rememberMicrophonePermissionState(onRequestResult: (Boolean) -> Unit = {}): PermissionState =
    rememberPermissionState(Manifest.permission.RECORD_AUDIO, onRequestResult)
