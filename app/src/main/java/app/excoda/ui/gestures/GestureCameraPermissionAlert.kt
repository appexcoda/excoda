package app.excoda.ui.gestures

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.excoda.R
import app.excoda.ui.PermissionPhase
import app.excoda.ui.PermissionRationaleAlert

@Composable
internal fun GestureCameraPermissionAlert(
    phase: PermissionPhase,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    PermissionRationaleAlert(
        rationale = stringResource(R.string.gestures_camera_rationale),
        phase = phase,
        onRequest = onRequest,
        onOpenSettings = onOpenSettings,
        onDismiss = onDismiss,
    )
}
