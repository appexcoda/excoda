package app.excoda.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.excoda.R

private object LocalNetworkPermissionPanelLayout {
    val GAP = 12.dp
}

@Composable
fun LocalNetworkPermissionPanel(
    phase: PermissionPhase,
    rationaleRes: Int,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        when (phase) {
            PermissionPhase.Granted -> Unit

            PermissionPhase.Pending -> Text(
                text = stringResource(rationaleRes),
                style = MaterialTheme.typography.bodyLarge,
            )

            PermissionPhase.Askable,
            PermissionPhase.SettingsOnly,
            -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(LocalNetworkPermissionPanelLayout.GAP),
            ) {
                Text(
                    text = stringResource(rationaleRes),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Button(onClick = if (phase == PermissionPhase.Askable) onRequest else onOpenSettings) {
                    Text(
                        stringResource(
                            if (phase == PermissionPhase.Askable) {
                                R.string.camera_permission_grant_action
                            } else {
                                R.string.camera_permission_open_settings_action
                            },
                        ),
                    )
                }
            }
        }
    }
}
