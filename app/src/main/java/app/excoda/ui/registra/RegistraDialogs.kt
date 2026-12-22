package app.excoda.ui.registra

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.excoda.R

private object DialogLayout {
    val SPINNER_SIZE = 24.dp
    val BUTTON_GAP = 8.dp
}

@Composable
fun ResultActionsDialog(
    fileName: String,
    isDownloading: Boolean,
    isPreviewing: Boolean,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.registra_result_actions_title)) },
        text = { Text(fileName) },
        confirmButton = {
            Row {
                TextButton(onClick = onPreview, enabled = !isDownloading && !isPreviewing) {
                    Text(stringResource(R.string.registra_preview))
                }
                Spacer(Modifier.width(DialogLayout.BUTTON_GAP))
                Button(onClick = onDownload, enabled = !isDownloading && !isPreviewing) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .height(DialogLayout.SPINNER_SIZE)
                                .width(DialogLayout.SPINNER_SIZE),
                        )
                    } else {
                        Text(stringResource(R.string.registra_download))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.registra_close)) }
        },
        modifier = modifier,
    )
}

@Composable
fun OverwriteDialog(
    existingFileName: String,
    isBusy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.registra_overwrite_title)) },
        text = { Text(stringResource(R.string.registra_overwrite_body, existingFileName)) },
        confirmButton = {
            Button(onClick = onConfirm, enabled = !isBusy) { Text(stringResource(R.string.registra_overwrite_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        modifier = modifier,
    )
}
