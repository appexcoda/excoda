package app.excoda

import android.net.Uri

data class LauncherState(
    val navigationState: NavigationState = NavigationState.LauncherEmpty,
    val showModuleSettingsDialog: Boolean = false,
    val showGlobalSettingsDialog: Boolean = false,
    val errorMessage: String? = null,
    val pendingPermissionUri: Uri? = null,
    val initialForwardGesture: String? = null,
    val initialBackwardGesture: String? = null,
    val initialShowCameraPreview: Boolean? = null,
    val initialAutoEnableGestures: Boolean? = null,
    val initialDelegateMode: String? = null,
    val initialRegistraHost: String? = null,
    val initialRegistraApiKey: String? = null
)