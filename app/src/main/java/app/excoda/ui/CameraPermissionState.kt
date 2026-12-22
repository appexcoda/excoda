package app.excoda.ui

import android.Manifest
import androidx.compose.runtime.Composable

@Composable
fun rememberCameraPermissionState(onRequestResult: (Boolean) -> Unit = {}): PermissionState =
    rememberPermissionState(Manifest.permission.CAMERA, onRequestResult)
