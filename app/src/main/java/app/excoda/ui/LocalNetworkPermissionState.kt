package app.excoda.ui

import android.Manifest
import android.os.Build
import androidx.compose.runtime.Composable

@Composable
fun rememberLocalNetworkPermissionState(onRequestResult: (Boolean) -> Unit = {}): PermissionState =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
        rememberPermissionState(Manifest.permission.ACCESS_LOCAL_NETWORK, onRequestResult)
    } else {
        PermissionState(PermissionPhase.Granted) {}
    }
