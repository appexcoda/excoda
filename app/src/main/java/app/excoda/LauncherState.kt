package app.excoda

import android.net.Uri

data class LauncherState(
    val navigationState: NavigationState = NavigationState.LauncherEmpty,
    val showModuleSettingsDialog: Boolean = false,
    val showGlobalSettingsDialog: Boolean = false,
    val errorMessage: String? = null,
    val pendingPermissionUri: Uri? = null
)