package app.excoda.ui.settings.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.ui.settings.components.SettingsCard
import java.time.LocalDate

private object BackupLayout {
    val SCREEN_PADDING = 20.dp
    val STATUS_GAP = 10.dp
}

@Composable
fun BackupSectionContent(viewModel: BackupSettingsViewModel, modifier: Modifier = Modifier) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value

    if (!state.loaded) {
        Box(modifier.fillMaxSize())
        return
    }

    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> viewModel.onExportClicked(uri) }

    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::onImportPicked) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(BackupLayout.SCREEN_PADDING),
    ) {
        SettingsCard(
            modifier = Modifier,
            content = {
                ListItem(
                    onClick = { exportPicker.launch(exportFileName(state.currentVersion)) },
                    enabled = !state.busy,
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                ) {
                    Text(stringResource(R.string.backup_export_row))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ListItem(
                    onClick = { importPicker.launch(arrayOf("application/json", "application/octet-stream")) },
                    enabled = !state.busy,
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                ) {
                    Text(stringResource(R.string.backup_import_row))
                }
            },
        )

        state.status?.let { status ->
            Text(
                text = stringResource(status.resId),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = BackupLayout.STATUS_GAP),
            )
        }
    }

    if (state.confirmingImport) {
        ReplaceConfirmDialog(
            onConfirm = viewModel::onImportConfirmed,
            onCancel = viewModel::onImportCancelled,
        )
    }
}

@Composable
private fun ReplaceConfirmDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.backup_import_confirm_title)) },
        text = { Text(stringResource(R.string.backup_import_confirm_text)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.backup_import_confirm_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.backup_import_confirm_cancel)) }
        },
    )
}

private fun exportFileName(versionName: String): String = "excoda-backup-$versionName-${LocalDate.now()}.json"
