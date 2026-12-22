package app.excoda.ui.reader.chrome

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.excoda.R

@Composable
internal fun InkConfirmDialog(
    title: String,
    body: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ReaderConfirmDialog(
        title = title,
        body = body,
        confirmText = stringResource(R.string.reader_ink_confirm),
        destructive = true,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}
