package app.excoda.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

enum class PermissionPhase {
    Granted,
    Pending,
    Askable,
    SettingsOnly,
}

@Immutable
class PermissionState(val phase: PermissionPhase, val request: () -> Unit) {
    val granted: Boolean get() = phase == PermissionPhase.Granted
}

internal fun permissionPhase(granted: Boolean, denied: Boolean, rationale: Boolean): PermissionPhase = when {
    granted -> PermissionPhase.Granted
    denied -> if (rationale) PermissionPhase.Askable else PermissionPhase.SettingsOnly
    else -> PermissionPhase.Pending
}

@Composable
internal fun rememberPermissionState(permission: String, onRequestResult: (Boolean) -> Unit = {}): PermissionState {
    val context = LocalContext.current
    val resultReported by rememberUpdatedState(onRequestResult)
    var granted by remember(permission) { mutableStateOf(context.hasPermission(permission)) }
    var denied by rememberSaveable(permission) { mutableStateOf(false) }
    var rationale by rememberSaveable(permission) { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { result ->
        granted = result
        denied = !result
        rationale = !result && context.rationaleShowing(permission)
        resultReported(result)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = context.hasPermission(permission)
        if (granted) {
            denied = false
            rationale = false
        } else if (denied) {
            rationale = context.rationaleShowing(permission)
        }
    }
    LaunchedEffect(permission) {
        if (!granted && !denied) launcher.launch(permission)
    }
    return PermissionState(
        phase = permissionPhase(granted, denied, rationale),
        request = { launcher.launch(permission) },
    )
}

internal fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

internal fun Context.rationaleShowing(permission: String): Boolean = (this as? Activity)
    ?.shouldShowRequestPermissionRationale(permission) == true

internal fun Context.openAppSettings() {
    startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ),
    )
}
