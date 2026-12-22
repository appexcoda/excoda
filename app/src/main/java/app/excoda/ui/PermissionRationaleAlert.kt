package app.excoda.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.excoda.R

private object PermissionAlertLayout {
    val PADDING = 24.dp
    val GAP = 16.dp
    val ELEVATION = 6.dp
}

@Composable
internal fun PermissionRationaleAlert(
    rationale: String,
    phase: PermissionPhase,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = PermissionAlertLayout.ELEVATION,
            shadowElevation = PermissionAlertLayout.ELEVATION,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(PermissionAlertLayout.PADDING),
                verticalArrangement = Arrangement.spacedBy(PermissionAlertLayout.GAP),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = rationale,
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (phase == PermissionPhase.SettingsOnly) {
                    Button(onClick = onOpenSettings) {
                        Text(stringResource(R.string.camera_permission_open_settings_action))
                    }
                } else {
                    Button(onClick = onRequest) {
                        Text(stringResource(R.string.camera_permission_grant_action))
                    }
                }
            }
        }
    }
}
