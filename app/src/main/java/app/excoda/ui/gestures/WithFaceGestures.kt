package app.excoda.ui.gestures

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.ui.PermissionPhase
import app.excoda.ui.PermissionState
import app.excoda.ui.openAppSettings
import app.excoda.ui.rememberCameraPermissionState

@Composable
fun WithFaceGestures(
    controller: FaceGestureController,
    host: SimpleFaceGestureHost,
    config: GestureConfig,
    filter: SimpleGestureFilter,
    showCameraPreview: Boolean,
    gesturesToDetect: Set<FaceGestureType>,
    headNodThresholds: HeadNodThresholds,
    onShowSnackbar: (String) -> Unit,
    permissionOverride: PermissionState? = null,
    onUserDisabled: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val isEnabled by controller.isEnabled.collectAsStateWithLifecycle()

    DisposableEffect(host) {
        onDispose {
            GestureLog.d(GestureLogTokens.FACE, "WithFaceGestures leaving composition")
            host.setFaceTracking(false)
        }
    }

    val cameraFailureMessage = stringResource(R.string.gestures_camera_failed)
    val context = LocalContext.current

    Box(modifier = Modifier.fillMaxSize()) {
        content()

        if (isEnabled) {
            val permission = permissionOverride ?: rememberCameraPermissionState { granted ->
                if (!granted) GestureLog.w(GestureLogTokens.FACE, "Camera permission denied")
            }
            if (permission.phase == PermissionPhase.Granted) {
                FaceGestureCamera(
                    host = host,
                    config = config,
                    filter = filter,
                    showPreview = showCameraPreview,
                    gesturesToDetect = gesturesToDetect,
                    headNodThresholds = headNodThresholds,
                    onCameraFailed = { message ->
                        handleCameraFailure(controller, message) { onShowSnackbar(cameraFailureMessage) }
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(CameraTokens.WIDTH, CameraTokens.HEIGHT)
                        .padding(CameraTokens.PADDING),
                )
            } else if (permission.phase != PermissionPhase.Pending) {
                GestureCameraPermissionAlert(
                    phase = permission.phase,
                    onRequest = permission.request,
                    onOpenSettings = { context.openAppSettings() },
                    onDismiss = {
                        controller.disable()
                        onUserDisabled?.invoke()
                    },
                )
            }
        }
    }
}

internal fun handleCameraFailure(controller: FaceGestureController, rawMessage: String, onShowSnackbar: () -> Unit) {
    GestureLog.e(GestureLogTokens.FACE, "Gesture camera failed: $rawMessage")
    controller.disable()
    onShowSnackbar()
}
